**Der Xiaomi-Export ist für `run_pipeline.py` noch nicht vollständig.** Puls und Schlafphasen sind vorhanden. Es fehlt die vollständige Schlafzusammenfassung. Die dafür nötigen Werte stehen bereits in den Band-Rohdateien, werden aber nicht exportiert.

Ich habe nur die von der Pipeline verwendeten Felder mit dem Export und den Rohdateien auf dem SMini abgeglichen, nicht den übrigen Inhalt der SQLite-Datenbank.

| Von der Pipeline erwartete Reihe | Auf dem SMini vorhanden |
|---|---|
| `heart_rate_xiaomi_activity` | **Ja**, als `heart_rate/source=xiaomi`: 3.590 Zeilen zu 2.695 eindeutigen Zeitpunkten. Die 885 Schlafpulswerte sind bereits mit gleichem Zeitstempel und Wert im Tagespuls enthalten. Bei zwei Zeitpunkten liegen unterschiedliche Tagespulswerte vor; der Import braucht dafür eine feste Auswahlregel. |
| `sleep_stage` | **Ja**, 36 Schlafphasen-Einträge. |
| `sleep_total_duration` | **Nur näherungsweise abgebildet.** `sleep_duration` enthält drei Werte, berechnet aus Ende minus Beginn und gespeichert zum Schlafbeginn. Die Pipeline erwartet die gemeldete Gesamtdauer **zum Aufwachzeitpunkt**. Bei den drei geprüften Dateien stimmen die Minutenwerte überein, der Zeitanker aber nicht. |
| `sleep_is_awake`, `sleep_timestamp`, `sleep_deep_sleep_duration`, `sleep_light_sleep_duration`, `sleep_rem_sleep_duration`, `sleep_awake_duration` | **Fehlen als Exportreihen.** Die drei Rohdateien enthalten die dafür nötigen Angaben. `sleep_timestamp` ist dabei der Schlafbeginn **als Wert**, gespeichert zum Aufwachzeitpunkt. |

**Für HRV und Spektralanalyse** braucht die Pipeline außerdem `rr_interval_ms`; aus Pulswerten lässt sich diese Reihe nicht ersetzen. Der App-Export enthält RR-Intervalle von **Coospo**, aber keine von **Xiaomi**. In den Xiaomi-Schlafrohdateien sind zwar 79 Intervallpakete vorhanden, die der Konverter überspringt. Der bisherige Pipeline-Import liest diese Band-Pakete aber ebenfalls nicht. Sie fehlen also nicht für die Gleichwertigkeit des bisherigen Xiaomi-Imports, wohl aber für eine **HRV-Auswertung allein mit dem Band**.

**Direkt einlesen kann die Pipeline die App-Dateien noch nicht.** `run_pipeline.py` startet einen SQLite-Import; der Viewer erwartet danach tagespartitioniertes Parquet mit `ts` und `value`. Die App schreibt stundenpartitionierte Dateien mit `ts_ms`, `value`, `input_id` und `seq`. Für einen Ersatz des bisherigen Xiaomi-Imports sind daher zwei Schritte nötig: **die sieben Schlafreihen vollständig exportieren** und **einen Importadapter mit eindeutiger Puls-Deduplizierung ergänzen**.

Es müssen dabei nur solche Daten ergänzt werden die Fehlende Grundlage sind.
Die Xiaomi liefert kein HRV sondern nur Minutenwerte. Alles was GadgetBridge aus den Rohdaten berechnet kann die Pipeline Analog selber berechnen. Fehlende Rohdaten müssen jedoch über die Strecke Rohdaten -> Parquet Hiver Konverter -> Upload, ergänzt werden.