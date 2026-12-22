"""Download the app's hourly B2 Hive and project its scalar series into the daily Hive."""
import argparse
import base64
import json
import re
from dataclasses import dataclass
from datetime import datetime
from pathlib import Path
from tempfile import NamedTemporaryFile
from urllib.parse import urlencode, urlsplit
import duckdb
import hive_io
import sys
from collections.abc import Callable
import time
from contextlib import contextmanager
import requests
from urllib3.exceptions import ReadTimeoutError
API_PATH = '/b2api/v3/'
AUTHORIZE_URL = 'https://api.backblazeb2.com' + API_PATH + 'b2_authorize_account'
PARTITION_PATH = re.compile(
    '(?P<metric>[a-z][a-z0-9_]*)/source=(?P<source>coospo|xiaomi)/date=(?P<date>[0-9]{4}-[0-9]{2}-[0-9]{2})/hour=(?P<hour>[01][0-9]|2[0-3])/part\\.parquet')
TARGET_METRICS = {('coospo',
                   'heart_rate'): 'heart_rate_generic',
                  ('coospo',
                   'rr_interval'): 'rr_interval_ms',
                  ('xiaomi',
                   'heart_rate'): 'heart_rate_xiaomi_activity',
                  **{('xiaomi',
                      metric): metric for metric in ('sleep_stage',
                                                     'sleep_timestamp',
                                                     'sleep_is_awake',
                                                     'sleep_total_duration',
                                                     'sleep_deep_sleep_duration',
                                                     'sleep_light_sleep_duration',
                                                     'sleep_rem_sleep_duration',
                                                     'sleep_awake_duration')}}

def load_credentials(path: Path) -> dict[str, str]:
    keys = {'bucket', 'keyID', 'keyName', 'applicationKey'}
    values: dict[str, str] = {}
    pending = None
    for raw in path.read_text(encoding='utf-8-sig').splitlines():
        line = raw.strip()
        if not line or line.startswith('#'):
            continue
        label = re.match('^([a-zA-Z]+)\\s*([:=])\\s*(.*)$', line)
        if label and label[1] in keys:
            if pending or label[1] in values:
                raise ValueError('Missing or duplicate field in B2 credentials file')
            pending = label[1]
            line = label[3]
            if not line:
                continue
        if pending:
            values[pending] = line.strip('"\'')
            pending = None
    if pending or not all((values.get(key) for key in ('bucket', 'keyID', 'applicationKey'))):
        raise ValueError('B2 credentials file must define bucket, keyID and applicationKey')
    return values

