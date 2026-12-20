Die Backblaze credentials stehen in der .env des projektes
Der B2 Upload sollte unabhängig vom Konverter sein insofern das der Kovnerte keine Internetverbindung abhängigkeit hat der Uploader schon

**Anforderungen**

* Upload aus einer Android-App nach Backblaze B2 (Paid Account), Dateien nur wenige MB (Parquet, Hive-Layout)
* Kein eigener Server und kein SDK
* Zugang soll 1 Jahr ohne Token-Erneuerung funktionieren
* Der Key liegt in der App-Konfiguration, nicht im APK

**Umsetzung**

1. **Key erstellen:**

   

   ```
   b2 key create --bucket MEIN_BUCKET --name-prefix dataset/ --duration 31536000 app-upload writeFiles
   ```

   Der Key ist auf Bucket und Präfix beschränkt, darf nur schreiben und ist 365 Tage gültig (B2 erlaubt bis zu 1000 Tage). Presigned URLs gehen höchstens 7 Tage und kommen deshalb nicht in Frage.

2. **Key in der App:** Er liegt in der App-Konfiguration (z. B. DataStore) und wird nicht ins APK einkompiliert.
3. **Upload per reinem HTTP (OkHttp):**

   * `b2_authorize_account` mit Basic Auth liefert `apiUrl`, Token, `bucketId` und `namePrefix`.
   * `b2_get_upload_url?bucketId=…` liefert `uploadUrl` und ein Upload-Token.
   * `POST` an `uploadUrl` mit den Headern `Authorization`, `X-Bz-File-Name` (URL-kodiert), `X-Bz-Content-Sha1` und `Content-Type`.

4. **Hive-Layout:** Die Partitionen stehen im Dateinamen, z. B. `dataset/year=2026/month=12/day=20/part-<UUID>.parquet`.
5. **Zuverlässigkeit:** Der Upload läuft in einem WorkManager-Worker mit `NetworkType.CONNECTED` und Backoff-Retry. Bei 401- oder 5xx-Fehlern holst du Token oder Upload-URL neu. Optional cachest du Token und Upload-URL (24 h gültig).
6. **Effizienz:** Basic Auth wird nur beim Authorize-Call genutzt und ist ausreichend schnell. Sammle Daten auf dem Gerät und lade gebündelt hoch, weil viele winzige Parquet-Dateien Abfragen verlangsamen.

**Risiken und Gegenmaßnahmen**

* Der Key ist aus dem Gerät extrahierbar. Er kann aber nur in `dataset/` schreiben, nicht lesen, listen oder löschen.
* Begrenze das mit Caps und Alerts in Backblaze (Speicher und Transaktionen), einem privaten Bucket mit Versioning, Lifecycle-Regeln und UUID-Dateinamen.
* Plane eine Key-Rotation ein (App-Update oder Remote Config). Bei Missbrauch löschst du den Key und erstellst einen neuen.
* Zum Lesen (DuckDB, Spark oder Trino über den S3-Endpunkt) verwendest du einen separaten Lese-Key.
