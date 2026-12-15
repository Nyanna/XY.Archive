"""HR Viewer application -- entry class on top of the stdlib HTTP server.

Two endpoints:

* **Statics**  -- ``GET /<file>`` serves the file of that name from the
  statics directory.
* **DB query** -- ``POST /api/query`` runs a single read-only DuckDB request
  and returns the result as an Apache Arrow IPC stream.
"""
from __future__ import annotations
import json
import mimetypes
import shutil
from datetime import datetime, timezone
from http import HTTPStatus
from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from urllib.parse import urlparse
from .arrow_ipc import ARROW_MIME
from .config import Config
from .store import create_store
DEFAULT_SEGMENT = 'raw'
DEFAULT_METRIC = 'heart_rate_generic'

class HrViewer:
    """The HR Viewer server: DuckDB-backed, statics-serving HTTP server."""

    def __init__(self, config: Config | None=None):
        self.config = config or Config()
        self.store = create_store(self.config)
        self.statics_dir = Path(self.config.statics_dir)

    def handle_get(self, handler: '_Handler') -> None:
        path = urlparse(handler.path).path
        rel = path.lstrip('/')
        if rel == '' and self.config.root_redirect:
            self._send_redirect(handler, self.config.root_redirect)
            return
        self._serve_static(handler, rel)

    def handle_post(self, handler: '_Handler') -> None:
        if urlparse(handler.path).path == '/api/query':
            self._api_query(handler)
        else:
            handler.send_error(HTTPStatus.NOT_FOUND, 'Not found')

    def _api_query(self, handler: '_Handler') -> None:
        length = int(handler.headers.get('Content-Length', 0) or 0)
        body = handler.rfile.read(length) if length else b''
        req = json.loads(body or b'{}')
        '# From here on nothing more is read from the client. Drop the'
        '# request-timeout'
        try:
            handler.connection.settimeout(300)
        except OSError:
            pass
        now_ms = _now_ms()
        kind = str(req.get('kind', 'series')).lower()
        '# default: 24h'
        start_ms = int(req.get('start', now_ms - 24 * 3600 * 1000))
        end_ms = int(req.get('end', now_ms))
        max_points = req.get('max_points')
        max_points = int(max_points) if max_points is not None else None
        fmt = str(req.get('format', 'arrow')).lower()
        if kind == 'dominance_daily':
            result = self.store.dominance_daily(start_ms, end_ms)
        elif kind == 'sleep_daily':
            result = self.store.sleep_daily(start_ms, end_ms, session=str(req.get('session', 'after')))
        else:
            '# "series"'
            result = self.store.series(
                segment=req.get(
                    'segment',
                    DEFAULT_SEGMENT),
                metric=req.get(
                    'metric',
                    DEFAULT_METRIC),
                start_ms=start_ms,
                end_ms=end_ms,
                max_points=max_points,
                agg=str(
                    req.get(
                        'agg',
                        'avg')))
        if fmt == 'json':
            cols = result.to_pydict()
            rows = len(next(iter(cols.values()))) if cols else 0
            self._send_json(
                handler, {
                    'start': start_ms, 'end': end_ms, 'rows': rows, 'columns': list(
                        cols.keys()), 'data': cols})
        else:
            self._send_bytes(handler, result.to_ipc(), ARROW_MIME, cache='no-store')

    def _serve_static(self, handler: '_Handler', rel: str) -> None:
        base = self.statics_dir.resolve()
        target = (base / rel).resolve()
        '# Prevent path traversal outside the statics directory.'
        if base != target and base not in target.parents:
            handler.send_error(HTTPStatus.FORBIDDEN, 'Forbidden')
            return
        self._send_file(handler, target)

    def _send_file(self, handler: '_Handler', path: Path) -> None:
        if not path.is_file():
            handler.send_error(HTTPStatus.NOT_FOUND, 'Not found')
            return
        self._rearm_write_timeout(handler)
        ctype = mimetypes.guess_type(str(path))[0] or 'application/octet-stream'
        handler.send_response(HTTPStatus.OK)
        handler.send_header('Content-Type', ctype)
        handler.send_header('Content-Length', str(path.stat().st_size))
        handler.end_headers()
        with path.open('rb') as f:
            '# streamed, low RAM'
            shutil.copyfileobj(f, handler.wfile)

    def _send_redirect(self, handler: '_Handler', url: str, status: HTTPStatus=HTTPStatus.FOUND) -> None:
        self._rearm_write_timeout(handler)
        handler.send_response(status)
        handler.send_header('Location', url)
        handler.send_header('Content-Length', '0')
        handler.end_headers()

    def _send_bytes(self, handler: '_Handler', payload: bytes, ctype: str, cache: str | None=None) -> None:
        self._rearm_write_timeout(handler)
        handler.send_response(HTTPStatus.OK)
        handler.send_header('Content-Type', ctype)
        handler.send_header('Content-Length', str(len(payload)))
        if cache:
            handler.send_header('Cache-Control', cache)
        handler.end_headers()
        handler.wfile.write(payload)

    def _send_json(self, handler: '_Handler', obj) -> None:
        self._send_bytes(handler, json.dumps(obj).encode('utf-8'), 'application/json')

    @staticmethod
    def _rearm_write_timeout(handler: '_Handler', seconds: float=15.0) -> None:
        """Bound the time spent writing the response to a stalled client,
        without limiting the (unrelated) time spent computing it."""
        try:
            handler.connection.settimeout(seconds)
        except OSError:
            pass
    '# Lifecycle hooks -- subclasses'
    '# pragma: no cover - default no-op'

    def on_start(self) -> None:
        pass
    '# pragma: no cover - default no-op'

    def on_stop(self) -> None:
        pass

    def run(self) -> None:
        cfg = self.config
        httpd = _Server((cfg.host, cfg.port), _Handler)
        httpd.viewer = self
        print(f'[hrviewer] serving on http://{cfg.host}:{cfg.port}  (hive={cfg.hive_path})', flush=True)
        self.on_start()
        try:
            httpd.serve_forever()
        except KeyboardInterrupt:
            pass
        finally:
            httpd.shutdown()
            httpd.server_close()
            self.on_stop()
            self.store.close()

