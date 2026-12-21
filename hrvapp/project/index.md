
Projektverzeichnis: `/home/user/xyan/XY.Archiv/hrvapp`
Ein Gadgetbridge Repo liegt in: `/home/user/xyan/XY.Archiv/hrvapp/tools/Gadgetbridge`
Java Quellen: `/home/user/xyan/XY.Archiv/hrvapp/src/main/java`
Parquet Library checkout: `/home/user/xyan/XY.Archiv/hrvapp/tools/molo17-parquetkt`

Regeln:
- Projektsprache ist Englisch.
- Kommentare minimal halten; keine Referenzen auf Planelemente und Plannummern in Kommentaren.
- Kein Git verwenden `ls` oder Markdown Dateien lesen ohne direkte Aufforderung

Vordefinierte Tool Kommandos ("run_command")
- "runTests": Führt einen Testlauf durch.
- "releaseBuild": Erstellt das Release Binary.
- "updateSMini": Aktualisiert die App auf dem SMini

# HRV Collector

HRV Collector is an Android app intended to collect heart rate variability (HRV) and pulse data from wearables and forward them to a service. This initial version shows a status screen only. It does not pair with devices, collect data, or send it, and requests no permissions. Gadgetbridge is not a build or runtime dependency.