class B2Client:

    def __init__(self, credentials: dict[str, str], session: requests.Session):
        self.session = session
        basic = base64.b64encode('{}:{}'.format(credentials['keyID'], credentials['applicationKey']).encode()).decode()
        account = self._json(AUTHORIZE_URL, f'Basic {basic}', timeout=15)
        try:
            storage = account['apiInfo']['storageApi']
            self.bucket_id = storage.get('bucketId')
            if not self.bucket_id or storage.get('bucketName') != credentials['bucket']:
                raise ValueError('B2 application key must be restricted to the configured bucket')
            capabilities = storage.get('capabilities')
            if capabilities is not None and (not {'listFiles', 'readFiles'}.issubset(capabilities)):
                raise ValueError('B2 application key requires listFiles and readFiles')
            self.prefix = storage.get('namePrefix') or ''
            self.api_url = self._https(storage['apiUrl'])
            self.download_url = self._https(storage['downloadUrl'])
            self.token = account['authorizationToken']
        except (KeyError, TypeError):
            raise ValueError('Unexpected B2 authorization response') from None

    @staticmethod
    def _https(url: str) -> str:
        parsed = urlsplit(url)
        if parsed.scheme != 'https' or not parsed.hostname or parsed.username is not None:
            raise ValueError('Invalid HTTPS endpoint in B2 authorization response')
        return url.rstrip('/')

    @contextmanager
    def _open(self, url: str, auth: str, data: bytes | None=None, *, timeout: float=60):
        operation = urlsplit(url).path.rsplit('/', 1)[-1]
        headers = {'Accept-Encoding': 'identity'}
        if data is not None:
            headers['Content-Type'] = 'application/json'

        def set_auth(request):
            """# Explicit request auth prevents .netrc from replacing the B2 token."""
            request.headers['Authorization'] = auth
            return request
        try:
            with self.session.request('GET' if data is None else 'POST', url, data=data, headers=headers, auth=set_auth, stream=True, allow_redirects=False, timeout=timeout) as response:
                if not 200 <= response.status_code < 300:
                    raise OSError('B2 {} failed (HTTP {})'.format(operation, response.status_code))
                yield response
        except requests.exceptions.RequestException as exc:
            cause = exc.args[0] if exc.args else None
            if isinstance(exc, requests.exceptions.Timeout) or isinstance(cause, ReadTimeoutError):
                message = 'B2 {} timed out (socket timeout: {:g}s)'
                raise TimeoutError(message.format(operation, timeout)) from None
            raise OSError('B2 {} connection failed ({})'.format(operation, type(exc).__name__)) from None

    def _json(self, url: str, auth: str, body: dict | None=None, *, timeout: float=60) -> dict:
        data = json.dumps(body).encode() if body is not None else None
        with self._open(url, auth, data, timeout=timeout) as response:
            return json.loads(response.content)

    def list_files(self):
        body = {'bucketId': self.bucket_id, 'maxFileCount': 1000}
        if self.prefix:
            body['prefix'] = self.prefix
        page_number = 0
        while True:
            page_number += 1
            print('B2: Requesting file list page {:,}...'.format(page_number), file=sys.stderr, flush=True)
            page = self._json(self.api_url + API_PATH + 'b2_list_file_names', self.token, body)
            yield from page['files']
            cursor = page.get('nextFileName')
            if cursor is None:
                break
            if cursor <= body.get('startFileName', ''):
                raise ValueError('B2 file listing did not advance')
            body['startFileName'] = cursor

    def download(self, file_id: str, size: int, path: Path, *, progress: Callable[[int], None] | None=None) -> bool:
        version = path.with_suffix('.b2-id')
        if path.is_file() and path.stat().st_size == size and version.is_file() and (version.read_text(encoding='utf-8') == file_id):
            return False
        path.parent.mkdir(parents=True, exist_ok=True)
        url = self.download_url + API_PATH + 'b2_download_file_by_id?' + urlencode({'fileId': file_id})
        tmp = None
        try:
            with NamedTemporaryFile(dir=path.parent, delete=False) as out:
                tmp = Path(out.name)
                received = 0
                if progress is not None:
                    progress(received)
                with self._open(url, self.token) as response:
                    for chunk in response.iter_content(chunk_size=64 * 1024):
                        out.write(chunk)
                        received += len(chunk)
                        if progress is not None:
                            progress(received)
                if received != size:
                    message = 'Incomplete B2 download: {} ({} bytes, expected {} bytes)'
                    raise OSError(message.format(path.name, received, size))
            version.unlink(missing_ok=True)
            tmp.replace(path)
            version.write_text(file_id, encoding='utf-8')
            return True
        finally:
            if tmp is not None:
                tmp.unlink(missing_ok=True)

@dataclass(frozen=True)
class Partition:
    path: Path
    target_metric: str | None
    end_ms: int