class _Server(HTTPServer):
    """Sequential HTTP server (one request at a time) holding a reference
    to the owning HrViewer."""
    allow_reuse_address = True
    viewer: HrViewer

class _Handler(BaseHTTPRequestHandler):
    server_version = 'HrViewer/0.1'
    timeout = 15

    def handle_timeout(self) -> None:
        """# Called by socketserver when `self.timeout` elapses while waiting"""
        '# for the client. Just drop the connection instead of hanging.'
        self.close_connection = True
    '# noqa: N802 (stdlib naming)'

    def do_GET(self) -> None:
        self._guard(self.server.viewer.handle_get)
    '# noqa: N802 (stdlib naming)'

    def do_POST(self) -> None:
        self._guard(self.server.viewer.handle_post)
    '# noqa: N802 (stdlib naming)'

    def do_OPTIONS(self) -> None:
        if not self.path.startswith('/api/'):
            self.send_error(HTTPStatus.NOT_FOUND, 'Not found')
            return
        self.send_response(HTTPStatus.NO_CONTENT)
        self.send_header('Access-Control-Allow-Methods', 'GET, POST, OPTIONS')
        self.send_header('Access-Control-Allow-Headers', 'Content-Type')
        self.end_headers()

    def end_headers(self) -> None:
        if getattr(self, 'path', '').startswith('/api/'):
            self.send_header('Access-Control-Allow-Origin', '*')
        super().end_headers()

    def _guard(self, fn) -> None:
        try:
            fn(self)
        except BrokenPipeError:
            pass
        except TimeoutError:
            '# Client stopped sending (read timeout) or stopped reading'
            '# (write timeout, see _rearm_write_timeout). Just drop it.'
            self.close_connection = True
        except Exception as exc:
            '# keep the server alive on request errors'
            self.send_error(HTTPStatus.INTERNAL_SERVER_ERROR, str(exc))

    def log_message(self, fmt: str, *args) -> None:
        print(f'[hrviewer] {self.address_string()} {fmt % args}', flush=True)

def _now_ms() -> int:
    return int(datetime.now(tz=timezone.utc).timestamp() * 1000)