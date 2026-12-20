# Raw data, conversion, and Parquet export

The app has two sensor data sources: the Coospo H9Z chest strap and the Xiaomi Smart Band 9. Each has a different local binary format and converter. Both feed a shared hourly Parquet Hive that is uploaded to Backblaze B2. The app does not calculate HRV. The hourly Hive is not the day-partitioned Hive consumed by `run_pipeline.py`.

## Coospo H9Z

### Raw archive (`HRV1`)

[`CoospoRawArchive`](../src/main/java/xy/hrvapp/coospo/CoospoRawArchive.java) writes the live file at `filesDir/coospo/h9z-40647.hrv`, where `filesDir` is Android's app-private files directory. Each frame stores the phone's epoch-millisecond receipt time and the original Bluetooth Heart Rate Measurement (`0x2A37`) notification payload. The receipt time is not a sensor beat timestamp.

The file begins with the four ASCII bytes `HRV1` (`0x48525631`), followed by frames. Multibyte integers in the archive framing are big-endian:

| Offset within frame | Size | Field |
| --- | --- | --- |
| `0` | 4 bytes | Start marker `H9Z1` (`0x48395A31`). |
| `4` | 8 bytes | Signed 64-bit phone receipt timestamp in Unix epoch milliseconds. |
| `12` | 2 bytes | Unsigned payload length `N` (maximum 512 bytes). |
| `14` | `N` bytes | Original BLE notification payload. |
| `14 + N` | 2 bytes | Repeated payload length `N`. |
| `16 + N` | 4 bytes | End marker `H9ZE` (`0x48395A45`). |

The BLE payload itself uses little-endian multibyte fields. The first byte is a flags field. Bit 0 selects 8-bit or 16-bit unsigned pulse, bits 1–2 indicate sensor contact, bit 3 indicates a 16-bit energy-expended field, and bit 4 indicates a sequence of unsigned 16-bit RR intervals in units of `1/1024` second. The archive retains the full payload, including fields not exported to Parquet.

### Conversion and recovery

[`CoospoRawWriter`](../src/main/java/xy/hrvapp/coospo/CoospoRawWriter.java) rotates the live file into `filesDir/coospo/pending-<uuid>.hrv` so collection can continue in a new live file. [`CoospoExport`](../src/main/java/xy/hrvapp/coospo/CoospoExport.java) reads a pending file in batches and stores the batch filename, byte offset, and last RR-bearing packet in `noBackupFilesDir/parquet-state/coospo/progress.properties`.

- `heart_rate/source=coospo` stores pulse in bpm at the phone receipt time. The converter skips invalid measurements, including zero pulse or a supported sensor-contact flag reporting no contact. It does not export the energy-expended field.
- `rr_interval/source=coospo` stores positive RR values converted to integer milliseconds as `raw × 1000 / 1024` using integer division. [`BeatTimes`](../src/main/java/xy/hrvapp/coospo/BeatTimes.java) estimates a timestamp for each interval around the packet receipt time. For multi-interval packets it centers the cumulative interval offsets and can compress them based on the gaps to neighboring RR-bearing packets. The last published packet's timestamps may be revised when the next packet arrives. This changes the estimated timestamps, not the converted interval values. The exported `ts_ms` is not a measured beat time. To recover the receipt time for an exported RR interval, match its `input_id` to the Coospo pulse row.

`input_id` is `<pending-filename>:<frame-byte-offset>`. The pulse row has `seq = 0`; RR rows use the zero-based order of retained intervals within that frame. A pending raw file is deleted after successful conversion and checkpointing, not after B2 upload. Resetting progress cannot recreate deleted frames. Keep a separate raw copy for full replay, or preserve existing Coospo Parquet when resetting Xiaomi only.

## Xiaomi Smart Band 9

### Raw activity archive (`.bin`)

The app retains band activity files at:

```text
noBackupFilesDir/xiaomi-band-9/<device-address-without-colons>/<device-local-date>/<file-id>.bin
```

The filename is the hex encoding of the seven-byte activity file ID: an unsigned little-endian 32-bit Unix timestamp in seconds, a signed UTC offset in 15-minute units, a format version, and a type/flags byte. One byte follows the ID before the payload. The last four bytes hold a little-endian CRC32 of all preceding bytes. The exporter checks both the CRC and that the embedded ID matches the filename.

[`XiaomiSamples`](../src/main/java/xy/hrvapp/xiaomi/XiaomiSamples.java) uses `flags >>> 2` as the subtype:

| Subtype | Supported versions | Decoded data |
| --- | --- | --- |
| `0` — daily | 1–4 | Pulse samples on the file's minute grid. |
| `3` — sleep stages | 2 | Sleep start, wake time, reported durations, and stage changes. No status byte is decoded for this format. |
| `6` — manual | 1–2 | Manually recorded pulse samples. |
| `8` — sleep details | 1–5 | Sleep header, optional pulse samples, and supported sleep packets. |

### Reported sleep summaries and interval packets

A sleep packet starts with bytes `FB FA FC FF`, followed by a one-byte header length, an eight-byte little-endian packet timestamp, one metadata byte, a one-byte type, and a two-byte big-endian size or flags field. The minimum header length is 17 bytes. For the payload-bearing types below, the size is the number of bytes after the header.

