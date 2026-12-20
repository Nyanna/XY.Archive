Die Pipeline in `/home/user/xyan/XY.Archiv/hrviewer/run_pipeline.py` braucht eine neue zusätzliche Anbindung.

Das Einlesen der Daten aus der GadgetBridge DB fällt bald weg. Über Backblaze gibt es jetzt das nachfolgend spezifizierte neue Format.
Abstrahiere und extrahiere, wo notwendig. Baue ein neues Flag ein das seine Daten selbst in ein Verzeichnis aus Backblaze herunterlädt und analog der DB verarbeitet.
Es sollten keine Rohdaten Fehlen. Die Jitterkorrektur mit der Frame Mittelung ist für den neuen Modus obsolete.

Die B2 Bucket Credentials liegen in der `.env` im Format (kein SDK Verwenden):

bucket:
hrv-collecct
keyID:
00********000000000a
keyName:
hrv-collect
applicationKey:
K0*******************M
  

[include](/home/user/xyan/XY.Archiv/hrvapp/docs/raw-data-export.md)
[include](/home/user/xyan/XY.Archiv/hrvapp/project/index.md)
Result Stats: id=1335612612, total: 5881, in: 5660, out: 221, total: 0
Tool:
```yaml
id: call_9b04e7cd6a194400997f2a09fb331e7c
tool: ast_retrieve
arguments:
  outline:
  - /home/user/xyan/XY.Archiv/hrviewer/run_pipeline.py
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp/src/main/java
    pattern: class HiveUpload|b2_authorize_account|b2_list_file_names
    file_include_mask:
    - '*.java'
    file_exclude_mask:
    - '*.min.*'
    - '*.generated.*'
    dir_exclude_mask:
    - .git
    - build
    limit: 15
  - directory:
    - /home/user/xyan/XY.Archiv/hrviewer
    pattern: run_pipeline|frame_averag
    file_include_mask:
    - '*.py'
    - '*.toml'
    - requirements*.txt
    file_exclude_mask:
    - '*.min.*'
    - '*.generated.*'
    dir_exclude_mask:
    - .git
    - .venv
    - venv
    - build
    - __pycache__
    limit: 40
  reason: "Die bestehende Pipeline und den Android-Uploader lokalisieren, ohne die Zugangsdaten zu lesen."
```
/call call_9b04e7cd6a194400997f2a09fb331e7c
ToolResult:
```yaml
id: call_9b04e7cd6a194400997f2a09fb331e7c
result:
  search:
    results:
    - directory:
      - /home/user/xyan/XY.Archiv/hrvapp/src/main/java
      matches:
      - path: xy/hrvapp/upload/B2Client.java
        matches:
        - private static final String AUTHORIZE = "b2_authorize_account";
        - private static final String LIST = "b2_list_file_names";
      - path: xy/hrvapp/upload/HiveUpload.java
        matches:
        - "final class HiveUpload {"
    - directory:
      - /home/user/xyan/XY.Archiv/hrviewer
      matches:
      - path: gadgetbridge_migrate.py
        matches:
        - "# Default working DB (the file run_pipeline.py downloads to). The concrete"
      - path: run_pipeline.py
        matches:
        - "def run_pipeline_once(db_file: Path, passthrough_args: list[str]) -> None:"
        - "run_pipeline_once(db_file, passthrough_args)"
        - "run_pipeline_once(DB_PATH, passthrough_args)"
  outline:
    results:
    - path: /home/user/xyan/XY.Archiv/hrviewer/run_pipeline.py
      nodes:
      - id: yZtU0B|D0wbre
        excert: '''#!/usr/bin/env python3'''
      - id: CEmnyK|0MBlLT
        excert: import argparse
      - id: vstYZC|RuJf4s
        excert: HERE = Path(__file__).parent
      - id: fHRp9w|BG4emz
        excert: HIVE_GIT_BRANCH = 'master'
      - id: xDtrS8|zQCTyi
        excert: '''# key. Merged into the subprocess env for every git call in sync_hive().'''
      - id: git
        excert: "def _git(args: list[str]) -> None:"
        docstring: "Run a git command against the local Hive repo, abort pipeline on error."
      - id: git_soft
        excert: "def _git_soft(args: list[str]) -> bool:"
        docstring: Run a git command against the local Hive repo without aborting the pipeline. Us…
      - id: origin_configured
        excert: "def _origin_configured() -> bool:"
        docstring: Whether the local Hive repo has a usable `origin` remote to sync with.
      - id: same_path
        excert: "def _same_path(a: Path, b: Path) -> bool:"
      - id: ensure_hive_repo
        excert: "def _ensure_hive_repo() -> None:"
        docstring: "Make sure the local Hive dir is a git repo, wiring up `origin` if useful. When …"
      - id: sync_hive
        excert: "def sync_hive(direction: str) -> None:"
        docstring: Sync the local Hive with the remote Git repo over ssh — robustly. direction="pu…
      - id: SameSize
        excert: "class _SameSize(Exception):"
      - id: ensure_db
        excert: "def ensure_db() -> float:"
        docstring: Download DB if remote size differs from local. Returns elapsed time (0.0 if ski…
      - id: run
        excert: "def run(script: str, args: list[str]) -> None:"
        docstring: "Run a Python script as subprocess, print its runtime, abort pipeline on error."
      - id: run_pipeline_once
        excert: "def run_pipeline_once(db_file: Path, passthrough_args: list[str]) -> None:"
        docstring: Import one source DB and run the aggregators over the resulting Hive. The concr…
      - id: main
        excert: "def main() -> None:"
      - id: nmZoXZ|LQFRim
        excert: "if __name__ == '__main__':"
```
Result Stats: id=1062865254, total: 6910, in: 1018, out: 235, read: 5657, total: 0
Tool:
```yaml
id: call_43ccf8c1a9ea4621b18a73ff0356b5b4
tool: ast_retrieve
arguments:
  find:
  - paths:
    - /home/user/xyan/XY.Archiv/hrviewer/run_pipeline.py
    regexp: (?s)\A#!
    node_type: module
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrviewer
    pattern: "^def |^\\[project\\]|^[[:blank:]]*pyarrow"
    intent: survey
    file_include_mask:
    - '*.py'
    - '*.toml'
    - requirements*.txt
    file_exclude_mask:
    - '*.min.*'
    - '*.generated.*'
    dir_exclude_mask:
    - .git
    - .venv
    - venv
    - build
    - __pycache__
    limit: 50
  outline:
  - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/upload/B2Client.java
  - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/upload/HiveUpload.java
  reason: "Pipeline-Modi, Aggregatoren und das B2-Protokoll des Uploaders ermitteln."
```
/call call_43ccf8c1a9ea4621b18a73ff0356b5b4
ToolResult:
```yaml
id: call_43ccf8c1a9ea4621b18a73ff0356b5b4
result:
  search:
    results:
    - directory:
      - /home/user/xyan/XY.Archiv/hrviewer
      matches:
      - path: fix_heart_rate_xiaomi_activity.py
        notice: 2 additional matches hidden
        matches:
        - "def load_source(db_path: Path) -> pd.DataFrame:"
      - path: gadgetbridge_migrate.py
        notice: 6 additional matches hidden
        matches:
        - "def _to_ms(raw, ts_unit: str) -> int:"
      - path: hive_io.py
        notice: 11 additional matches hidden
        matches:
        - "def _segment_for(metric: str) -> str:"
      - path: hrv_aggregate.py
        notice: 11 additional matches hidden
        matches:
        - "def load_rr_data(min_ts_ms=None):"
        - "def compute_dfa_alpha1(rr_values):"
        - "def _resample_rr_2hz(ts_ms, rr_ms):"
        - "def compute_cpc_metrics(ts_ms, rr_ms):"
        - "def compute_band_power(rr_values, freq_ranges, detrend=\"constant\"):"
        - "def compute_ulf_power(t_ms: np.ndarray, rr: np.ndarray) -> dict | None:"
        - "def _compute_basic(rr: np.ndarray, ts_minute: np.ndarray) -> dict:"
        - def _compute_spectral(
        - def _compute_ulf(
        - "def _compute_dfa(all_rr: np.ndarray, hi: int, win_beats: int) -> float | None:"
        - def _compute_cpc_minute(
        - def _finalize_hf_peak_stability(
        - def compute_minute_metrics(
        - "def delete_output_series():"
      - path: pyproject.toml
        matches:
        - "[project]"
      - path: requirements.txt
        matches:
        - pyarrow==20.0.0
      - path: rr_quality.py
        notice: 6 additional matches hidden
        matches:
        - "def correct_artifacts(rr):"
      - path: run_pipeline.py
        notice: 9 additional matches hidden
        matches:
        - "def _git(args: list[str]) -> None:"
      - path: spectral_bands_aggregate.py
        notice: 9 additional matches hidden
        matches:
        - "def lombscargle_psd(t_sec, rr_corr, freqs):"
      - path: scripts/ap_monitor.py
        notice: 12 additional matches hidden
        matches:
        - "def emit(kind, src, **fields):"
        - "def ber_read(data, pos):"
      - path: scripts/testserver.py
        matches:
        - "def main():"
      - path: scripts/mibs/fix.py
        notice: 1 additional matches hidden
        matches:
        - "def fix_enum(m):"
      - path: smarthome/smarthome_generated.py
        notice: 8 additional matches hidden
        matches:
        - "def allOff():"
      - path: src/xy/hrv/viewer/__main__.py
        notice: 1 additional matches hidden
        matches:
        - "def build_config(argv: list[str] | None = None) -> Config:"
      - path: src/xy/hrv/viewer/app.py
        matches:
        - "def _now_ms() -> int:"
      - path: src/xy/hrv/viewer/arrow_ipc.py
        notice: 4 additional matches hidden
        matches:
        - "def stream_to_ipc(source) -> bytes:"
      - path: src/xy/hrv/viewer/config.py
        matches:
        - "def _env(name: str, default: str) -> str:"
      - path: src/xy/hrv/viewer/db.py
        notice: 1 additional matches hidden
        matches:
        - "def _py(v):"
      - path: src/xy/hrv/viewer/fpstore.py
        notice: 1 additional matches hidden
        matches:
        - "def _empty(columns: list[str]) -> ColumnsResult:"
      - path: src/xy/hrv/viewer/store.py
        matches:
        - "def create_store(config: Config) -> Store:"
      - path: src/xy/mqttduck/__main__.py
        notice: 1 additional matches hidden
        matches:
        - "def build_config(argv: list[str] | None = None) -> tuple[MqttConfig, argparse.Namespace]:"
      - path: src/xy/mqttduck/backfill.py
        notice: 1 additional matches hidden
        matches:
        - "def _day_start_ms(d: date) -> int:"
      - path: src/xy/mqttduck/transform.py
        notice: 2 additional matches hidden
        matches:
        - "def _now_ms() -> int:"
      - path: src/xy/mqttduck/writer.py
        matches:
        - "def create_sink(cfg: MqttConfig, store) -> Sink:"
      - path: src/xy/smarthome/cron.py
        matches:
        - "def _parse_field(spec: str, lo: int, hi: int) -> set[int]:"
      - path: src/xy/smarthome/engine.py
        notice: 2 additional matches hidden
        matches:
        - "def _truthy(v) -> bool:"
      - path: src/xy/smarthome/web.py
        notice: 3 additional matches hidden
        matches:
        - "def handle_get(viewer, engine: SmartHomeEngine, handler) -> bool:"
      - path: src/xy/smarthome/tracking/config.py
        notice: 2 additional matches hidden
        matches:
        - "def _default_aps() -> list[AccessPoint]:"
      - path: src/xy/smarthome/tracking/dhcp.py
        notice: 1 additional matches hidden
        matches:
        - "def parse_dhcp(p: bytes) -> dict:"
      - path: src/xy/smarthome/tracking/distance.py
        matches:
        - "def estimate_distance(percent: int | None, is_5ghz: bool, tx_dbm: float, exponent: float) -> tuple[float | None, bool]:"
      - path: src/xy/smarthome/tracking/model.py
        matches:
        - "def norm_mac(value) -> str | None:"
      - path: src/xy/smarthome/tracking/snmp.py
        notice: 8 additional matches hidden
        matches:
        - "def _length(n: int) -> bytes:"
      - path: src/xy/smarthome/tracking/tracker.py
        matches:
        - "def _iso(ts: float | None) -> str | None:"
      - path: src/xy/smarthome/tracking/vendors/dlink_dap2610/__init__.py
        matches:
        - "def create_workers(tracker) -> list:"
      - path: src/xy/smarthome/tracking/vendors/dlink_dap2610/snmp.py
        notice: 2 additional matches hidden
        matches:
        - "def _split(entries: list[tuple[str, object]], base: str) -> dict[str, dict[int, object]]:"
      - path: src/xy/smarthome/tracking/vendors/dlink_dap2610/syslog.py
        matches:
        - "def parse_syslog(message: str, src_ip: str, ts: float | None=None) -> StationEvent | None:"
      warnings:
      - "Limit of 50 matches reached (total 154); narrow pattern, directory or the file/dir masks."
  outline:
    results:
    - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/upload/B2Client.java
      nodes:
      - id: Vo1dsc|QBgTfM
        excert: import org.json.JSONArray;
      - id: B2Client
        excert: "final class B2Client {"
        children:
        - id: B2Client.jgd3lo|1w5o0E
          excert: private static final String AUTHORIZE = "b2_authorize_account";
        - id: B2Client.B2Client
          excert: "B2Client(OkHttpClient http, B2Credentials credentials, Guard guard)"
        - id: B2Client.prefix
          excert: String prefix() throws IOException
        - id: B2Client.listSizes
          excert: "Map<String, Long> listSizes(Set<String> names) throws IOException"
        - id: B2Client.upload
          excert: "void upload(String name, String sha1, RequestBody body) throws IOException"
        - id: B2Client.uploadTarget
          excert: private UploadTarget uploadTarget() throws IOException
        - id: B2Client.accountCall
          excert: "private JSONObject accountCall(String operation, AccountRequest request) throws…"
        - id: B2Client.session
          excert: private Session session() throws IOException
        - id: B2Client.exchange
          excert: "private JSONObject exchange(String operation, Request request) throws IOExcepti…"
        - id: B2Client.cancel
          excert: void cancel()
        - id: B2Client.apiRequest
          excert: "private static Request.Builder apiRequest(Session auth, String operation)"
        - id: B2Client.apiUrl
          excert: "private static HttpUrl apiUrl(Session auth, String operation)"
        - id: B2Client.https
          excert: private static HttpUrl https(String value) throws IOException
        - id: B2Client.malformed
          excert: private static IOException malformed(String operation)
        - id: B2Client.encodeName
          excert: static String encodeName(String name)
        - id: B2Client.Guard
          excert: "@FunctionalInterface interface Guard {"
          children:
          - id: B2Client.Guard.check
            excert: abstract void check() throws IOException
        - id: B2Client.AccountRequest
          excert: "@FunctionalInterface private interface AccountRequest {"
          children:
          - id: B2Client.AccountRequest.build
            excert: abstract Request build(Session auth) throws JSONException
        - id: B2Client.Session
          excert: "private record Session(HttpUrl url, String token, String bucketId, String prefi…"
        - id: B2Client.UploadTarget
          excert: "private record UploadTarget(HttpUrl url, String token) {"
        - id: B2Client.ConfigurationFailure
          excert: "static final class ConfigurationFailure extends IOException {"
          children:
          - id: B2Client.ConfigurationFailure.ConfigurationFailure
            excert: ConfigurationFailure(String message)
        - id: B2Client.HttpFailure
          excert: "static final class HttpFailure extends IOException {"
          children:
          - id: B2Client.HttpFailure.XErmaP|rnU9iM
            excert: private final String operation;
          - id: B2Client.HttpFailure.HttpFailure
            excert: "HttpFailure(String operation, int status)"
          - id: B2Client.HttpFailure.retryable
            excert: boolean retryable()
    - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/upload/HiveUpload.java
      nodes:
      - id: EbqnmT|NLXWwV
        excert: import java.io.IOException;
      - id: HiveUpload
        excert: "final class HiveUpload {"
        children:
        - id: HiveUpload.vbC93N|qCuYAZ
          excert: private static final MediaType PARQUET = MediaType.get("application/vnd.apache.…
        - id: HiveUpload.sync
          excert: "static int sync(Path root, B2Client b2, B2Client.Guard guard) throws IOException"
        - id: HiveUpload.sha1
          excert: "private static String sha1(FileChannel file, B2Client.Guard guard) throws IOExc…"
        - id: HiveUpload.body
          excert: "private static RequestBody body(FileChannel file, long length, B2Client.Guard g…"
        - id: HiveUpload.transfer
          excert: "private static void transfer(FileChannel file, B2Client.Guard guard, Chunk sink…"
        - id: HiveUpload.Chunk
          excert: "@FunctionalInterface private interface Chunk {"
          children:
          - id: HiveUpload.Chunk.write
            excert: "abstract void write(byte[] bytes, int offset, int count) throws IOException"
  find:
    results:
    - path: /home/user/xyan/XY.Archiv/hrviewer/run_pipeline.py
      nodes: no match
```
Result Stats: id=220960140, total: 9631, in: 2675, out: 284, read: 6672, total: 0
Tool:
```yaml
id: call_4c0d293c52bb40e4bef2529ed39cae59
tool: ast_retrieve
arguments:
  read:
  - path: /home/user/xyan/XY.Archiv/hrviewer/run_pipeline.py
    ids:
    - CEmnyK|0MBlLT
    - vstYZC|RuJf4s
    - run_pipeline_once
    - main
    - run
    - ensure_db
  - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/upload/B2Client.java
    ids:
    - B2Client.listSizes
    - B2Client.session
  - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/upload/HiveUpload.java
    ids:
    - HiveUpload.sync
  outline:
  - /home/user/xyan/XY.Archiv/hrviewer/gadgetbridge_migrate.py
  - /home/user/xyan/XY.Archiv/hrviewer/hive_io.py
  - /home/user/xyan/XY.Archiv/hrviewer/hrv_aggregate.py
  - /home/user/xyan/XY.Archiv/hrviewer/spectral_bands_aggregate.py
  - /home/user/xyan/XY.Archiv/hrviewer/rr_quality.py
  reason: "Lesen, wie DB-Import, Tages-Hive, RR-Zeitbehandlung und B2-Präfixe zusammenhängen."
```
/call call_4c0d293c52bb40e4bef2529ed39cae59
ToolResult:
```yaml
id: call_4c0d293c52bb40e4bef2529ed39cae59
result:
  outline:
    results:
    - path: /home/user/xyan/XY.Archiv/hrviewer/gadgetbridge_migrate.py
      nodes:
      - id: fwGBve|36FcS4
        excert: '''#!/usr/bin/env python3'''
      - id: if2Stq|rFWIEj
        excert: '"\nGadgetbridge SQLite -> Hive (DuckDB/Parquet) replication\n==================…'
      - id: uOg43L|nE3SXY
        excert: import argparse
      - id: QVujaH|ADjZWK
        excert: '''# --- Source -----------------------------------------------------------'''
      - id: Ey6SQp|XotngM
        excert: '''# --- Mapping ----------------------------------------------------------'''
      - id: vM2cJF|mnDR8t
        excert: "MAPPINGS = [{'table': 'GENERIC_HEART_RATE_SAMPLE',"
      - id: OBx3Kr|O9E28X
        excert: PROGRESS_EVERY = 500000
      - id: DePMIh|wiKMVm
        excert: RR_REIMPORT_MARGIN_MS = 60000
      - id: to_ms
        excert: "def _to_ms(raw, ts_unit: str) -> int:"
      - id: from_ms_native
        excert: "def _from_ms_native(ms: int, ts_unit: str) -> int:"
        docstring: Convert a ms watermark back into the source column's native unit.
      - id: reconstruct_beat_times
        excert: "def _reconstruct_beat_times(ts_ms: int, rr_list: list, gap_prev_ms: int | None, gap_next_ms: int | None) -> list:"
        docstring: Assign each beat of one packet a unique timestamp around ts_ms. A packet report…
      - id: iter_rr_packets
        excert: "def _iter_rr_packets(cursor, ts_unit: str, counter: list):"
        docstring: "Yield (ts_ms, rr_list) per device packet from a (TIMESTAMP, SEQ)-ordered cursor…"
      - id: replicate_rr_mapping
        excert: "def replicate_rr_mapping(sqlite_conn, writer: VMWriter, mapping: dict, force: bool):"
        docstring: "RR-specific replication: resolve each SEQ packet into a single rr_interval_ms s…"
      - id: replicate_mapping
        excert: "def replicate_mapping(sqlite_conn, writer: VMWriter, mapping: dict, force: bool):"
      - id: main
        excert: "def main():"
      - id: nmZoXZ|LQFRim
        excert: "if __name__ == '__main__':"
    - path: /home/user/xyan/XY.Archiv/hrviewer/hive_io.py
      nodes:
      - id: fwGBve|36FcS4
        excert: '''#!/usr/bin/env python3'''
      - id: dpgMwH|s4ipFo
        excert: '''\nLocal DuckDB/Parquet Hive I/O helper.\n=====================================…'
      - id: 4aNP1x|v9pWMz
        excert: import atexit
      - id: H6bOo0|HqAJrH
        excert: '''# --- Configuration ----------------------------------------------------'''
      - id: segment_for
        excert: "def _segment_for(metric: str) -> str:"
        docstring: "Map a metric name to its Hive segment (hrv_* -> hrv, else raw)."
      - id: NQLG04|fJVsnw
        excert: '''# --- DuckDB connection ------------------------------------------------'''
      - id: connect
        excert: "def _connect() -> 'duckdb.DuckDBPyConnection':"
        docstring: Lazily open the shared connection. Backed by a throwaway on-disk database so la…
      - id: cleanup
        excert: "def _cleanup() -> None:"
      - id: metric_glob
        excert: "def _metric_glob(metric: str) -> str:"
      - id: metric_dir
        excert: "def _metric_dir(metric: str) -> Path:"
      - id: has_files
        excert: "def _has_files(metric: str) -> bool:"
      - id: GtqSwo|rIxAFt
        excert: '''# --- Writer -----------------------------------------------------------'''
      - id: HiveWriter
        excert: "class HiveWriter:"
        docstring: Buffers samples and merge-writes them into the Hive. w = HiveWriter() w.add("he…
        children:
        - id: HiveWriter.TNBw7l|MbCTBh
          excert: '''Buffers samples and merge-writes them into the Hive.\n\n        w = HiveWriter…'
        - id: HiveWriter.init
          excert: "def __init__(self, batch_samples: int=DEFAULT_BATCH_SAMPLES):"
        - id: HiveWriter.add
          excert: "def add(self, name: str, ts_ms: int, value: float) -> None:"
        - id: HiveWriter.stage
          excert: "def _stage(self) -> None:"
        - id: HiveWriter.flush
          excert: "def flush(self) -> None:"
        - id: HiveWriter.merge
          excert: "def _merge(self) -> None:"
        - id: HiveWriter.merge_partition
          excert: "def _merge_partition(self, segment: str, metric: str, dt: str) -> None:"
      - id: 8iRUhp|Nc8O7K
        excert: '''# Backwards-compatible alias (call sites still say VMWriter).'''
      - id: force_flush
        excert: "def force_flush() -> bool:"
        docstring: "No-op: merge-on-write already made every flush() durable & queryable."
      - id: MwEY5N|bDVNxe
        excert: '''# --- Watermarks -------------------------------------------------------'''
      - id: latest_timestamp_ms
        excert: "def latest_timestamp_ms(metric: str, lookback: str='3650d') -> int | None:"
        docstring: "Newest sample timestamp (ms) for a metric, or None. `lookback` is accepted for …"
      - id: NKaSDg|Rakt9l
        excert: '''# --- Deletion ---------------------------------------------------------'''
      - id: delete_series
        excert: "def delete_series(metric: str) -> None:"
        docstring: Delete every sample of a metric (used by the aggregators' --full path).
      - id: Uy9hjr|VIp4kF
        excert: '''# --- Reads ------------------------------------------------------------'''
      - id: export
        excert: "def export(metric: str, start_ms: int | None=None, end_ms: int | None=None):"
        docstring: "Return (timestamps_ms, values) for a metric, ascending by ts. Used for presence…"
      - id: load_rr_intervals_chunks
        excert: "def load_rr_intervals_chunks(min_ts_ms: int | None=None, max_ts_ms: int | None=None, chunk_rows: int=DEFAULT_CSV_CHUNK_ROWS):"
        docstring: "Stream rr_interval_ms as (ts_ms, rr) numpy chunks, ascending by ts. rr_interval…"
      - id: load_rr_intervals
        excert: "def load_rr_intervals(min_ts_ms: int | None=None, max_ts_ms: int | None=None):"
        docstring: Full-series convenience wrapper around load_rr_intervals_chunks().
    - path: /home/user/xyan/XY.Archiv/hrviewer/hrv_aggregate.py
      nodes:
      - id: Qx9u2q|hySQmC
        excert: '''#!/usr/bin/env python3'''
      - id: CEmnyK|6731RL
        excert: import argparse
      - id: SLdvn7|3SywL0
        excert: '''# --- Hive (DuckDB/Parquet) I/O ------------------------------------'''
      - id: 7TaEDe|jYDj4I
        excert: GAP_THRESHOLD_MS = 5000
      - id: sE7Hdz|ikfosA
        excert: FS_CPC = 2.0
      - id: QZpv4D|nvVI0f
        excert: '''# finalized (= half-window rounded up to whole minutes). Drives both the'''
      - id: NQLFNf|14iP68
        excert: "'#   Layer 2 (apply_quality_filter, in load_rr_data): block exclusion of'"
      - id: Wmppjl|SLp98g
        excert: "'# VAGAL_BALANCE normalization: RMSSD/SDNN of healthy adults at rest'"
      - id: CDAB4o|0XJhur
        excert: "'#   B7B8_OFF = VLF / (LF + HF + VLF)   in [ 0,  1]   congruence-vs-divergence'"
      - id: load_rr_data
        excert: "def load_rr_data(min_ts_ms=None):"
        docstring: "Load RR intervals from Victoria Metrics as (ts_ms, rr) tuples. rr_interval_ms i…"
      - id: compute_dfa_alpha1
        excert: "def compute_dfa_alpha1(rr_values):"
      - id: BmNNOb|ZYOksL
        excert: "'# Hz, Task Force (1996) recommendation for RR-tachogram resampling'"
      - id: resample_rr_2hz
        excert: "def _resample_rr_2hz(ts_ms, rr_ms):"
        docstring: Resample artifact-corrected RR series to FS_CPC Hz uniform grid. Returns (t_uni…
      - id: compute_cpc_metrics
        excert: "def compute_cpc_metrics(ts_ms, rr_ms):"
        docstring: Compute CPC LFC-ratio and HF peak frequency from an RR window. Cardiopulmonary …
      - id: compute_band_power
        excert: "def compute_band_power(rr_values, freq_ranges, detrend='constant'):"
        docstring: Compute integrated band power via cubic-spline resampling + Welch PSD. Task-For…
      - id: compute_ulf_power
        excert: "def compute_ulf_power(t_ms: np.ndarray, rr: np.ndarray) -> dict | None:"
        docstring: Lomb-Scargle ULF power on irregularly-sampled RR with gaps. Operates directly o…
      - id: compute_basic
        excert: "def _compute_basic(rr: np.ndarray, ts_minute: np.ndarray) -> dict:"
        docstring: "Time-domain and vagal metrics for one minute slice. rr: float array of RR inter…"
      - id: compute_spectral
        excert: "def _compute_spectral(all_ts: np.ndarray, all_rr: np.ndarray, minute_start: int, lf_hf_win_ms: int, vlf_win_ms: int) -> tuple:"
        docstring: "LF, HF, VLF band power + LF/HF ratio + B7B8 axes. LF and HF share one Welch PSD…"
      - id: compute_ulf
        excert: "def _compute_ulf(all_ts: np.ndarray, all_rr: np.ndarray, minute_start: int, win_ms: int) -> tuple:"
        docstring: "ULF band powers from a symmetric window around minute_start. Returns (ulf_ms2, …"
      - id: compute_dfa
        excert: "def _compute_dfa(all_rr: np.ndarray, hi: int, win_beats: int) -> float | None:"
        docstring: DFA alpha1 from the last win_beats RR intervals ending at index hi.
      - id: compute_cpc_minute
        excert: "def _compute_cpc_minute(all_ts: np.ndarray, all_rr: np.ndarray, minute_start: int, win_ms: int) -> tuple:"
        docstring: CPC LFC-ratio and HF peak frequency from a window centered at T+30s. Window pla…
      - id: finalize_hf_peak_stability
        excert: "def _finalize_hf_peak_stability(target_rows: list, peak_context: list, half_win_ms: int) -> None:"
        docstring: "Compute HF_PEAK_STABILITY in-place for target_rows. peak_context: list of (time…"
      - id: compute_minute_metrics
        excert: "def compute_minute_metrics(all_ts, all_rr, sorted_minutes, minute_lo, minute_hi, minute_counts, skip_minutes=None):"
        docstring: "Process a slice of minute bins. Returns (rows, perf_dict). all_ts/all_rr: full …"
      - id: c2Uilj|e2Iv87
        excert: "'# Derived per-minute fields, in the row-dict key form produced by'"
      - id: g2FVg8|Jj0vWL
        excert: "OUT_FIELDS = ["
      - id: delete_output_series
        excert: "def delete_output_series():"
        docstring: Wipe all hrv_* output series (used by --full to avoid duplicates).
      - id: get_max_source_rr_ts
        excert: "def get_max_source_rr_ts():"
        docstring: "Return the newest RR sample timestamp in VM as ms epoch int, or None."
      - id: get_max_stored_minute
        excert: "def get_max_stored_minute():"
        docstring: "Return MAX stored minute (ms epoch int) from VM, or None if empty."
      - id: get_existing_minutes
        excert: "def get_existing_minutes(since_ms=None):"
        docstring: "Return set of minute starts (ms epoch, int) already stored in VM. Presence is r…"
      - id: write_results_vm
        excert: "def write_results_vm(writer, rows):"
        docstring: Emit each row's non-None fields as VM samples at the minute timestamp. Returns …
      - id: MinuteBins
        excert: "class MinuteBins(NamedTuple):"
        docstring: RR samples grouped into per-minute bins for windowed processing. all_ts/all_rr:…
      - id: parse_args
        excert: "def parse_args():"
      - id: plan_incremental_load
        excert: "def plan_incremental_load(full):"
        docstring: "Decide the RR-load cutoff and skip-set for this run. Returns (min_ts_ms, existi…"
      - id: load_rr_window
        excert: "def load_rr_window(min_ts_ms):"
        docstring: Load RR intervals (incremental cutoff applied) and report the range. Returns th…
      - id: build_minute_bins
        excert: "def build_minute_bins(rr_data, n_existing=0, limit_minutes=None) -> MinuteBins:"
        docstring: Bin loaded RR samples by minute. See MinuteBins for the fields. n_existing is o…
      - id: process_batches
        excert: "def process_batches(writer, bins: MinuteBins, existing_minutes):"
        docstring: Run the batched compute -> finalize -> write pipeline. HF_PEAK_STABILITY needs …
      - id: print_summary
        excert: "def print_summary(stats):"
        docstring: Print the timing summary and upsert sample from a process_batches result.
      - id: main
        excert: "def main():"
      - id: nmZoXZ|LQFRim
        excert: "if __name__ == '__main__':"
    - path: /home/user/xyan/XY.Archiv/hrviewer/spectral_bands_aggregate.py
      nodes:
      - id: fwGBve|36FcS4
        excert: '''#!/usr/bin/env python3'''
      - id: YSQNg1|lKuimi
        excert: "\"\\nPer-minute HRV band power aggregator (Lomb-Scargle, individualized bands)\\n=…"
      - id: CEmnyK|cgwZIr
        excert: import argparse
      - id: 234G1R|o9mYjA
        excert: '''# --- Hive (DuckDB/Parquet) I/O ------------------------------------'''
      - id: d1pWO2|gWKfzI
        excert: '''# --- IBI sanity (matches hrv_aggregate.py) --------------------------'''
      - id: PguBOm|36uN6C
        excert: "'# Each band: (column_name, f_low_hz, f_high_hz, center_hz_for_grid)'"
      - id: bNpy7a|ibCOAh
        excert: "BANDS = ["
      - id: zpT3EZ|d4T3a4
        excert: "BAND_NAMES = [b[0] for b in BANDS]"
      - id: krV9lz|XUkFpn
        excert: "TIER_WINDOWS = [('circadian', 48 *"
      - id: urR0f7|UgeDIo
        excert: '''# Largest backward-looking window — for incremental RR loading.'''
      - id: lombscargle_psd
        excert: "def lombscargle_psd(t_sec, rr_corr, freqs):"
        docstring: Detrended Lomb-Scargle PSD in ms²/Hz (factor 2 → Parseval).
      - id: delete_output_series
        excert: "def delete_output_series():"
        docstring: Wipe all hrv_band_* output series (used by --full to avoid duplicates).
      - id: get_existing_minutes
        excert: "def get_existing_minutes(since_ms=None):"
        docstring: "Return set of minute starts (ms epoch, int) already stored in VM. Presence is r…"
      - id: load_rr_data
        excert: "def load_rr_data(min_ts_ms=None):"
        docstring: "Load RR samples from VM as (ts_ms, rr) numpy arrays, or (None, None). rr_interv…"
      - id: integrate_band
        excert: "def integrate_band(freqs, psd, f_lo, f_hi):"
      - id: compute_minute
        excert: "def compute_minute(ts_all, rr_all, minute_start_ms, tier_freq_grids, tier_band_indices, n_beats_minute):"
        docstring: One row of band-power values for the minute starting at `minute_start_ms`. Each…
      - id: write_rows
        excert: "def write_rows(writer, rows):"
        docstring: Emit each row's band powers as VM samples at the minute timestamp. None band va…
      - id: build_freq_grids
        excert: "def build_freq_grids():"
        docstring: Precompute per-tier frequency grids and band-edge lookups from constants.
      - id: process_minutes
        excert: "def process_minutes(writer, ts, rr, existing, sorted_minutes, minute_counts, tier_freq_grids, tier_band_indices, limit_minutes=None):"
        docstring: "Compute band power for each new minute and upsert into. Returns (n_done, n_skip…"
      - id: main
        excert: "def main():"
      - id: nmZoXZ|LQFRim
        excert: "if __name__ == '__main__':"
    - path: /home/user/xyan/XY.Archiv/hrviewer/rr_quality.py
      nodes:
      - id: fwGBve|36FcS4
        excert: '''#!/usr/bin/env python3'''
      - id: vhJ0rB|sZI2X8
        excert: '"Shared RR-interval quality filtering for the HRV aggregators.\n\nTwo complemen…'
      - id: iwHBq3|n6LkMW
        excert: import math
      - id: IUZR1r|ZY3fiS
        excert: "'# --- Layer 1: point-ectopic correction (local median) ----------------'"
      - id: OTevVA|JoQt1R
        excert: "'# The upper bound is deliberately wide: this sleeper reaches sustained deep'"
      - id: LqtEx3|VnpUJM
        excert: '''# apex; sustained low-HR beats are neither doubled nor isolated.'''
      - id: dwhTLN|WubiGA
        excert: '''# (RMSSD is typically tens of ms; the slip signature jumps ~600–1000 ms).'''
      - id: a0pUbB|YdcoW0
        excert: '''# Hysteresis (all in seconds of wall-clock):'''
      - id: QgOrQx|RJZOFD
        excert: '''# RMSSD/pNN50/SDNN are pathologically sensitive to residual corruption'''
      - id: wgRPfF|C0V4VZ
        excert: "'# corrupt to trust even on its surviving beats, the metrics are NULLed — but'"
      - id: epsdyM|cIYwXX
        excert: '''# A >300 ms jump rule would be too aggressive for the SPECTRAL path (it'''
      - id: correct_artifacts
        excert: "def correct_artifacts(rr):"
        docstring: Layer-1 local-median artifact correction with linear interpolation. Returns a f…
      - id: suspicious_mask
        excert: "def suspicious_mask(ts_ms, rr_ms, gap_threshold_ms=GAP_THRESHOLD_MS):"
        docstring: "Per-beat suspicion flag, shared by the block detector and the time-domain quali…"
      - id: core_corruption_mask
        excert: "def core_corruption_mask(ts_ms, rr_ms, gap_threshold_ms=GAP_THRESHOLD_MS):"
        docstring: Beats whose own value is untrustworthy — for the time-domain GATE only. Core-co…
      - id: nn_time_domain
        excert: "def nn_time_domain(ts_ms, rr_ms, gap_threshold_ms=GAP_THRESHOLD_MS):"
        docstring: "Time-domain HRV metrics on normal-to-normal intervals. Returns ``(rmssd, sdnn, …"
      - id: bool_runs
        excert: "def _bool_runs(mask):"
        docstring: "Return [(start, end_exclusive), ...] for each True run in mask."
      - id: quality_mask
        excert: "def quality_mask(ts_ms, rr_ms, gap_threshold_ms=GAP_THRESHOLD_MS):"
        docstring: "Layer-2 block detector. Returns ``(keep_mask, info)`` where ``keep_mask`` is a …"
      - id: apply_quality_filter
        excert: "def apply_quality_filter(ts_ms, rr_ms, gap_threshold_ms=GAP_THRESHOLD_MS):"
        docstring: "Convenience wrapper: return ``(ts_kept, rr_kept, info)``."
  read:
    results:
    - path: /home/user/xyan/XY.Archiv/hrviewer/run_pipeline.py
      nodes:
      - id: CEmnyK|0MBlLT
        type: imports
        code: |-
          import argparse
          import os
          import subprocess
          import sys
          import time
          from pathlib import Path
          import gdown
          import hive_io as be_io
      - id: vstYZC|RuJf4s
        type: statements
        code: |-
          HERE = Path(__file__).parent
          DB_PATH = Path(os.environ.get('HRV_DB_PATH', str(HERE / 'Gadgetbridge')))
          DB_REMOTE_URL = 'https://drive.google.com/file/d/1yropB-j0couqP8f-XItaAJm3dVsfgc1t/view?usp=sharing'
          DB_TMP_PATH = DB_PATH.with_suffix('.tmp')
          HIVE_PATH = Path(os.environ.get('HIVE_PATH', str(HERE / '.hive')))
          HIVE_SSH_KEY = Path('/home/user/.ssh/hivebee')
          HIVE_SSH_USER = 'hivebee'
          HIVE_SSH_HOST = 'proxy.xyan.icu'
          HIVE_REMOTE_DIR = os.environ.get('HIVE_REMOTE_DIR', '/home/admin/hive')
      - id: run_pipeline_once
        type: FunctionDef
        code: |-
          def run_pipeline_once(db_file: Path, passthrough_args: list[str]) -> None:
              """Import one source DB and run the aggregators over the resulting Hive.

              The concrete source file is passed straight to gadgetbridge_migrate via
              --db (no copy to a constant working path). The aggregators then operate
              on the Hive that this import produced. Every stage shares the same --full
              flag name, so passthrough args (e.g. --full, --limit-minutes) are simply
              forwarded to all stages unchanged.
              """
              run('gadgetbridge_migrate.py', ['--db', str(db_file), *passthrough_args])
              run('fix_heart_rate_xiaomi_activity.py', ['--db', str(db_file), '--apply'])
              be_io.force_flush()
              run('hrv_aggregate.py', passthrough_args)
              run('spectral_bands_aggregate.py', passthrough_args)
      - id: main
        type: FunctionDef
        code: |-
          def main() -> None:
              global DB_PATH, DB_TMP_PATH, HIVE_REMOTE_DIR, HIVE_GIT_REMOTE_URL, HIVE_PATH
              parser = argparse.ArgumentParser(add_help=False)
              parser.add_argument(
                  '--db',
                  nargs='+',
                  type=Path,
                  metavar='DB_FILE',
                  help='Process one or more local Gadgetbridge SQLite files in sequence instead of the default DB (supports shell wildcards, e.g. --db /path/to/*.db). Skips the remote download step.')
              parser.add_argument(
                  '--db-path',
                  type=Path,
                  metavar='PATH',
                  help="Download location for the Gadgetbridge DB (overrides HRV_DB_PATH / the default 'Gadgetbridge' next to this script).")
              parser.add_argument(
                  '--hive-remote-dir',
                  metavar='DIR',
                  help='Hive git repo directory on the server (overrides HIVE_REMOTE_DIR). Used both to build the ssh remote URL and, if it matches the local Hive working dir, to detect server-side operation.')
              parser.add_argument(
                  '--hive-path',
                  type=Path,
                  metavar='PATH',
                  help="Local Hive working directory (overrides HIVE_PATH / the default 'hive' next to this script). Also exported as HIVE_PATH into the environment so every pipeline stage (gadgetbridge_migrate.py, hrv_aggregate.py, spectral_bands_aggregate.py), which import hive_io.py in their own subprocess, read the same Hive.")
              args, passthrough_args = parser.parse_known_args()
              if args.db_path:
                  DB_PATH = args.db_path
                  DB_TMP_PATH = DB_PATH.with_suffix('.tmp')
              if args.hive_remote_dir:
                  HIVE_REMOTE_DIR = args.hive_remote_dir
                  HIVE_GIT_REMOTE_URL = f'{HIVE_SSH_USER}@{HIVE_SSH_HOST}:{HIVE_REMOTE_DIR}'
              if args.hive_path:
                  HIVE_PATH = args.hive_path
                  os.environ['HIVE_PATH'] = str(HIVE_PATH)
              t_total = time.monotonic()
              sync_hive('pull')
              if args.db:
                  db_files = sorted(args.db)
                  print(f'Processing {len(db_files)} local database file(s), download skipped.')
                  for i, db_file in enumerate(db_files, start=1):
                      print(f'\n=== [{i}/{len(db_files)}] {db_file} ===')
                      if not db_file.exists():
                          print(f'ERROR: database file not found: {db_file}')
                          sys.exit(1)
                      run_pipeline_once(db_file, passthrough_args)
              else:
                  t_download = ensure_db()
                  if t_download > 0:
                      print(f'Download time: {t_download:.1f}s')
                  run_pipeline_once(DB_PATH, passthrough_args)
              sync_hive('push')
              print(f'\nTotal time: {time.monotonic() - t_total:.1f}s')
      - id: run
        type: FunctionDef
        code: |-
          def run(script: str, args: list[str]) -> None:
              """Run a Python script as subprocess, print its runtime, abort pipeline on error."""
              t = time.monotonic()
              result = subprocess.run([sys.executable, str(HERE / script), *args])
              elapsed = time.monotonic() - t
              if result.returncode != 0:
                  print(f'ERROR: {script} exited with code {result.returncode}. Aborting pipeline.')
                  sys.exit(result.returncode)
              print(f'Runtime [{script}]: {elapsed:.1f}s')
      - id: ensure_db
        type: FunctionDef
        code: |-
          def ensure_db() -> float:
              """Download DB if remote size differs from local. Returns elapsed time (0.0 if skipped).

              Downloads to a .tmp file so the existing DB is never corrupted on abort.
              The progress callback aborts as soon as bytes_total matches the local file
              size — at most one chunk is written to .tmp before cancellation.
              """
              local_size = DB_PATH.stat().st_size if DB_PATH.exists() else -1
              skip_reason: str | None = None

              def _progress(bytes_so_far: int, bytes_total: int | None) -> None:
                  nonlocal skip_reason
                  if bytes_total is not None and bytes_total == local_size:
                      skip_reason = f'remote size matches local ({local_size:,} bytes)'
                      raise _SameSize
              t = time.monotonic()
              try:
                  gdown.download(DB_REMOTE_URL, str(DB_TMP_PATH), quiet=False, progress=_progress)
                  DB_TMP_PATH.replace(DB_PATH)
                  elapsed = time.monotonic() - t
              except _SameSize:
                  for f in HERE.glob(DB_TMP_PATH.name + '*'):
                      f.unlink(missing_ok=True)
                  elapsed = 0.0
              if skip_reason:
                  print(f'Download skipped: {skip_reason}.')
              if not DB_PATH.exists():
                  print(f'ERROR: database not found: {DB_PATH}')
                  sys.exit(1)
              return elapsed
    - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/upload/B2Client.java
      nodes:
      - id: B2Client.listSizes
        type: MethodDeclaration
        code: |2
            Map<String, Long> listSizes(Set<String> names) throws IOException {
              Map<String, Long> sizes = new HashMap<>();
              String cursor = null;
              do {
                String start = cursor;
                JSONObject page = accountCall(LIST, auth -> {
                  JSONObject body = new JSONObject();
                  body.put("bucketId", auth.bucketId());
                  body.put("maxFileCount", 1000);
                  if (!auth.prefix().isEmpty())
                    body.put("prefix", auth.prefix());
                  if (start != null)
                    body.put("startFileName", start);
                  return apiRequest(auth, LIST).post(RequestBody.create(body.toString(), JSON)).build();
                });
                try {
                  JSONArray files = page.getJSONArray("files");
                  for (int i = 0; i < files.length(); i++) {
                    JSONObject file = files.getJSONObject(i);
                    String name = file.getString("fileName");
                    if (names.contains(name))
                      sizes.put(name, file.getLong("contentLength"));
                  }
                  cursor = page.isNull("nextFileName") ? null : page.getString("nextFileName");
                  if (cursor != null && cursor.equals(start))
                    throw new IOException("B2 file listing did not advance");
                } catch (JSONException e) {
                  throw malformed(LIST);
                }
              } while (cursor != null && sizes.size() < names.size());
              return sizes;
            }
      - id: B2Client.session
        type: MethodDeclaration
        code: |2
            private Session session() throws IOException {
              if (session != null)
                return session;
              JSONObject result = exchange(AUTHORIZE, new Request.Builder().url(AUTHORIZE_URL)
                  .header("Authorization", Credentials.basic(credentials.keyId(), credentials.applicationKey())).build());
              try {
                JSONObject api = result.getJSONObject("apiInfo").getJSONObject("storageApi");
                if (api.isNull("bucketId") || !credentials.bucket().equals(api.optString("bucketName")))
                  throw new ConfigurationFailure("B2 application key must be restricted to the configured bucket");
                String authorizedPrefix = api.isNull("namePrefix") ? "" : api.getString("namePrefix");
                if (prefix != null && !prefix.equals(authorizedPrefix))
                  throw new ConfigurationFailure("B2 application key's name prefix changed during synchronization");
                prefix = authorizedPrefix;
                session = new Session(https(api.getString("apiUrl")), result.getString("authorizationToken"), api.getString("bucketId"), prefix);
                return session;
              } catch (JSONException e) {
                throw malformed(AUTHORIZE);
              }
            }
    - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/upload/HiveUpload.java
      nodes:
      - id: HiveUpload.sync
        type: MethodDeclaration
        code: |2
            static int sync(Path root, B2Client b2, B2Client.Guard guard) throws IOException {
              if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS))
                return 0;
              Map<String, Path> files = new TreeMap<>();
              Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                  guard.check();
                  return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                  guard.check();
                  if (attrs.isRegularFile() && file.getFileName().toString().endsWith(".parquet"))
                    files.put(root.relativize(file).toString(), file);
                  return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException error) throws IOException {
                  if (error instanceof NoSuchFileException)
                    return FileVisitResult.CONTINUE;
                  throw error;
                }
              });
              if (files.isEmpty())
                return 0;
              String prefix = b2.prefix();
              Map<String, Path> objects = new TreeMap<>();
              files.forEach((name, file) -> objects.put(prefix + name, file));
              Map<String, Long> sizes = b2.listSizes(objects.keySet());
              int uploaded = 0;
              for (var entry : objects.entrySet()) {
                guard.check();
                FileChannel snapshot;
                try {
                  snapshot = FileChannel.open(entry.getValue(), StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
                } catch (NoSuchFileException ignored) {
                  continue;
                }
                try (snapshot) {
                  long length = snapshot.size();
                  if (length == sizes.getOrDefault(entry.getKey(), -1L))
                    continue;
                  b2.upload(entry.getKey(), sha1(snapshot, guard), body(snapshot, length, guard));
                  uploaded++;
                }
              }
              return uploaded;
            }
```
Result Stats: id=1348658674, total: 17603, in: 7849, out: 410, read: 9344, total: 0
Tool:
```yaml
id: call_b784e92f4b24428a87f831f1db718e0c
tool: ast_retrieve
arguments:
  read:
  - path: /home/user/xyan/XY.Archiv/hrviewer/hive_io.py
    ids:
    - 4aNP1x|v9pWMz
    - H6bOo0|HqAJrH
    - HiveWriter.merge_partition
    - metric_glob
    - export
    - load_rr_intervals_chunks
  - path: /home/user/xyan/XY.Archiv/hrviewer/gadgetbridge_migrate.py
    ids:
    - vM2cJF|mnDR8t
    - main
    - replicate_rr_mapping
  - path: /home/user/xyan/XY.Archiv/hrviewer/hrv_aggregate.py
    ids:
    - load_rr_data
    - plan_incremental_load
    - main
    - parse_args
  - path: /home/user/xyan/XY.Archiv/hrviewer/spectral_bands_aggregate.py
    ids:
    - load_rr_data
    - main
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrviewer/src/xy/hrv
    - /home/user/xyan/XY.Archiv/hrviewer/tests
    pattern: read_parquet|sleep_timestamp|heart_rate_coospo|rr_interval_ms|unittest
    file_include_mask:
    - '*.py'
    file_exclude_mask:
    - '*.min.*'
    - '*.generated.*'
    dir_exclude_mask:
    - .git
    - __pycache__
    limit: 40
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/upload
    pattern: "api.backblazeb2.com|b2api/v[0-9]"
    file_include_mask:
    - '*.java'
    file_exclude_mask:
    - '*.min.*'
    - '*.generated.*'
    dir_exclude_mask:
    - .git
    - build
  reason: "Die Zielmetriken, das Datei-Merge-Verhalten und die inkrementelle Aggregation prüfen, damit keine Exportzeilen verloren gehen."
```
/call call_b784e92f4b24428a87f831f1db718e0c
ToolResult:
```yaml
id: call_b784e92f4b24428a87f831f1db718e0c
result:
  search:
    results:
    - directory:
      - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/upload
      matches:
      - path: B2Client.java
        matches:
        - private static final String AUTHORIZE_URL = "https://api.backblazeb2.com/b2api/v3/" + AUTHORIZE;
        - private static final String API_PATH = "b2api/v2/";
    errors:
    - directory:
      - /home/user/xyan/XY.Archiv/hrviewer/src/xy/hrv
      - /home/user/xyan/XY.Archiv/hrviewer/tests
      pattern: read_parquet|sleep_timestamp|heart_rate_coospo|rr_interval_ms|unittest
      error: Directory not found or not a directory.
  read:
    results:
    - path: /home/user/xyan/XY.Archiv/hrviewer/hive_io.py
      nodes:
      - id: 4aNP1x|v9pWMz
        type: imports
        code: |-
          import atexit
          import os
          import shutil
          import tempfile
          from pathlib import Path
          import duckdb
      - id: H6bOo0|HqAJrH
        type: statements
        code: |-
          '# --- Configuration ----------------------------------------------------'
          HIVE_PATH = Path(os.environ.get('HIVE_PATH', Path(__file__).parent / '.hive'))
          '# Python-side buffer before staging'
          DEFAULT_BATCH_SAMPLES = 50000
          '# staged rows before an auto-merge'
          _MERGE_THRESHOLD = 1000000
          '# read batch size for RR streaming'
          DEFAULT_CSV_CHUNK_ROWS = 200000
          _RAW_SEGMENT = 'raw'
          _HRV_SEGMENT = 'hrv'
      - id: HiveWriter.merge_partition
        type: FunctionDef
        code: |-
          def _merge_partition(self, segment: str, metric: str, dt: str) -> None:
              pdir = HIVE_PATH / f'segment={segment}' / f'metric={metric}' / f'dt={dt}'
              pdir.mkdir(parents=True, exist_ok=True)
              final = pdir / 'data.parquet'
              tmp = pdir / 'data.parquet.tmp'
              existing = ''
              if final.exists():
                  existing = f"UNION ALL SELECT ts, value, 0 AS prio FROM read_parquet('{final.as_posix()}')"
              self._con.execute(
                  f"\n            COPY (\n              WITH u AS (\n                SELECT ts, value, 1 AS prio FROM {
                      self._stg}\n                  WHERE segment = ? AND metric = ?\n                    AND strftime(to_timestamp(ts // 1000), '%Y-%m-%d') = ?\n                {existing}\n              ),\n              d AS (\n                SELECT ts, value,\n                       row_number() OVER (PARTITION BY ts\n                                          ORDER BY prio DESC) AS rn\n                FROM u\n              )\n              SELECT ts, value FROM d WHERE rn = 1 ORDER BY ts\n            ) TO '{
                          tmp.as_posix()}' (FORMAT PARQUET, PARQUET_VERSION V2, COMPRESSION ZSTD);\n            ", [
                              segment, metric, dt])
              os.replace(tmp, final)
      - id: metric_glob
        type: FunctionDef
        code: |-
          def _metric_glob(metric: str) -> str:
              segment = _segment_for(metric)
              return str(HIVE_PATH / f'segment={segment}' / f'metric={metric}' / 'dt=*' / 'data.parquet')
      - id: export
        type: FunctionDef
        code: |-
          def export(metric: str, start_ms: int | None=None, end_ms: int | None=None):
              """Return (timestamps_ms, values) for a metric, ascending by ts.

              Used for presence metrics (small, and incremental callers pass
              start_ms to bound the scan).
              """
              if not _has_files(metric):
                  return ([], [])
              where, params = ([], [])
              if start_ms is not None:
                  where.append('ts >= ?')
                  params.append(int(start_ms))
              if end_ms is not None:
                  where.append('ts < ?')
                  params.append(int(end_ms))
              where_sql = 'WHERE ' + ' AND '.join(where) if where else ''
              rows = _connect().execute(
                  f"SELECT ts, value FROM read_parquet('{
                      _metric_glob(metric)}') {where_sql} ORDER BY ts",
                  params).fetchall()
              if not rows:
                  return ([], [])
              ts_list, val_list = zip(*rows)
              return ([int(t) for t in ts_list], list(val_list))
      - id: load_rr_intervals_chunks
        type: FunctionDef
        code: |-
          def load_rr_intervals_chunks(min_ts_ms: int | None=None, max_ts_ms: int | None=None, chunk_rows: int=DEFAULT_CSV_CHUNK_ROWS):
              """Stream rr_interval_ms as (ts_ms, rr) numpy chunks, ascending by ts.

              rr_interval_ms carries unique, physically-reconstructed per-beat
              timestamps (gadgetbridge_migrate.py), so ascending ts order already
              reproduces the device order.
              """
              import numpy as np
              if not _has_files('rr_interval_ms'):
                  return
              where, params = ([], [])
              if min_ts_ms is not None:
                  where.append('ts >= ?')
                  params.append(int(min_ts_ms))
              if max_ts_ms is not None:
                  where.append('ts < ?')
                  params.append(int(max_ts_ms))
              where_sql = 'WHERE ' + ' AND '.join(where) if where else ''
              con = _connect()
              con.execute(
                  f"SELECT ts, value FROM read_parquet('{
                      _metric_glob('rr_interval_ms')}') {where_sql} ORDER BY ts",
                  params)
              '# Chunked pandas fetch (no PyArrow dependency for the read path either).'
              '# DuckDB hands out chunks in units of its internal vector size (2048'
              '# rows), so approximate the requested chunk_rows in those units.'
              vectors_per_chunk = max(1, chunk_rows // 2048)
              while True:
                  df = con.fetch_df_chunk(vectors_per_chunk)
                  if df.empty:
                      break
                  ts = df['ts'].to_numpy(dtype=np.int64, copy=False)
                  rr = df['value'].to_numpy(dtype=np.float64, copy=False)
                  yield (ts, rr)
    - path: /home/user/xyan/XY.Archiv/hrviewer/gadgetbridge_migrate.py
      nodes:
      - id: vM2cJF|mnDR8t
        type: statements
        code: |-
          MAPPINGS = [{'table': 'GENERIC_HEART_RATE_SAMPLE',
                       'ts_col': 'TIMESTAMP',
                       'ts_unit': 'ms',
                       'series': [{'metric': 'heart_rate_generic',
                                   'value_col': 'HEART_RATE',
                                   'min_value': HR_MIN_VALID}]},
                      {'table': 'XIAOMI_ACTIVITY_SAMPLE',
                       'ts_col': 'TIMESTAMP',
                       'ts_unit': 's',
                       'series': [{'metric': 'heart_rate_xiaomi_activity',
                                   'value_col': 'HEART_RATE',
                                   'min_value': HR_MIN_VALID}]},
                      {'table': 'HEART_RR_INTERVAL_SAMPLE',
                       'ts_col': 'TIMESTAMP',
                       'ts_unit': 'ms',
                       'series': [{'metric': 'rr_interval_ms',
                                   'value_col': 'RR_MILLIS',
                                   'seq_label': 'SEQ'}]},
                      {'table': 'XIAOMI_SLEEP_STAGE_SAMPLE',
                       'ts_col': 'TIMESTAMP',
                       'ts_unit': 'ms',
                       'series': [{'metric': 'sleep_stage',
                                   'value_col': 'STAGE'}]},
                      {'table': 'XIAOMI_SLEEP_TIME_SAMPLE',
                       'ts_col': 'WAKEUP_TIME',
                       'ts_unit': 'ms',
                       'series': [{'metric': 'sleep_is_awake',
                                   'value_col': 'IS_AWAKE'},
                                  {'metric': 'sleep_total_duration',
                                   'value_col': 'TOTAL_DURATION'},
                                  {'metric': 'sleep_deep_sleep_duration',
                                   'value_col': 'DEEP_SLEEP_DURATION'},
                                  {'metric': 'sleep_light_sleep_duration',
                                   'value_col': 'LIGHT_SLEEP_DURATION'},
                                  {'metric': 'sleep_rem_sleep_duration',
                                   'value_col': 'REM_SLEEP_DURATION'},
                                  {'metric': 'sleep_awake_duration',
                                   'value_col': 'AWAKE_DURATION'},
                                  {'metric': 'sleep_timestamp',
                                   'value_col': 'TIMESTAMP'}]}]
      - id: main
        type: FunctionDef
        code: |-
          def main():
              parser = argparse.ArgumentParser(description='Replicate a Gadgetbridge SQLite subset into the local Hive.')
              parser.add_argument('--db', type=Path, default=DEFAULT_DB_PATH, metavar='DB_FILE',
                                  help='Path to the source Gadgetbridge SQLite database to import (default: %(default)s).')
              parser.add_argument(
                  '--full',
                  dest='force',
                  action='store_true',
                  help='Ignore per-series watermarks and re-import every source row (same flag name as the aggregators, so the pipeline forwards it to every stage).')
              args, _ = parser.parse_known_args()
              db_path = args.db
              if not db_path.exists():
                  raise SystemExit(f'ERROR: source database not found: {db_path}')
              sqlite_conn = sqlite3.connect(str(db_path))
              writer = VMWriter()
              mode_label = 'FORCE full' if args.force else 'incremental'
              print(f'Importing Gadgetbridge subset into the local Hive  [{mode_label}]')
              try:
                  for mapping in MAPPINGS:
                      t_start = time.monotonic()
                      '# RR packets (any series carrying a seq_label) need the'
                      '# timestamp-resolving path; everything else is a plain column map.'
                      if any(('seq_label' in s for s in mapping['series'])):
                          replicate = replicate_rr_mapping
                      else:
                          replicate = replicate_mapping
                      n_read, n_written, mode = replicate(sqlite_conn, writer, mapping, force=args.force)
                      dt = time.monotonic() - t_start
                      print(f'\r  {mapping['table']:30s} rows={n_read:<9,} samples={n_written:<9,} mode={mode} ({dt:.1f}s)')
              finally:
                  sqlite_conn.close()
              flushed = force_flush()
              print(f'Import done. {writer.total:,} samples written to the local Hive.')
      - id: replicate_rr_mapping
        type: FunctionDef
        code: |-
          def replicate_rr_mapping(sqlite_conn, writer: VMWriter, mapping: dict, force: bool):
              """RR-specific replication: resolve each SEQ packet into a single
              rr_interval_ms series with unique per-beat timestamps.

              A 1-packet lookahead supplies each packet's next-neighbor gap; the very
              last packet is held back (next gap unknown) and picked up by the next
              run's overlap re-scan.
              """
              table = mapping['table']
              ts_col = mapping['ts_col']
              ts_unit = mapping['ts_unit']
              series = mapping['series'][0]
              metric = series['metric']
              value_col = series['value_col']
              seq_col = series['seq_label']
              watermark_ms = None
              if not force:
                  watermark_ms = latest_timestamp_ms(metric)
              where = ''
              params: tuple = ()
              if watermark_ms is not None:
                  lo_native = _from_ms_native(watermark_ms - RR_REIMPORT_MARGIN_MS, ts_unit)
                  where = f' WHERE [{ts_col}] >= ?'
                  params = (lo_native,)
              total_rows = sqlite_conn.execute(f'SELECT COUNT(*) FROM [{table}]' + where, params).fetchone()[0]
              select_sql = f'SELECT [{ts_col}], [{seq_col}], [{value_col}] FROM [{table}]' + \
                  where + f' ORDER BY [{ts_col}], [{seq_col}]'
              cur = sqlite_conn.execute(select_sql, params)
              counter = [0]
              packets = _iter_rr_packets(cur, ts_unit, counter)
              n_written = 0
              n_held_back = 0
              t0 = time.monotonic()

              def _emit(ts_ms, rr_list, gap_prev, gap_next):
                  nonlocal n_written
                  beats = _reconstruct_beat_times(ts_ms, rr_list, gap_prev, gap_next)
                  for b, rr in zip(beats, rr_list):
                      writer.add(metric, b, float(rr))
                      n_written += 1
              prev_ts = None
              cur_pk = next(packets, None)
              if cur_pk is not None:
                  for nxt in packets:
                      cur_ts, cur_rr = cur_pk
                      gap_prev = cur_ts - prev_ts if prev_ts is not None else None
                      gap_next = nxt[0] - cur_ts
                      _emit(cur_ts, cur_rr, gap_prev, gap_next)
                      prev_ts = cur_ts
                      cur_pk = nxt
                      if counter[0] % PROGRESS_EVERY == 0:
                          pct = counter[0] / total_rows * 100 if total_rows else 100.0
                          print(
                              f'\r  {
                                  table:30s} {
                                      counter[0]:>9,}/{
                                          total_rows:,                                          } ({
                                              pct:3.0f}%) [{
                                                  time.monotonic() - t0:.0f}s]',
                              end='',
                              flush=True)
                  '# cur_pk is the final packet: its next-neighbor gap is unknown, so'
                  "# hold it back for the next run's overlap re-scan."
                  n_held_back = len(cur_pk[1])
              writer.flush()
              mode = f'incremental (>= ms {watermark_ms - RR_REIMPORT_MARGIN_MS})' if watermark_ms is not None else 'full'
              if n_held_back:
                  mode += f', held back {n_held_back} boundary beat(s)'
              return (counter[0], n_written, mode)
    - path: /home/user/xyan/XY.Archiv/hrviewer/hrv_aggregate.py
      nodes:
      - id: load_rr_data
        type: FunctionDef
        code: |-
          def load_rr_data(min_ts_ms=None):
              """Load RR intervals from Victoria Metrics as (ts_ms, rr) tuples.

              rr_interval_ms is a single series with unique, time-resolved per-beat
              timestamps (gadgetbridge_migrate.py lays each SEQ packet out around its
              device TIMESTAMP), so ascending timestamp order already reproduces the
              original device sequence.
              """
              ts_all, rr_all = be_io.load_rr_intervals(min_ts_ms=min_ts_ms)
              if ts_all.size == 0:
                  return []
              sane_mask = (rr_all >= MIN_RR) & (rr_all <= MAX_RR)
              ts_arr = ts_all[sane_mask].astype(np.int64)
              rr_arr = rr_all[sane_mask].astype(np.int64)
              if ts_arr.size == 0:
                  return []
              '# Layer 2: exclude sustained corruption blocks (strap slip) up front,'
              '# so every downstream window sees only quality-validated beats. Removed'
              '# beats become time gaps, which all metrics tolerate.'
              keep, info = quality_mask(ts_arr, rr_arr)
              if info['n_removed']:
                  pct = info['n_removed'] / info['n_total'] * 100.0
                  print(
                      f'  Quality filter: removed {
                          info['n_removed']:,                                   }/{
                              info['n_total']:,                                                                                            } beats ({
                                  pct:.1f}%) in {
                                      info['n_blocks']} block(s)')
              return list(zip(ts_arr[keep].tolist(), rr_arr[keep].tolist()))
      - id: plan_incremental_load
        type: FunctionDef
        code: |-
          def plan_incremental_load(full):
              """Decide the RR-load cutoff and skip-set for this run.

              Returns (min_ts_ms, existing_minutes), where min_ts_ms is the VM load
              cutoff (None = load everything) and existing_minutes is the set of minute
              starts already stored within the overlap window. Returns None when the
              source RR series holds no minutes newer than what is already stored
              (caller should treat None as "nothing to do").
              """
              t0 = time.monotonic()
              max_stored_ms = get_max_stored_minute()
              min_ts_ms = None
              if full or max_stored_ms is None:
                  existing_minutes = set()
              else:
                  max_source_ms = get_max_source_rr_ts()
                  if max_source_ms is not None and max_source_ms // 60000 * 60000 <= max_stored_ms:
                      print(
                          f'Max stored HRV minute: {
                              datetime.fromtimestamp(
                                  max_stored_ms /
                                  1000.0,
                                  tz=timezone.utc).isoformat()} | source up to date, nothing to do [{
                                      time.monotonic() -
                              t0:.2f}s]')
                      return None
                  min_ts_ms = max_stored_ms - ULF_WINDOW_MS
                  existing_minutes = get_existing_minutes(since_ms=min_ts_ms)
              max_stored_str = datetime.fromtimestamp(max_stored_ms / 1000.0,
                                                      tz=timezone.utc).isoformat() if max_stored_ms is not None else 'none'
              print(
                  f'Max stored HRV minute: {max_stored_str} | overlap window skip-set: {
                      len(existing_minutes)} minutes [{
                          time.monotonic() -
                      t0:.2f}s]')
              return (min_ts_ms, existing_minutes)
      - id: main
        type: FunctionDef
        code: |-
          def main():
              args = parse_args()
              if args.full:
                  print('Full recompute: deleting existing hrv_* output series in the Hive...')
                  delete_output_series()
              plan = plan_incremental_load(args.full)
              if plan is None:
                  return
              min_ts_ms, existing_minutes = plan
              rr_data = load_rr_window(min_ts_ms)
              if not rr_data:
                  return
              bins = build_minute_bins(rr_data, n_existing=len(existing_minutes), limit_minutes=args.limit_minutes)
              writer = be_io.VMWriter()
              stats = process_batches(writer, bins, existing_minutes)
              print_summary(stats)
              be_io.force_flush()
      - id: parse_args
        type: FunctionDef
        code: |-
          def parse_args():
              parser = argparse.ArgumentParser(description='HRV minute aggregation')
              parser.add_argument(
                  '--full',
                  action='store_true',
                  help='Full recompute: load all RR data from SQLite (no incremental cutoff) and overwrite all minutes (no skip).')
              parser.add_argument(
                  '--limit-minutes',
                  type=int,
                  default=None,
                  help='Limit processing to the first N minute bins. Intended for performance and integrity test runs on a small slice of the data; omit for full production runs.')
              return parser.parse_args()
    - path: /home/user/xyan/XY.Archiv/hrviewer/spectral_bands_aggregate.py
      nodes:
      - id: load_rr_data
        type: FunctionDef
        code: |-
          def load_rr_data(min_ts_ms=None):
              """Load RR samples from VM as (ts_ms, rr) numpy arrays, or (None, None).

              rr_interval_ms is a single series with unique, time-resolved per-beat
              timestamps (see gadgetbridge_migrate.py), so ascending timestamp order
              already reproduces the device ordering.
              """
              ts, rr = be_io.load_rr_intervals(min_ts_ms=min_ts_ms)
              if ts.size == 0:
                  return (None, None)
              sane = (rr >= MIN_RR) & (rr <= MAX_RR)
              ts = ts[sane]
              rr = rr[sane]
              if ts.size == 0:
                  return (None, None)
              '# Layer 2: exclude sustained corruption blocks (strap slip) before'
              '# binning; removed beats become gaps, which Lomb-Scargle tolerates.'
              keep, info = quality_mask(ts, rr)
              if info['n_removed']:
                  pct = info['n_removed'] / info['n_total'] * 100.0
                  print(
                      f'Quality filter: removed {
                          info['n_removed']:,                                 }/{
                              info['n_total']:,                                                                                        } beats ({
                                  pct:.1f}%) in {
                                      info['n_blocks']} block(s)')
              return (ts[keep], rr[keep])
      - id: main
        type: FunctionDef
        code: |-
          def main():
              ap = argparse.ArgumentParser(description=__doc__)
              ap.add_argument('--limit-minutes', type=int, default=None, help='Limit processing to N minute bins (test mode)')
              ap.add_argument('--full', action='store_true', help='Recompute all minutes (ignore existing rows)')
              args = ap.parse_args()
              t_total = time.monotonic()
              if args.full:
                  print('Full recompute: deleting existing hrv_band_* output series in the Hive...')
                  delete_output_series()
              min_ts_ms = None
              existing = set()
              if not args.full:
                  '# Cheap watermark first; only fetch the (potentially large) skip-set'
                  '# for the overlap window when something is already stored.'
                  max_stored = be_io.latest_timestamp_ms(PRESENCE_METRIC)
                  if max_stored is not None:
                      min_ts_ms = max_stored - MAX_WINDOW_MS
                      existing = get_existing_minutes(since_ms=min_ts_ms)
                      print(f'Incremental load: timestamp >= ms {min_ts_ms}')
              print(f'Existing minutes in overlap window: {len(existing):,}{(' (ignored, --full)' if args.full else '')}')
              t0 = time.monotonic()
              ts, rr = load_rr_data(min_ts_ms=min_ts_ms)
              if ts is None:
                  print('No RR samples in range — nothing to do.')
                  return
              print(f'Loaded {ts.size:,} RR samples [{time.monotonic() - t0:.1f}s]')
              t_first = datetime.fromtimestamp(int(ts[0]) / 1000.0).strftime('%Y-%m-%d %H:%M:%S')
              t_last = datetime.fromtimestamp(int(ts[-1]) / 1000.0).strftime('%Y-%m-%d %H:%M:%S')
              print(f'Time range: {t_first} – {t_last}')
              tier_freq_grids, tier_band_indices = build_freq_grids()
              minute_of_beat = ts // 60000 * 60000
              sorted_minutes, _, minute_counts = np.unique(minute_of_beat, return_index=True, return_counts=True)
              n_done, n_skipped, n_written = process_minutes(be_io.VMWriter(
              ), ts, rr, existing, sorted_minutes, minute_counts, tier_freq_grids, tier_band_indices, limit_minutes=args.limit_minutes)
              print(f'Wrote {n_written:,} new minute rows  [skipped {n_skipped:,} existing]')
              be_io.force_flush()
```
[xy.ai.req:OpenAI:1748649021]