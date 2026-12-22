import io
import json
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock, call, patch
import duckdb
import b2_hive_import as b2
import hive_io
import run_pipeline
import requests

def http_response(payload: bytes, status: int=200):
    response = requests.Response()
    response.status_code = status
    response.raw = io.BytesIO(payload)
    return response

class B2ImportTest(unittest.TestCase):

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        self.cache = self.root / 'hourly'
        self.enterContext(patch.object(hive_io, 'HIVE_PATH', self.root / 'daily'))
        self.enterContext(patch.object(hive_io, '_con', None))
        self.enterContext(patch.object(hive_io, '_stage_db', None))
        self.addCleanup(hive_io._cleanup)

    def test_credentials_and_prefixed_paginated_bucket(self):
        env = self.root / '.env'
        env.write_text('bucket:\nexample\nkeyID:\nid\nkeyName:\nname\napplicationKey:\nsecret\n')
        auth = {
            'apiInfo': {
                'storageApi': {
                    'bucketId': 'bucket-id',
                    'bucketName': 'example',
                    'namePrefix': 'hourly/',
                    'apiUrl': 'https://api.example',
                    'downloadUrl': 'https://download.example'}},
            'authorizationToken': 'token'}
        packet = 'sleep_pulse_interval_packet/source=xiaomi/date=2026-01-01/hour=00/part.parquet'
        payload = b'unchanged binary payload'
        obj = {'fileName': 'hourly/' + packet, 'fileId': 'packet-id', 'contentLength': len(payload)}
        replies = [auth, {'files': [{'fileName': 'hourly/../unsafe/part.parquet'}],
                          'nextFileName': 'hourly/sleep'}, {'files': [obj], 'nextFileName': None}]
        session = Mock(spec=requests.Session)
        session.request.side_effect = [*(http_response(json.dumps(reply).encode())
                                         for reply in replies), http_response(payload)]
        parts = b2.download_hive(b2.B2Client(b2.load_credentials(env), session), self.cache)
        self.assertEqual(len(parts), 1)
        self.assertIsNone(parts[0].target_metric)
        self.assertEqual((self.cache / packet).read_bytes(), payload)
        expected_requests = []
        for request in session.request.call_args_list:
            method, url = request.args
            self.assertFalse(request.kwargs['allow_redirects'])
            self.assertTrue(request.kwargs['stream'])
            prepared = requests.Request(
                method,
                url,
                headers=request.kwargs['headers'],
                data=request.kwargs['data'],
                auth=request.kwargs['auth']).prepare()
            expected_requests.append(prepared)
        authorize, first, second, download = expected_requests
        self.assertEqual(authorize.url, b2.AUTHORIZE_URL)
        self.assertEqual(authorize.headers['Authorization'], 'Basic aWQ6c2VjcmV0')
        self.assertEqual(json.loads(first.body), {'bucketId': 'bucket-id', 'maxFileCount': 1000, 'prefix': 'hourly/'})
        self.assertEqual(json.loads(second.body)['startFileName'], 'hourly/sleep')
        self.assertEqual(download.url, 'https://download.example/b2api/v3/b2_download_file_by_id?fileId=packet-id')
        for request in (first, second, download):
            self.assertEqual(request.headers['Authorization'], 'token')

    def test_cache_uses_remote_version_and_keeps_old_file_if_download_fails(self):
        client = b2.B2Client.__new__(b2.B2Client)
        client.download_url = 'https://download.example'
        client.token = 'token'
        path = self.cache / 'part.parquet'
        with patch.object(client, '_open', side_effect=[http_response(b'old'), http_response(b'x'), http_response(b'new')]) as fetch:
            progress = []
            self.assertTrue(client.download('v1', 3, path, progress=progress.append))
            self.assertEqual(progress, [0, 3])
            self.assertFalse(client.download('v1', 3, path, progress=progress.append))
            self.assertEqual(progress, [0, 3])
            with self.assertRaisesRegex(OSError, 'Incomplete B2 download'):
                client.download('v2', 3, path)
            self.assertEqual(path.read_bytes(), b'old')
            self.assertTrue(client.download('v2', 3, path))
        self.assertEqual(path.read_bytes(), b'new')
        self.assertEqual(fetch.call_count, 3)

    def part(self, metric, source, hour, rows):
        relative = f'{metric}/source={source}/date=2026-01-01/hour={hour:02}/part.parquet'
        path = self.cache / relative
        path.parent.mkdir(parents=True, exist_ok=True)
        with duckdb.connect() as con:
            con.execute('CREATE TABLE samples (ts_ms BIGINT, value BIGINT, input_id VARCHAR, seq INTEGER)')
            con.executemany('INSERT INTO samples VALUES (?, ?, ?, ?)', rows)
            con.execute(f"COPY samples TO '{path.as_posix()}' (FORMAT PARQUET)")
        return {'fileName': relative, 'fileId': relative, 'contentLength': path.stat().st_size}

    def test_scalar_projection_uses_per_metric_watermarks_and_full_merge(self):
        midnight = 1767225600000
        boundary = midnight + 3600000
        existing = hive_io.HiveWriter()
        existing.add('rr_interval_ms', boundary, 750)
        existing.add('heart_rate_generic', boundary, 69)
        existing.flush()
        client = Mock(prefix='')
        client.download.return_value = False
        client.list_files.return_value = [self.part('rr_interval', 'coospo', 0, [(midnight +
                                                                                  83, 831, 'a', 0)]), self.part('rr_interval', 'coospo', 1, [(boundary +
                                                                                                                                              13, 809, 'b', 0), (boundary +
                                                                                                                                                                 823, 810, 'b', 1)]), self.part('heart_rate', 'xiaomi', 0, [(midnight +
                                                                                                                                                                                                                             1, 99, 'file', 0), (midnight +
                                                                                                                                                                                                                                                 1, 101, 'file', 1)]), self.part('sleep_timestamp', 'xiaomi', 1, [(boundary +
                                                                                                                                                                                                                                                                                                                   100, midnight -
                                                                                                                                                                                                                                                                                                                   556, 'file', 2)]), self.part('sleep_total_duration', 'xiaomi', 1, [(boundary +
                                                                                                                                                                                                                                                                                                                                                                                       100, 0, 'file', 3)])]
        parts = b2.download_hive(client, self.cache)
        self.assertEqual(b2.import_hive(parts), 5)
        self.assertEqual(hive_io.export('rr_interval_ms'), ([boundary, boundary + 13, boundary + 823], [750, 809, 810]))
        self.assertEqual(hive_io.export('heart_rate_xiaomi_activity'), ([midnight + 1], [101]))
        self.assertEqual(hive_io.export('sleep_timestamp'), ([boundary + 100], [midnight - 556]))
        self.assertEqual(hive_io.export('sleep_total_duration'), ([boundary + 100], [0]))
        self.assertEqual(hive_io.export('sleep_is_awake'), ([], []))
        self.assertEqual(b2.import_hive(parts, full=True), 6)
        self.assertEqual(hive_io.export('rr_interval_ms'),
                         ([midnight + 83, boundary, boundary + 13, boundary + 823], [831, 750, 809, 810]))
        self.assertEqual(hive_io.export('heart_rate_generic'), ([boundary], [69]))

    def test_pipeline_b2_calls_only_b2_import_and_shared_aggregators(self):
        env = self.root / '.env'
        args = ['run_pipeline.py',
                '--b2',
                '--b2-env',
                str(env),
                '--b2-cache',
                str(self.cache),
                '--full',
                '--limit-minutes',
                '3']
        with patch('sys.argv', args), patch.object(run_pipeline, 'sync_hive') as sync, patch.object(run_pipeline, 'run') as run:
            run_pipeline.main()
        self.assertEqual(sync.call_args_list, [call('pull'), call('push')])
        self.assertEqual(run.call_args_list,
                         [call('b2_hive_import.py',
                               ['--env',
                                str(env),
                                   '--cache',
                                   str(self.cache),
                                   '--full']),
                             call('hrv_aggregate.py',
                                  ['--full',
                                   '--limit-minutes',
                                   '3']),
                             call('spectral_bands_aggregate.py',
                                  ['--full',
                                   '--limit-minutes',
                                   '3'])])
if __name__ == '__main__':
    unittest.main()