- **Sleep stages v2:** The header contains sleep start, wake time, and the reported total, deep, light, REM, and awake durations. Durations are unsigned little-endian 16-bit minutes. The converter does not substitute a value for the absent status byte.
- **Sleep details (`0x10`):** Sleep start, wake time, and the unsigned status byte come from the file header. After a leading byte, the summary packet contains five unsigned big-endian 16-bit minute values: total, awake, light, REM, and deep. The first summary packet uses the header wake time when present. Without a header wake time, or for further `0x10` packets in the file, the converter uses the packet's own seconds timestamp. That fallback is a packet timestamp, not an independently verified wake time.
- **Sleep pulse intervals (`0x01`):** The converter preserves the original 64-bit packet timestamp from the packet header and the full interval payload in its original byte order. Gadgetbridge interprets each byte as an unsigned interval in 10 ms units; for example, `82` represents `820 ms` between detected pulses. The unit is not a sampling cadence or a measurement-window length. The app does not apply Gadgetbridge's clock resynchronization or reconstruct beat timestamps for Xiaomi. These packets are neither minute pulse nor finished HRV, and their suitability for HRV analysis has not been validated.

Reported zero-minute values are retained. The converter does not fill absent durations, sum stages, or calculate `wake time − sleep start`. The legacy `sleep_duration` metric is no longer produced by Xiaomi converter version `3`. Daily, manual, and sleep pulse share `heart_rate/source=xiaomi`; the app does not deduplicate observations across raw inputs.

### Conversion and rebuild

[`XiaomiExport`](../src/main/java/xy/hrvapp/xiaomi/XiaomiExport.java) records each file's input stamp, converter version, and affected partitions under `noBackupFilesDir/parquet-state/xiaomi/<device-address-without-colons>/`. Reprocessing replaces that file's rows without removing rows from other inputs. `input_id` is `<device-uuid>:<file-id>.bin`, and `seq` is the zero-based emission order across metric directories within the decoded file. The UUID is persisted in `device.properties`.

A converter version bump reprocesses earlier versions' indexed files on the next export, provided the raw files still exist. Deleting only Parquet output does not force a same-version rebuild: unchanged files with a valid index still get skipped. To rebuild with the same converter version, clear the matching per-file Xiaomi index entries and preserve `device.properties` to keep the device UUID stable. Keep Coospo Parquet and progress untouched for a Xiaomi-only rebuild.

## Shared Parquet Hive and B2 upload

[`HourlyHive`](../src/main/java/xy/hrvapp/export/HourlyHive.java) writes GZIP-compressed Parquet under Android's `noBackupFilesDir`:

```text
parquet/<metric>/source=<coospo|xiaomi>/date=YYYY-MM-DD/hour=HH/part.parquet
```

The date and hour are UTC and derived from `ts_ms`. The metric and source are encoded in the path, not stored as columns. Columns are required within a row; missing source measurements do not produce synthetic values.

### Scalar schema

| Column | Parquet type | Meaning |
| --- | --- | --- |
| `ts_ms` | `INT64` | Unix epoch milliseconds; the time anchor depends on the metric. |
| `value` | `INT32`, or `INT64` for `sleep_timestamp` | Metric value, as listed below. |
| `input_id` | UTF-8 string | Source-specific frame or file identifier, defined above. |
| `seq` | `INT32` | Source-specific order within that input. Not a timestamp. |

| Source | Metric | `value` | `ts_ms` |
| --- | --- | --- | --- |
| `coospo` | `heart_rate` | Pulse in bpm. | Phone notification receipt time. |
| `coospo` | `rr_interval` | Converted RR interval in integer milliseconds. | Estimated beat time. |
| `xiaomi` | `heart_rate` | Daily, manual, or sleep pulse in bpm. | Sample time. |
| `xiaomi` | `sleep_stage` | Decoded stage code. | Stage transition time. |
| `xiaomi` | `sleep_timestamp` | Sleep start in Unix epoch milliseconds (`INT64`). | Reported wake time. |
| `xiaomi` | `sleep_is_awake` | Unchanged unsigned sleep-detail status byte, not a synthesized Boolean. | Reported wake time. |
| `xiaomi` | `sleep_total_duration` | Reported total sleep minutes. | Sleep summary time anchor. |
| `xiaomi` | `sleep_deep_sleep_duration` | Reported deep sleep minutes. | Sleep summary time anchor. |
| `xiaomi` | `sleep_light_sleep_duration` | Reported light sleep minutes. | Sleep summary time anchor. |
| `xiaomi` | `sleep_rem_sleep_duration` | Reported REM sleep minutes. | Sleep summary time anchor. |
| `xiaomi` | `sleep_awake_duration` | Reported awake minutes. | Sleep summary time anchor. |

### Xiaomi packet schema (`sleep_pulse_interval_packet`)

One row represents one `0x01` packet. This metric has no `value` column and is separate from Coospo's `rr_interval`.

| Column | Parquet type | Meaning |
| --- | --- | --- |
| `ts_ms` | `INT64` | Parent activity file ID timestamp in Unix epoch milliseconds, used for partitioning only. Not a beat or packet timestamp. |
| `packet_ts` | `INT64` | Original 64-bit packet header timestamp, without unit conversion. |
| `input_id` | UTF-8 string | Parent raw file identifier. |
| `seq` | `INT32` | File-relative emission order. Together with `input_id`, it distinguishes packets even when `packet_ts` repeats. |
| `intervals_10ms` | `BYTE_ARRAY` | Unchanged payload bytes in their original order; interpret each byte as unsigned in 10 ms units. |

### Bucket layout and limitations

The [B2 uploader](../src/main/java/xy/hrvapp/upload/HiveUpload.java) places `.parquet` files under the configured bucket prefix, using each file's path relative to `parquet/`. It does not upload the `.hrv` or `.bin` archives or the export indexes. It skips existing objects of the same size and does not propagate local deletions. When rebuilding a test bucket, account for retired keys and same-size objects for the source being rebuilt rather than clearing the other source's objects.