def download_hive(client: B2Client, cache: Path) -> list[Partition]:
    parts = []
    downloaded = 0
    downloaded_bytes = 0
    next_report = time.monotonic()

    def report_progress(received: int=0, current_path: str | None=None, size: int=0) -> None:
        nonlocal next_report
        now = time.monotonic()
        if now < next_report:
            return
        next_report = now + 5.0
        message = 'B2: {:,} partitions checked ({:,} downloaded, {:,} cached), {:.1f} MiB transferred'.format(
            len(parts), downloaded, len(parts) - downloaded, (downloaded_bytes + received) / (1024 * 1024))
        if current_path is not None:
            message += ' | {}: {:,}/{:,} bytes'.format(current_path, received, size)
        print(message, file=sys.stderr, flush=True)
    for obj in client.list_files():
        name = obj['fileName']
        if not name.startswith(client.prefix):
            continue
        relative = name.removeprefix(client.prefix)
        match = PARTITION_PATH.fullmatch(relative)
        if match is None:
            continue
        timestamp = datetime.fromisoformat('{}T{}:00:00+00:00'.format(match['date'], match['hour']))
        target = TARGET_METRICS.get((match['source'], match['metric']))
        path = cache / relative
        size = obj['contentLength']
        try:
            fetched = client.download(
                obj['fileId'],
                size,
                path,
                progress=lambda received: report_progress(
                    received,
                    relative,
                    size))
        except OSError as exc:
            raise OSError('B2 download failed for {}: {}'.format(relative, exc)) from None
        if fetched:
            downloaded += 1
            downloaded_bytes += size
        parts.append(Partition(path, target, int(timestamp.timestamp()) * 1000 + 3600000))
        report_progress()
    cache_only = sum((part.target_metric is None for part in parts))
    print('B2 cache: {:,} downloaded ({:.1f} MiB), {:,} cached; {:,} partition(s) retained without a daily series.'.format(
        downloaded, downloaded_bytes / (1024 * 1024), len(parts) - downloaded, cache_only), flush=True)
    return parts

def import_hive(parts: list[Partition], full: bool=False) -> int:
    targets = {part.target_metric for part in parts if part.target_metric is not None}
    cutoffs = {metric: None if full else hive_io.latest_timestamp_ms(metric) for metric in targets}
    writer = hive_io.HiveWriter()
    with duckdb.connect() as reader:
        for part in parts:
            metric = part.target_metric
            if metric is None:
                continue
            cutoff = cutoffs[metric]
            if cutoff is not None and part.end_ms <= cutoff:
                continue
            '# The daily Hive can hold one value per metric and millisecond.'
            rows = reader.execute(
                '\n                SELECT ts_ms, value FROM read_parquet(?, hive_partitioning=false)\n                WHERE ts_ms >= coalesce(?, ts_ms)\n                QUALIFY row_number() OVER (PARTITION BY ts_ms ORDER BY input_id DESC, seq DESC) = 1\n            ', [
                    str(
                        part.path), cutoff])
            while (batch := rows.fetchmany(50000)):
                for ts_ms, value in batch:
                    writer.add(metric, ts_ms, value)
    writer.flush()
    return writer.total

def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--env', type=Path, required=True, help='B2 credentials file.')
    parser.add_argument('--cache', type=Path, required=True, help='Directory for the unchanged hourly Parquet files.')
    parser.add_argument('--full', action='store_true', help='Ignore daily Hive watermarks and merge all source rows.')
    args = parser.parse_args()
    try:
        credentials = load_credentials(args.env)
        with requests.Session() as session:
            print('B2: Authorizing at api.backblazeb2.com...', file=sys.stderr, flush=True)
            client = B2Client(credentials, session)
            print('B2: Authorization succeeded; listing and downloading partitions...', file=sys.stderr, flush=True)
            print('B2: API host:', urlsplit(client.api_url).hostname, file=sys.stderr, flush=True)
            print('B2: Download host:', urlsplit(client.download_url).hostname, file=sys.stderr, flush=True)
            parts = download_hive(client, args.cache)
        print('B2: Downloads checked; importing into the daily Hive...', file=sys.stderr, flush=True)
        count = import_hive(parts, full=args.full)
    except (OSError, ValueError, KeyError) as exc:
        raise SystemExit(f'ERROR: {exc}') from None
    print('B2 import done: {:,} samples merged into the daily Hive.'.format(count))
if __name__ == '__main__':
    main()