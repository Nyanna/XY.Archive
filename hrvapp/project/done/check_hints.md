Prüfe foglende Hinweise gegen die aktuelle Implementierung.
Ob sie zutreffen, eingehalten würden oder ob der Code verbessert werden kann oder muss.
Gemeint ist sowohl der Background Xiaomi sync als auch das Vordergrund HRV Tracking.

1. **Foreground Service** (kein normaler Background Service): Seit Android 8+ werden Hintergrunddienste gekillt. Du brauchst einen Foreground Service mit dauerhafter Notification.

   * Manifest: `android:foregroundServiceType="connectedDevice"` (Android 14+ Pflicht) plus Permission `FOREGROUND_SERVICE_CONNECTED_DEVICE`
   * Start mit `startForegroundService()` und innerhalb von 5 s `startForeground()`

2. **Permissions**

   * Android 12+: `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` (Runtime)
   * Android ≤11: `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION`
   * Android 13+: `POST_NOTIFICATIONS`
   * Der Foreground Service darf auf Android 14+ nur gestartet werden, wenn die BT-Permissions bereits erteilt sind.

3. **Verbindungsstrategie**

   * Einmal scannen, Gerät per MAC speichern, danach `device.connectGatt(context, autoConnect = true, callback, TRANSPORT_LE)`. Mit `autoConnect=true` verbindet Android bei Reichweite automatisch neu, stromsparend.
   * Notifications/Indications per `setCharacteristicNotification` + Descriptor (CCCD) schreiben, nicht pollen.
   * GATT-Operationen strikt seriell ausführen (Queue), sonst gehen Aufrufe verloren.
   * Bei `onConnectionStateChange` mit Disconnect: `gatt.close()` und neu verbinden, ggf. mit Backoff.

4. **Alternative für Scan-Fälle:** `CompanionDeviceManager` mit `startObservingDevicePresence()` (Android 12+/13+). Das System weckt deine App, wenn das Gerät in Reichweite kommt. Sehr akku- und killschonend.
5. **Überleben im Hintergrund**

   * Akku-Optimierung ausnehmen: `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (Play-Store-Richtlinien beachten) bzw. den Nutzer dorthin leiten.
   * Hersteller-Eigenheiten (Xiaomi, Huawei, Samsung, OnePlus) killen Services aggressiv: Autostart/„Nicht optimieren“ erklären (siehe dontkillmyapp.com).
   * `START_STICKY` zurückgeben und Zustand persistieren, um nach Kill oder Reboot (`BOOT_COMPLETED`-Receiver) wieder aufzunehmen. Beachte: Ab Android 14/15 gibt es Einschränkungen für Foreground-Service-Starts aus BOOT\_COMPLETED (u. a. `connectedDevice` ist dort eingeschränkt).
   * Optional `PARTIAL_WAKELOCK` nur wenn nötig. Bei Notifications reicht meist das BLE-Callback-Wecken.

6. **Daten**

   * Sofort in Room/SQLite oder Datei schreiben, nicht im RAM halten.
   * Bei hoher Datenmenge puffern und batchen.
   * Optional `WorkManager` für periodischen Upload/Sync, nicht für die Verbindung selbst.

7. **Stromsparen**

   * Kein Dauer-Scan (bei Bedarf `SCAN_MODE_LOW_POWER` mit ScanFilter, idealerweise PendingIntent-Scan).
   * Größere MTU nur bei Bedarf, Connection Interval auf Peripherieseite moderat halten.

   
**1. Stündlicher Job, der kurz läuft (Verbindung aufbauen, Daten holen, beenden)**\
Kein Problem, wenn du es richtig machst:

* `WorkManager` (PeriodicWorkRequest) ist dafür gedacht. Minimum-Intervall 15 min, 1 h ist völlig okay.
* Ausführungszeit ist nicht exakt (Doze, Batching), Abweichungen von einigen Minuten bis deutlich mehr sind normal.
* Ein Worker darf nur ca. 10 min laufen. BLE-Connect, Auslesen, Disconnect muss da reinpassen.
* Aus dem Worker heraus einen Foreground Service zu starten ist ab Android 12 stark eingeschränkt (Background-Start-Verbot). Nutze stattdessen `setForegroundAsync()` im `CoroutineWorker`/Worker (Typ `connectedDevice`), und auch das nur mit Ausnahmen.
* BLE-Geräte müssen in Reichweite sein und beim Scan/Connect schnell antworten, sonst läuft der Worker in den Timeout.

**2. Stündlich per `AlarmManager`**

* `setExactAndAllowWhileIdle` braucht ab Android 12+ `SCHEDULE_EXACT_ALARM` (ab 14 standardmäßig verweigert, Play-Policy-Hürde). Für stündliche Daten meist unnötig, WorkManager reicht.

**3. Ein klassischer Background Service, der stündlich “aufwacht”**\
Ja, problematisch. Ein normaler Service wird im Hintergrund nach kurzer Zeit gestoppt, und Timer (`Handler`, `Timer`) laufen in Doze nicht zuverlässig.

**Wichtig für 24h-Überwachung:**

* Wenn du lückenlose Daten brauchst (z. B. Sensor streamt kontinuierlich), ist stündliches Verbinden ungeeignet. Dann Foreground Service mit dauerhafter Verbindung.
* Wenn das Gerät selbst puffert (Logger mit Speicher), ist stündliches Auslesen ideal und sehr akkuschonend.

[include](/home/user/xyan/XY.Archiv/hrvapp/project/index.md)
SystemInit:  id=dab1a35f-597c-44cf-a928-05ab34e0c4d5, cwd=/home/user/xyan/XY.Archiv, model=claude-sonnet-5-5
Text:
 Ich beginne mit der Struktur der Java-Quellen und des Manifests.
ReasoningToken: 14
Control Request:
```yaml
id: b81e-1-0
tool: ast_retrieve
arguments:
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp
    pattern: foregroundServiceType|extends Service|CoroutineWorker|extends Worker|connectGatt|CompanionDeviceManager|AlarmManager|WorkManager|START_STICKY|BOOT_COMPLETED|setForeground|startForeground
    dir_exclude_mask:
    - tools
    - build
    - .gradle
    - .git
    file_include_mask:
    - '*.java'
    - '*.kt'
    - '*.xml'
    - '*.gradle'
    - '*.kts'
    limit: 50
  reason: Java-Quellen und Manifest des Projekts finden
```
/answer b81e-1-0 allow
Control Request:
```yaml
id: b81e-2-1
result:
  structuredContent:
    search:
      results:
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp
        matches:
        - path: src/main/AndroidManifest.xml
          matches:
          - <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
          - <action android:name="android.intent.action.BOOT_COMPLETED" />
          - android:foregroundServiceType="connectedDevice|location" />
        - path: src/main/java/xy/hrvapp/CollectionBootReceiver.java
          matches:
          - "if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {"
          - "HourlyCollection.schedule(context, Intent.ACTION_BOOT_COMPLETED.equals(action));"
        - path: src/main/java/xy/hrvapp/coospo/CoospoCollectorService.java
          matches:
          - "public final class CoospoCollectorService extends Service {"
          - "context.startForegroundService(new Intent(context, CoospoCollectorService.class).setAction(action));"
          - return START_STICKY;
          - "startForeground(NOTIFICATION_ID, notification, type);"
          - "startForeground(NOTIFICATION_ID, notification);"
        - path: src/main/java/xy/hrvapp/coospo/CoospoH9zConnector.java
          matches:
          - "gatt = device.connectGatt(context, false, this, BluetoothDevice.TRANSPORT_LE);"
```
/answer b81e-2-1 allow
Control Request:
```yaml
id: b81e-3-0
tool: ast_retrieve
arguments:
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp/src/main
    pattern: .
    file_include_mask:
    - '*.java'
    - AndroidManifest.xml
    intent: survey
    limit: 1
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp/src/main/java
    pattern: ^(public |final |abstract )*(class|interface|enum)
    file_include_mask:
    - '*.java'
    limit: 50
  reason: Struktur der Quellen verstehen
```
/answer b81e-3-0 allow
Control Request:
```yaml
id: b81e-4-3
result:
  structuredContent:
    search:
      results:
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp/src/main
        matches:
        - path: AndroidManifest.xml
          notice: 44 additional matches hidden
          matches:
          - <?xml version="1.0" encoding="utf-8"?>
        warnings:
        - "Limit of 1 matches reached (total 2568); narrow pattern, directory or the file/dir masks, or raise limit (max 50)."
        - 21 files are hidden.
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp/src/main/java
        matches:
        - path: xy/hrvapp/BackgroundChecks.java
          matches:
          - "final class BackgroundChecks {"
        - path: xy/hrvapp/CollectionBootReceiver.java
          matches:
          - "public final class CollectionBootReceiver extends BroadcastReceiver {"
        - path: xy/hrvapp/CollectionWork.java
          matches:
          - "final class CollectionWork {"
        - path: xy/hrvapp/HourlyCollection.java
          matches:
          - "final class HourlyCollection {"
        - path: xy/hrvapp/HourlyCollectionService.java
          matches:
          - "public final class HourlyCollectionService extends JobService {"
        - path: xy/hrvapp/MainActivity.java
          matches:
          - "public final class MainActivity extends Activity {"
        - path: xy/hrvapp/coospo/CoospoCollectorService.java
          matches:
          - "public final class CoospoCollectorService extends Service {"
        - path: xy/hrvapp/coospo/CoospoH9zConnector.java
          matches:
          - "public final class CoospoH9zConnector {"
        - path: xy/hrvapp/coospo/CoospoRawArchive.java
          matches:
          - "final class CoospoRawArchive implements Closeable {"
        - path: xy/hrvapp/coospo/CoospoRawWriter.java
          matches:
          - "final class CoospoRawWriter {"
        - path: xy/hrvapp/xiaomi/ActivityArchive.java
          matches:
          - "final class ActivityArchive {"
        - path: xy/hrvapp/xiaomi/ActivityFile.java
          matches:
          - "final class ActivityFile {"
        - path: xy/hrvapp/xiaomi/SppV2.java
          matches:
          - "final class SppV2 implements AutoCloseable {"
        - path: xy/hrvapp/xiaomi/XiaomiActivitySession.java
          matches:
          - "final class XiaomiActivitySession implements ActivityArchive.Source, AutoCloseable {"
        - path: xy/hrvapp/xiaomi/XiaomiBand9Config.java
          matches:
          - "final class XiaomiBand9Config implements AutoCloseable {"
        - path: xy/hrvapp/xiaomi/XiaomiBand9Connector.java
          matches:
          - "public final class XiaomiBand9Connector {"
        - path: xy/hrvapp/xiaomi/XiaomiDiagnosticLog.java
          matches:
          - "final class XiaomiDiagnosticLog {"
        - path: xy/hrvapp/xiaomi/XiaomiFetchException.java
          matches:
          - "public final class XiaomiFetchException extends IOException {"
        - path: xy/hrvapp/xiaomi/XiaomiMessages.java
          matches:
          - "final class XiaomiMessages {"
        - path: xy/hrvapp/xiaomi/XiaomiSessionCrypto.java
          matches:
          - "final class XiaomiSessionCrypto implements AutoCloseable {"
```
/answer b81e-4-3 allow
Control Request:
```yaml
id: b81e-5-0
tool: ast_retrieve
arguments:
  outline:
  - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/HourlyCollection.java
  - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/HourlyCollectionService.java
  - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/CollectionWork.java
  - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/BackgroundChecks.java
  - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/CollectionBootReceiver.java
  - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/MainActivity.java
  - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/coospo/CoospoCollectorService.java
  - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/coospo/CoospoH9zConnector.java
  - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/xiaomi/XiaomiBand9Connector.java
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp/src/main
    pattern: <
    file_include_mask:
    - AndroidManifest.xml
    limit: 50
  reason: Manifest und Kernklassen lesen
```
/answer b81e-5-0 allow
Control Request:
```yaml
id: b81e-6-5
result:
  structuredContent:
    search:
      results:
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp/src/main
        matches:
        - path: AndroidManifest.xml
          matches:
          - <?xml version="1.0" encoding="utf-8"?>
          - <manifest xmlns:android="http://schemas.android.com/apk/res/android"
          - <uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />
          - <uses-permission android:name="android.permission.BLUETOOTH_ADMIN" android:maxSdkVersion="30" />
          - <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" android:maxSdkVersion="30" />
          - <uses-permission android:name="android.permission.BLUETOOTH_SCAN" android:usesPermissionFlags="neverForLocation" tools:targetApi="s" />
          - <uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
          - <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
          - <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
          - <uses-permission android:name="android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" />
          - <uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />
          - <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
          - <application
          - <activity
          - <intent-filter>
          - <action android:name="android.intent.action.MAIN" />
          - <category android:name="android.intent.category.LAUNCHER" />
          - </intent-filter>
          - </activity>
          - <receiver android:name=".CollectionBootReceiver" android:exported="false">
          - <action android:name="android.intent.action.BOOT_COMPLETED" />
          - <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
          - </receiver>
          - <service
          - </application>
          - </manifest>
    outline:
      results:
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/HourlyCollection.java
        nodes:
        - id: EBV0au|3Rgy6d
          excert: import android.app.job.JobInfo;
        - id: HourlyCollection
          excert: "final class HourlyCollection {"
          children:
          - id: HourlyCollection.RuhZuT|7yPpd3
            excert: private static final int PERIODIC_JOB = 1;
          - id: HourlyCollection.HourlyCollection
            excert: private HourlyCollection()
          - id: HourlyCollection.preferences
            excert: static SharedPreferences preferences(Context context)
          - id: HourlyCollection.enabled
            excert: static boolean enabled(Context context)
          - id: HourlyCollection.setEnabled
            excert: "static void setEnabled(Context context, boolean enabled)"
          - id: HourlyCollection.isScheduled
            excert: static boolean isScheduled(Context context)
          - id: HourlyCollection.schedule
            excert: "static void schedule(Context context, boolean afterBoot)"
          - id: HourlyCollection.recordStart
            excert: static void recordStart(Context context)
          - id: HourlyCollection.recordResult
            excert: "static void recordResult(Context context, String result)"
          - id: HourlyCollection.snapshot
            excert: static Snapshot snapshot(Context context)
          - id: HourlyCollection.enqueue
            excert: "private static boolean enqueue(JobScheduler scheduler, JobInfo job)"
          - id: HourlyCollection.Snapshot
            excert: "record Snapshot(long scheduledSince, long started, long finished, String result…"
            children:
            - id: HourlyCollection.Snapshot.awaitingResult
              excert: boolean awaitingResult()
            - id: HourlyCollection.Snapshot.delayed
              excert: boolean delayed(long now)
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/HourlyCollectionService.java
        nodes:
        - id: EBV0au|ny5JbI
          excert: import android.app.job.JobParameters;
        - id: HourlyCollectionService
          excert: "public final class HourlyCollectionService extends JobService {"
          children:
          - id: HourlyCollectionService.BirMwP|zQDDz6
            excert: private final Handler main = new Handler(Looper.getMainLooper());
          - id: HourlyCollectionService.onStartJob
            excert: public boolean onStartJob(JobParameters params)
          - id: HourlyCollectionService.onStopJob
            excert: public boolean onStopJob(JobParameters params)
          - id: HourlyCollectionService.onDestroy
            excert: public void onDestroy()
          - id: HourlyCollectionService.finish
            excert: "private void finish(Run run, String result)"
          - id: HourlyCollectionService.cancelActive
            excert: private void cancelActive(int message)
          - id: HourlyCollectionService.stopMessage
            excert: private static int stopMessage(JobParameters params)
          - id: HourlyCollectionService.Run
            excert: "private static final class Run {"
            children:
            - id: HourlyCollectionService.Run.jlLc2F|8SR1WZ
              excert: final JobParameters params;
            - id: HourlyCollectionService.Run.Run
              excert: Run(JobParameters params)
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/CollectionWork.java
        nodes:
        - id: daPIDp|f8cKCS
          excert: import android.content.Context;
        - id: CollectionWork
          excert: "final class CollectionWork {"
          children:
          - id: CollectionWork.rIQyEP|oJLrlY
            excert: static final CollectionWork SHARED = new CollectionWork();
          - id: CollectionWork.startManual
            excert: Attempt startManual(Supplier<String> transfer)
          - id: CollectionWork.startScheduled
            excert: Attempt startScheduled(Supplier<String> transfer)
          - id: CollectionWork.start
            excert: "private synchronized Attempt start(Supplier<String> transfer, boolean joinRunni…"
          - id: CollectionWork.Attempt
            excert: "record Attempt(CompletableFuture<String> result, Thread owner) {"
          - id: CollectionWork.fetch
            excert: "static String fetch(Context context, XiaomiBand9Connector connector, Cancellati…"
          - id: CollectionWork.logFailure
            excert: "private static void logFailure(Throwable failure, CancellationSignal signal)"
          - id: CollectionWork.failureMessage
            excert: "private static String failureMessage(Context context, XiaomiFetchException fail…"
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/BackgroundChecks.java
        nodes:
        - id: 4hvHhF|7ZYrsw
          excert: import android.Manifest;
        - id: BackgroundChecks
          excert: "final class BackgroundChecks {"
          children:
          - id: BackgroundChecks.BackgroundChecks
            excert: private BackgroundChecks()
          - id: BackgroundChecks.hasBluetoothPermission
            excert: static boolean hasBluetoothPermission(Context context)
          - id: BackgroundChecks.warnings
            excert: static List<String> warnings(Context context)
          - id: BackgroundChecks.bluetoothEnabled
            excert: private static boolean bluetoothEnabled(Context context)
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/CollectionBootReceiver.java
        nodes:
        - id: uRO3yf|vRjrWt
          excert: import android.content.BroadcastReceiver;
        - id: CollectionBootReceiver
          excert: "public final class CollectionBootReceiver extends BroadcastReceiver {"
          children:
          - id: CollectionBootReceiver.onReceive
            excert: "public void onReceive(Context context, Intent intent)"
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/MainActivity.java
        nodes:
        - id: oDAqNt|tZWV4S
          excert: import android.Manifest;
        - id: xS0e4T|Lknw92
          excert: import xy.hrvapp.coospo.CoospoCollectorService;
        - id: MainActivity
          excert: "public final class MainActivity extends Activity {"
          children:
          - id: MainActivity.rn8c10|Ip0JNX
            excert: private static final int PICK_CONFIG = 1;
          - id: MainActivity.opOHJI|FzCO07
            excert: private final CoospoCollectorService.Observer coospoObserver = new CoospoCollec…
          - id: MainActivity.onCreate
            excert: protected void onCreate(Bundle savedInstanceState)
          - id: MainActivity.onStart
            excert: protected void onStart()
          - id: MainActivity.onResume
            excert: protected void onResume()
          - id: MainActivity.onPause
            excert: protected void onPause()
          - id: MainActivity.onStop
            excert: protected void onStop()
          - id: MainActivity.onWindowFocusChanged
            excert: public void onWindowFocusChanged(boolean hasFocus)
          - id: MainActivity.onRetainNonConfigurationInstance
            excert: public Object onRetainNonConfigurationInstance()
          - id: MainActivity.onDestroy
            excert: protected void onDestroy()
          - id: MainActivity.onActivityResult
            excert: "protected void onActivityResult(int requestCode, int resultCode, Intent data)"
          - id: MainActivity.onRequestPermissionsResult
            excert: "public void onRequestPermissionsResult(int requestCode, String[] permissions, i…"
          - id: MainActivity.refresh
            excert: private void refresh()
          - id: MainActivity.refreshHourly
            excert: private void refreshHourly()
          - id: MainActivity.toggleCoospo
            excert: private void toggleCoospo()
          - id: MainActivity.startCoospo
            excert: private void startCoospo()
          - id: MainActivity.showCoospoState
            excert: "private void showCoospoState(boolean running, int message, boolean retrying)"
          - id: MainActivity.showCoospoMeasurement
            excert: private void showCoospoMeasurement(HeartRateMeasurement sample)
          - id: MainActivity.connect
            excert: private void connect()
          - id: MainActivity.requestBluetoothPermission
            excert: private void requestBluetoothPermission(int requestCode)
          - id: MainActivity.openAppSettings
            excert: private void openAppSettings()
          - id: MainActivity.Connection
            excert: "private static final class Connection {"
            children:
            - id: MainActivity.Connection.dWTMhQ|wl7Lhy
              excert: private final Context app;
            - id: MainActivity.Connection.Connection
              excert: Connection(Context app)
            - id: MainActivity.Connection.importConfiguration
              excert: void importConfiguration(Uri uri)
            - id: MainActivity.Connection.fetch
              excert: void fetch()
            - id: MainActivity.Connection.start
              excert: private void start(int status)
            - id: MainActivity.Connection.complete
              excert: private void complete(String status)
            - id: MainActivity.Connection.notifyActivity
              excert: private void notifyActivity()
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/coospo/CoospoCollectorService.java
        nodes:
        - id: BfqDU9|UkSL30
          excert: import android.app.Notification;
        - id: CoospoCollectorService
          excert: "public final class CoospoCollectorService extends Service {"
          children:
          - id: CoospoCollectorService.wssl5M|IL2fAP
            excert: private static final String CHANNEL = "coospo_collection";
          - id: CoospoCollectorService.Observer
            excert: "public interface Observer {"
            children:
            - id: CoospoCollectorService.Observer.onState
              excert: "abstract void onState(boolean running, int status, boolean retrying)"
            - id: CoospoCollectorService.Observer.onMeasurement
              excert: abstract void onMeasurement(HeartRateMeasurement measurement)
          - id: CoospoCollectorService.LocalBinder
            excert: "public final class LocalBinder extends Binder {"
            children:
            - id: CoospoCollectorService.LocalBinder.observe
              excert: public void observe(Observer observer)
            - id: CoospoCollectorService.LocalBinder.clearObserver
              excert: public void clearObserver(Observer observer)
            - id: CoospoCollectorService.LocalBinder.stopCollection
              excert: public void stopCollection()
          - id: CoospoCollectorService.Kr96ba|whxlgL
            excert: private final Handler main = new Handler(Looper.getMainLooper());
          - id: CoospoCollectorService.start
            excert: public static boolean start(Context context)
          - id: CoospoCollectorService.resumeAfterBoot
            excert: public static void resumeAfterBoot(Context context)
          - id: CoospoCollectorService.requestStart
            excert: "private static boolean requestStart(Context context, String action)"
          - id: CoospoCollectorService.preferences
            excert: private static SharedPreferences preferences(Context context)
          - id: CoospoCollectorService.onCreate
            excert: public void onCreate()
          - id: CoospoCollectorService.onBind
            excert: public IBinder onBind(Intent intent)
          - id: CoospoCollectorService.onStartCommand
            excert: "public int onStartCommand(Intent intent, int flags, int startId)"
          - id: CoospoCollectorService.onDestroy
            excert: public void onDestroy()
          - id: CoospoCollectorService.endCollection
            excert: private void endCollection(int message)
          - id: CoospoCollectorService.closeCollection
            excert: private void closeCollection(Consumer<Boolean> onClosed)
          - id: CoospoCollectorService.onArchiveError
            excert: private void onArchiveError(CoospoRawWriter failed)
          - id: CoospoCollectorService.onRawMeasurement
            excert: "private void onRawMeasurement(long timestampMillis, byte[] payload)"
          - id: CoospoCollectorService.onConnectionState
            excert: private void onConnectionState(CoospoH9zConnector.State state)
          - id: CoospoCollectorService.permissionMessage
            excert: private int permissionMessage()
          - id: CoospoCollectorService.reconnect
            excert: private void reconnect()
          - id: CoospoCollectorService.retryAfter
            excert: private void retryAfter(int message)
          - id: CoospoCollectorService.publish
            excert: "private void publish(int status, boolean retrying)"
          - id: CoospoCollectorService.notification
            excert: private Notification notification(int status)
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/coospo/CoospoH9zConnector.java
        nodes:
        - id: IB7TJm|SwXwI5
          excert: import android.Manifest;
        - id: BBEc5S|N7wZu0
          excert: import java.util.UUID;
        - id: CoospoH9zConnector
          excert: /**  * Start and stop on the main thread; listeners are called on that thread. …
          docstring: Start and stop on the main thread; listeners are called on that thread.
          children:
          - id: CoospoH9zConnector.8WZmNJ|Tb1LRF
            excert: public static final String DEVICE_NAME = "H9Z 40647";
          - id: CoospoH9zConnector.State
            excert: "public enum State {"
          - id: CoospoH9zConnector.Stage
            excert: "private enum Stage {"
          - id: CoospoH9zConnector.RawListener
            excert: "interface RawListener {"
            children:
            - id: CoospoH9zConnector.RawListener.accept
              excert: "abstract void accept(long timestampMillis, byte[] value)"
          - id: CoospoH9zConnector.teYJaH|p7Wwc1
            excert: private final Context context;
          - id: CoospoH9zConnector.CoospoH9zConnector
            excert: "public CoospoH9zConnector(Context context, Consumer<State> onState, RawListener…"
          - id: CoospoH9zConnector.requiredPermissions
            excert: "public static String[] requiredPermissions()"
          - id: CoospoH9zConnector.hasPermissions
            excert: public static boolean hasPermissions(Context context)
          - id: CoospoH9zConnector.isActive
            excert: public boolean isActive()
          - id: CoospoH9zConnector.start
            excert: public void start()
          - id: CoospoH9zConnector.stop
            excert: public void stop()
          - id: CoospoH9zConnector.finish
            excert: private void finish(State state)
          - id: CoospoH9zConnector.Session
            excert: "private final class Session extends BluetoothGattCallback {"
            children:
            - id: CoospoH9zConnector.Session.2JjiXS|uV2GHJ
              excert: private BluetoothLeScanner scanner;
            - id: CoospoH9zConnector.Session.Session
              excert: Session(BluetoothLeScanner scanner)
            - id: CoospoH9zConnector.Session.checkTimeout
              excert: private void checkTimeout()
            - id: CoospoH9zConnector.Session.stopScan
              excert: private void stopScan()
            - id: CoospoH9zConnector.Session.connect
              excert: private void connect(BluetoothDevice device)
            - id: CoospoH9zConnector.Session.onConnectionStateChange
              excert: "public void onConnectionStateChange(BluetoothGatt source, int status, int newSt…"
            - id: CoospoH9zConnector.Session.onServicesDiscovered
              excert: "public void onServicesDiscovered(BluetoothGatt source, int status)"
            - id: CoospoH9zConnector.Session.enableNotifications
              excert: private boolean enableNotifications(BluetoothGattDescriptor configuration)
            - id: CoospoH9zConnector.Session.onDescriptorWrite
              excert: "public void onDescriptorWrite(BluetoothGatt source, BluetoothGattDescriptor des…"
            - id: CoospoH9zConnector.Session.onCharacteristicChanged
              excert: "public void onCharacteristicChanged(BluetoothGatt source, BluetoothGattCharacte…"
            - id: CoospoH9zConnector.Session.onCharacteristicChanged_2
              excert: "public void onCharacteristicChanged(BluetoothGatt source, BluetoothGattCharacte…"
            - id: CoospoH9zConnector.Session.isCurrent
              excert: private boolean isCurrent(BluetoothGatt source)
            - id: CoospoH9zConnector.Session.isMeasurement
              excert: private boolean isMeasurement(BluetoothGattCharacteristic characteristic)
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/xiaomi/XiaomiBand9Connector.java
        nodes:
        - id: apkGeS|vCfFXS
          excert: import android.Manifest;
        - id: XiaomiBand9Connector
          excert: "public final class XiaomiBand9Connector {"
          children:
          - id: XiaomiBand9Connector.APm1DX|lYQ62E
            excert: private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805f…
          - id: XiaomiBand9Connector.XiaomiBand9Connector
            excert: public XiaomiBand9Connector(Context context)
          - id: XiaomiBand9Connector.FetchResult
            excert: "public record FetchResult(int available, int saved, int skipped) {"
          - id: XiaomiBand9Connector.hasConfiguration
            excert: public boolean hasConfiguration()
          - id: XiaomiBand9Connector.importConfiguration
            excert: public void importConfiguration(InputStream input) throws IOException
          - id: XiaomiBand9Connector.recordPermissionDenied
            excert: public void recordPermissionDenied()
          - id: XiaomiBand9Connector.fetchConfigured
            excert: public FetchResult fetchConfigured() throws XiaomiFetchException
          - id: XiaomiBand9Connector.fetchConfigured_2
            excert: public FetchResult fetchConfigured(CancellationSignal cancellation) throws Xiao…
          - id: XiaomiBand9Connector.recordFailure
            excert: "private static void recordFailure(Consumer<String> trace, String phase, int sav…"
          - id: XiaomiBand9Connector.preferences
            excert: private SharedPreferences preferences()
          - id: XiaomiBand9Connector.fetch
            excert: "private synchronized FetchResult fetch(String address, byte[] authKey, Consumer…"
          - id: XiaomiBand9Connector.rawDirectory
            excert: public Path rawDirectory(String address)
          - id: XiaomiBand9Connector.canonicalAddress
            excert: private static String canonicalAddress(String address)
          - id: XiaomiBand9Connector.closeQuietly
            excert: private static void closeQuietly(BluetoothSocket socket)
          - id: XiaomiBand9Connector.connect
            excert: private static void connect(BluetoothSocket socket) throws IOException
```
/answer b81e-6-5 allow
ReasoningToken: 16
Control Request:
```yaml
id: b81e-7-0
tool: ast_retrieve
arguments:
  read:
  - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/HourlyCollection.java
    ids:
    - HourlyCollection
  - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/HourlyCollectionService.java
    ids:
    - HourlyCollectionService
  - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/CollectionBootReceiver.java
    ids:
    - CollectionBootReceiver
  - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/coospo/CoospoCollectorService.java
    ids:
    - CoospoCollectorService
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp/src/main
    pattern: <service|<application|<activity|android:(name|exported|permission|foregroundServiceType|enabled|label|directBootAware)=
    file_include_mask:
    - AndroidManifest.xml
    limit: 50
  reason: "Manifest, Job-Scheduling, Jobservice, Boot-Receiver, Coospo-Service lesen"
```
/answer b81e-7-0 allow
Control Request:
```yaml
id: b81e-8-7
result:
  structuredContent:
    search:
      results:
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp/src/main
        matches:
        - path: AndroidManifest.xml
          matches:
          - <uses-permission android:name="android.permission.BLUETOOTH" android:maxSdkVersion="30" />
          - <uses-permission android:name="android.permission.BLUETOOTH_ADMIN" android:maxSdkVersion="30" />
          - <uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" android:maxSdkVersion="30" />
          - <uses-permission android:name="android.permission.BLUETOOTH_SCAN" android:usesPermissionFlags="neverForLocation" tools:targetApi="s" />
          - <uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
          - <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
          - <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
          - <uses-permission android:name="android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" />
          - <uses-permission android:name="android.permission.FOREGROUND_SERVICE_LOCATION" />
          - <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
          - <application
          - android:label="@string/app_name"
          - <activity
          - android:name=".MainActivity"
          - android:exported="true">
          - <action android:name="android.intent.action.MAIN" />
          - <category android:name="android.intent.category.LAUNCHER" />
          - <receiver android:name=".CollectionBootReceiver" android:exported="false">
          - <action android:name="android.intent.action.BOOT_COMPLETED" />
          - <action android:name="android.intent.action.MY_PACKAGE_REPLACED" />
          - <service
          - android:name=".coospo.CoospoCollectorService"
          - android:exported="false"
          - android:foregroundServiceType="connectedDevice|location" />
          - android:name=".HourlyCollectionService"
          - android:exported="true"
          - android:permission="android.permission.BIND_JOB_SERVICE" />
    read:
      results:
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/HourlyCollection.java
        nodes:
        - id: HourlyCollection
          type: ClassOrInterfaceDeclaration
          excert: "final class HourlyCollection {"
          children:
          - id: HourlyCollection.RuhZuT|7yPpd3
            type: StatementGroup
            code: |2
                private static final int PERIODIC_JOB = 1;
                private static final int BOOT_JOB = 2;
                private static final long INTERVAL = TimeUnit.HOURS.toMillis(1);
                private static final long FLEX = TimeUnit.MINUTES.toMillis(5);
                private static final String ENABLED = "enabled";
                private static final String SCHEDULED_SINCE = "scheduled_since";
                private static final String LAST_STARTED = "last_started";
                private static final String LAST_RESULT = "last_result";
                private static final String LAST_FINISHED = "last_finished";
          - id: HourlyCollection.HourlyCollection
            type: ConstructorDeclaration
            code: |2
                private HourlyCollection() {
                }
          - id: HourlyCollection.preferences
            type: MethodDeclaration
            code: |2
                static SharedPreferences preferences(Context context) {
                  return context.getSharedPreferences("hourly_collection", Context.MODE_PRIVATE);
                }
          - id: HourlyCollection.enabled
            type: MethodDeclaration
            code: |2
                static boolean enabled(Context context) {
                  return preferences(context).getBoolean(ENABLED, true);
                }
          - id: HourlyCollection.setEnabled
            type: MethodDeclaration
            code: |2
                static void setEnabled(Context context, boolean enabled) {
                  var editor = preferences(context).edit().putBoolean(ENABLED, enabled);
                  if (!enabled)
                    editor.remove(SCHEDULED_SINCE);
                  editor.apply();
                  if (enabled)
                    schedule(context, false);
                  else {
                    JobScheduler scheduler = context.getSystemService(JobScheduler.class);
                    scheduler.cancel(PERIODIC_JOB);
                    scheduler.cancel(BOOT_JOB);
                  }
                }
          - id: HourlyCollection.isScheduled
            type: MethodDeclaration
            code: |2
                static boolean isScheduled(Context context) {
                  return context.getSystemService(JobScheduler.class).getPendingJob(PERIODIC_JOB) != null;
                }
          - id: HourlyCollection.schedule
            type: MethodDeclaration
            code: |2
                static void schedule(Context context, boolean afterBoot) {
                  if (!enabled(context) || !new XiaomiBand9Connector(context).hasConfiguration())
                    return;
                  JobScheduler scheduler = context.getSystemService(JobScheduler.class);
                  ComponentName service = new ComponentName(context, HourlyCollectionService.class);
                  var prefs = preferences(context);
                  boolean existing = scheduler.getPendingJob(PERIODIC_JOB) != null;
                  boolean scheduled = existing || enqueue(scheduler, new JobInfo.Builder(PERIODIC_JOB, service).setPeriodic(INTERVAL, FLEX).setPersisted(true).build());
                  if (scheduled && (!existing || !prefs.contains(SCHEDULED_SINCE)))
                    prefs.edit().putLong(SCHEDULED_SINCE, System.currentTimeMillis()).apply();
                  if (afterBoot && scheduler.getPendingJob(BOOT_JOB) == null)
                    enqueue(scheduler, new JobInfo.Builder(BOOT_JOB, service).setMinimumLatency(TimeUnit.SECONDS.toMillis(1)).build());
                }
          - id: HourlyCollection.recordStart
            type: MethodDeclaration
            code: |2
                static void recordStart(Context context) {
                  preferences(context).edit().putLong(LAST_STARTED, System.currentTimeMillis()).apply();
                }
          - id: HourlyCollection.recordResult
            type: MethodDeclaration
            code: |2
                static void recordResult(Context context, String result) {
                  preferences(context).edit().putString(LAST_RESULT, result).putLong(LAST_FINISHED, System.currentTimeMillis()).apply();
                }
          - id: HourlyCollection.snapshot
            type: MethodDeclaration
            code: |2
                static Snapshot snapshot(Context context) {
                  var prefs = preferences(context);
                  return new Snapshot(prefs.getLong(SCHEDULED_SINCE, 0), prefs.getLong(LAST_STARTED, 0), prefs.getLong(LAST_FINISHED, 0), prefs.getString(LAST_RESULT, null));
                }
          - id: HourlyCollection.enqueue
            type: MethodDeclaration
            code: |2
                private static boolean enqueue(JobScheduler scheduler, JobInfo job) {
                  if (scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS)
                    return true;
                  Log.w("HrvCollector", "Could not schedule Xiaomi collection job " + job.getId());
                  return false;
                }
          - id: HourlyCollection.Snapshot
            type: RecordDeclaration
            excert: "record Snapshot(long scheduledSince, long started, long finished, String result…"
            children:
            - id: HourlyCollection.Snapshot.awaitingResult
              type: MethodDeclaration
              code: |2
                    boolean awaitingResult() {
                      return started > finished && started >= scheduledSince;
                    }
            - id: HourlyCollection.Snapshot.delayed
              type: MethodDeclaration
              code: |2
                    boolean delayed(long now) {
                      long reference = Math.max(scheduledSince, Math.max(started, finished));
                      return reference > 0 && now - reference >= 2 * INTERVAL;
                    }
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/HourlyCollectionService.java
        nodes:
        - id: HourlyCollectionService
          type: ClassOrInterfaceDeclaration
          excert: "public final class HourlyCollectionService extends JobService {"
          children:
          - id: HourlyCollectionService.BirMwP|zQDDz6
            type: StatementGroup
            code: |2
                private final Handler main = new Handler(Looper.getMainLooper());
                private Run active;
          - id: HourlyCollectionService.onStartJob
            type: MethodDeclaration
            code: |2
                @Override
                public boolean onStartJob(JobParameters params) {
                  if (active != null || !HourlyCollection.enabled(this))
                    return false;
                  HourlyCollection.recordStart(this);
                  var connector = new XiaomiBand9Connector(this);
                  boolean configured = connector.hasConfiguration();
                  if (!configured || !BackgroundChecks.hasBluetoothPermission(this)) {
                    HourlyCollection.recordResult(this, getString(!configured ? R.string.hourly_needs_configuration : R.string.hourly_needs_permission));
                    return false;
                  }
                  var run = new Run(params);
                  var attempt = CollectionWork.SHARED.startScheduled(() -> {
                    if (run.signal.isCanceled() || !HourlyCollection.enabled(this))
                      return null;
                    return CollectionWork.fetch(getApplicationContext(), connector, run.signal);
                  });
                  run.owner = attempt.owner();
                  active = run;
                  attempt.result().thenAccept(result -> main.post(() -> finish(run, result)));
                  return true;
                }
          - id: HourlyCollectionService.onStopJob
            type: MethodDeclaration
            code: |2
                @Override
                public boolean onStopJob(JobParameters params) {
                  if (active != null && active.params.getJobId() == params.getJobId())
                    cancelActive(stopMessage(params));
                  return false;
                }
          - id: HourlyCollectionService.onDestroy
            type: MethodDeclaration
            code: |2
                @Override
                public void onDestroy() {
                  cancelActive(R.string.hourly_stopped);
                  super.onDestroy();
                }
          - id: HourlyCollectionService.finish
            type: MethodDeclaration
            code: |2
                private void finish(Run run, String result) {
                  if (active != run)
                    return;
                  active = null;
                  if (HourlyCollection.enabled(this))
                    HourlyCollection.recordResult(this, result != null ? result : getString(R.string.hourly_stopped));
                  jobFinished(run.params, false);
                }
          - id: HourlyCollectionService.cancelActive
            type: MethodDeclaration
            code: |2
                private void cancelActive(int message) {
                  if (active != null) {
                    Run run = active;
                    active = null;
                    if (run.owner != null) {
                      run.signal.cancel();
                      run.owner.interrupt();
                    }
                    if (HourlyCollection.enabled(this))
                      HourlyCollection.recordResult(this, getString(message));
                  }
                }
          - id: HourlyCollectionService.stopMessage
            type: MethodDeclaration
            code: |2
                private static int stopMessage(JobParameters params) {
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                    return switch(params.getStopReason()) {
                      case JobParameters.STOP_REASON_TIMEOUT ->
                        R.string.hourly_stopped_timeout;
                      case JobParameters.STOP_REASON_BACKGROUND_RESTRICTION, JobParameters.STOP_REASON_APP_STANDBY, JobParameters.STOP_REASON_QUOTA ->
                        R.string.hourly_stopped_background_limit;
                      default ->
                        R.string.hourly_stopped;
                    };
                  return R.string.hourly_stopped;
                }
          - id: HourlyCollectionService.Run
            type: ClassOrInterfaceDeclaration
            excert: "private static final class Run {"
            children:
            - id: HourlyCollectionService.Run.jlLc2F|8SR1WZ
              type: StatementGroup
              code: |2
                    final JobParameters params;
                    final CancellationSignal signal = new CancellationSignal();
                    Thread owner;
            - id: HourlyCollectionService.Run.Run
              type: ConstructorDeclaration
              code: |2
                    Run(JobParameters params) {
                      this.params = params;
                    }
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/CollectionBootReceiver.java
        nodes:
        - id: CollectionBootReceiver
          type: ClassOrInterfaceDeclaration
          excert: "public final class CollectionBootReceiver extends BroadcastReceiver {"
          children:
          - id: CollectionBootReceiver.onReceive
            type: MethodDeclaration
            code: |2
                @Override
                public void onReceive(Context context, Intent intent) {
                  String action = intent.getAction();
                  if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
                    HourlyCollection.schedule(context, Intent.ACTION_BOOT_COMPLETED.equals(action));
                    CoospoCollectorService.resumeAfterBoot(context);
                  }
                }
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/coospo/CoospoCollectorService.java
        nodes:
        - id: CoospoCollectorService
          type: ClassOrInterfaceDeclaration
          excert: "public final class CoospoCollectorService extends Service {"
          children:
          - id: CoospoCollectorService.wssl5M|IL2fAP
            type: StatementGroup
            code: |2
                private static final String CHANNEL = "coospo_collection";
                private static final int NOTIFICATION_ID = 1909;
                private static final String ACTION_START = "xy.hrvapp.coospo.START";
                private static final String ACTION_RESUME = "xy.hrvapp.coospo.RESUME";
                private static final String ACTION_STOP = "xy.hrvapp.coospo.STOP";
                private static final String ENABLED = "enabled";
                private static final String ARCHIVE_FAILED = "archive_failed";
                private static final long INITIAL_RETRY_MS = 5_000;
                private static final long MAX_RETRY_MS = 300_000;
          - id: CoospoCollectorService.Observer
            type: ClassOrInterfaceDeclaration
            excert: "public interface Observer {"
            children:
            - id: CoospoCollectorService.Observer.onState
              type: MethodDeclaration
              code: |2
                    void onState(boolean running, int status, boolean retrying);
            - id: CoospoCollectorService.Observer.onMeasurement
              type: MethodDeclaration
              code: |2
                    void onMeasurement(HeartRateMeasurement measurement);
          - id: CoospoCollectorService.LocalBinder
            type: ClassOrInterfaceDeclaration
            excert: "public final class LocalBinder extends Binder {"
            children:
            - id: CoospoCollectorService.LocalBinder.observe
              type: MethodDeclaration
              code: |2
                    public void observe(Observer observer) {
                      CoospoCollectorService.this.observer = observer;
                      observer.onState(writer != null, status, retrying);
                    }
            - id: CoospoCollectorService.LocalBinder.clearObserver
              type: MethodDeclaration
              code: |2
                    public void clearObserver(Observer observer) {
                      if (CoospoCollectorService.this.observer == observer)
                        CoospoCollectorService.this.observer = null;
                    }
            - id: CoospoCollectorService.LocalBinder.stopCollection
              type: MethodDeclaration
              code: |2
                    public void stopCollection() {
                      endCollection(R.string.coospo_idle);
                    }
          - id: CoospoCollectorService.Kr96ba|whxlgL
            type: StatementGroup
            code: |2
                private final Handler main = new Handler(Looper.getMainLooper());
                private final LocalBinder binder = new LocalBinder();
                private final Runnable retry = this::reconnect;
                private CoospoH9zConnector connector;
                private CoospoRawWriter writer;
                private Observer observer;
                private int status = R.string.coospo_idle;
                private int lastStartId;
                private int runGeneration;
                private boolean retrying;
                private long nextRetryMs = INITIAL_RETRY_MS;
          - id: CoospoCollectorService.start
            type: MethodDeclaration
            code: |2
                public static boolean start(Context context) {
                  return requestStart(context, ACTION_START);
                }
          - id: CoospoCollectorService.resumeAfterBoot
            type: MethodDeclaration
            code: |2
                public static void resumeAfterBoot(Context context) {
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && preferences(context).getBoolean(ENABLED, false) && CoospoH9zConnector.hasPermissions(context))
                    requestStart(context, ACTION_RESUME);
                }
          - id: CoospoCollectorService.requestStart
            type: MethodDeclaration
            code: |2
                private static boolean requestStart(Context context, String action) {
                  try {
                    context.startForegroundService(new Intent(context, CoospoCollectorService.class).setAction(action));
                    return true;
                  } catch (IllegalStateException | SecurityException e) {
                    Log.w("CoospoCollector", "Could not start background collection", e);
                    return false;
                  }
                }
          - id: CoospoCollectorService.preferences
            type: MethodDeclaration
            code: |2
                private static SharedPreferences preferences(Context context) {
                  return context.getSharedPreferences(CHANNEL, MODE_PRIVATE);
                }
          - id: CoospoCollectorService.onCreate
            type: MethodDeclaration
            code: |2
                @Override
                public void onCreate() {
                  super.onCreate();
                  if (preferences(this).getBoolean(ARCHIVE_FAILED, false))
                    status = R.string.coospo_archive_failed;
                  connector = new CoospoH9zConnector(this, this::onConnectionState, this::onRawMeasurement);
                }
          - id: CoospoCollectorService.onBind
            type: MethodDeclaration
            code: |2
                @Override
                public IBinder onBind(Intent intent) {
                  return binder;
                }
          - id: CoospoCollectorService.onStartCommand
            type: MethodDeclaration
            code: |2
                @Override
                public int onStartCommand(Intent intent, int flags, int startId) {
                  lastStartId = startId;
                  String action = intent == null ? null : intent.getAction();
                  if (ACTION_STOP.equals(action)) {
                    endCollection(R.string.coospo_idle);
                    return START_NOT_STICKY;
                  }
                  if (writer != null)
                    return START_STICKY;
                  if (!ACTION_START.equals(action) && !preferences(this).getBoolean(ENABLED, false)) {
                    stopSelfResult(startId);
                    return START_NOT_STICKY;
                  }
                  if (!CoospoH9zConnector.hasPermissions(this)) {
                    endCollection(permissionMessage());
                    return START_NOT_STICKY;
                  }
                  NotificationManager manager = getSystemService(NotificationManager.class);
                  manager.createNotificationChannel(new NotificationChannel(CHANNEL, getString(R.string.coospo_title), NotificationManager.IMPORTANCE_LOW));
                  try {
                    Notification notification = notification(R.string.coospo_starting);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                      int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE;
                      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
                        type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
                      startForeground(NOTIFICATION_ID, notification, type);
                    } else
                      startForeground(NOTIFICATION_ID, notification);
                  } catch (IllegalStateException | SecurityException e) {
                    Log.w("CoospoCollector", "Could not enter foreground mode", e);
                    endCollection(R.string.coospo_start_failed);
                    return START_NOT_STICKY;
                  }
                  ++runGeneration;
                  preferences(this).edit().putBoolean(ENABLED, true).remove(ARCHIVE_FAILED).apply();
                  nextRetryMs = INITIAL_RETRY_MS;
                  writer = new CoospoRawWriter(new File(getFilesDir(), CoospoRawArchive.RELATIVE_PATH), main, ready -> {
                    if (writer == ready)
                      connector.start();
                  }, this::onArchiveError);
                  publish(R.string.coospo_starting, false);
                  return START_STICKY;
                }
          - id: CoospoCollectorService.onDestroy
            type: MethodDeclaration
            code: |2
                @Override
                public void onDestroy() {
                  observer = null;
                  closeCollection(null);
                  super.onDestroy();
                }
          - id: CoospoCollectorService.endCollection
            type: MethodDeclaration
            code: |2
                private void endCollection(int message) {
                  preferences(this).edit().putBoolean(ENABLED, false).putBoolean(ARCHIVE_FAILED, message == R.string.coospo_archive_failed).apply();
                  int generation = ++runGeneration;
                  int startId = lastStartId;
                  closeCollection(saved -> {
                    if (runGeneration == generation) {
                      if (!saved) {
                        preferences(this).edit().putBoolean(ARCHIVE_FAILED, true).apply();
                        publish(R.string.coospo_archive_failed, false);
                      }
                      stopForeground(STOP_FOREGROUND_REMOVE);
                      stopSelfResult(startId);
                    }
                  });
                  publish(message, false);
                }
          - id: CoospoCollectorService.closeCollection
            type: MethodDeclaration
            code: |2
                private void closeCollection(Consumer<Boolean> onClosed) {
                  CoospoRawWriter previous = writer;
                  writer = null;
                  main.removeCallbacks(retry);
                  connector.stop();
                  if (previous != null)
                    previous.close(onClosed);
                  else if (onClosed != null)
                    onClosed.accept(true);
                }
          - id: CoospoCollectorService.onArchiveError
            type: MethodDeclaration
            code: |2
                private void onArchiveError(CoospoRawWriter failed) {
                  if (writer == failed)
                    endCollection(R.string.coospo_archive_failed);
                }
          - id: CoospoCollectorService.onRawMeasurement
            type: MethodDeclaration
            code: |2
                private void onRawMeasurement(long timestampMillis, byte[] payload) {
                  if (writer == null || !writer.append(timestampMillis, payload))
                    return;
                  nextRetryMs = INITIAL_RETRY_MS;
                  if (observer != null) {
                    HeartRateMeasurement measurement = HeartRateMeasurement.decode(timestampMillis, payload);
                    if (measurement != null)
                      observer.onMeasurement(measurement);
                  }
                }
          - id: CoospoCollectorService.onConnectionState
            type: MethodDeclaration
            code: |2
                private void onConnectionState(CoospoH9zConnector.State state) {
                  if (writer == null)
                    return;
                  switch(state) {
                    case IDLE ->
                      {
                      }
                    case SCANNING ->
                      publish(R.string.coospo_scanning, false);
                    case CONNECTING ->
                      publish(R.string.coospo_connecting, false);
                    case STREAMING ->
                      publish(R.string.coospo_streaming, false);
                    case PERMISSION_REQUIRED ->
                      endCollection(permissionMessage());
                    case BLUETOOTH_UNAVAILABLE ->
                      retryAfter(R.string.collection_bluetooth_unavailable);
                    case SCAN_FAILED ->
                      retryAfter(R.string.coospo_scan_failed);
                    case NOT_FOUND ->
                      retryAfter(R.string.coospo_not_found);
                    case CONNECTION_FAILED ->
                      retryAfter(R.string.coospo_connection_failed);
                    case SETUP_TIMEOUT ->
                      retryAfter(R.string.coospo_setup_timeout);
                    case PROFILE_UNAVAILABLE ->
                      retryAfter(R.string.coospo_profile_unavailable);
                    case DISCONNECTED ->
                      retryAfter(R.string.coospo_disconnected);
                    case STREAM_TIMEOUT ->
                      retryAfter(R.string.coospo_stream_timeout);
                  }
                }
          - id: CoospoCollectorService.permissionMessage
            type: MethodDeclaration
            code: |2
                private int permissionMessage() {
                  return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? R.string.coospo_permission_required : R.string.coospo_location_required;
                }
          - id: CoospoCollectorService.reconnect
            type: MethodDeclaration
            code: |2
                private void reconnect() {
                  if (writer != null)
                    connector.start();
                }
          - id: CoospoCollectorService.retryAfter
            type: MethodDeclaration
            code: |2
                private void retryAfter(int message) {
                  main.postDelayed(retry, nextRetryMs);
                  nextRetryMs = Math.min(nextRetryMs * 2, MAX_RETRY_MS);
                  publish(message, true);
                }
          - id: CoospoCollectorService.publish
            type: MethodDeclaration
            code: |2
                private void publish(int status, boolean retrying) {
                  this.status = status;
                  this.retrying = retrying;
                  if (writer != null) {
                    NotificationManager manager = getSystemService(NotificationManager.class);
                    manager.notify(NOTIFICATION_ID, notification(retrying ? R.string.coospo_notification_retry : status));
                  }
                  if (observer != null)
                    observer.onState(writer != null, status, retrying);
                }
          - id: CoospoCollectorService.notification
            type: MethodDeclaration
            code: |2
                private Notification notification(int status) {
                  int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
                  PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), flags);
                  PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, CoospoCollectorService.class).setAction(ACTION_STOP), flags);
                  return new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_coospo_notification).setContentTitle(getString(R.string.coospo_title)).setContentText(getString(status)).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true).addAction(new Notification.Action.Builder(null, getString(R.string.coospo_stop), stop).build()).build();
                }
```
/answer b81e-8-7 allow
ReasoningToken: 3234
Control Request:
```yaml
id: b81e-9-0
tool: ast_retrieve
arguments:
  read:
  - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/coospo/CoospoH9zConnector.java
    ids:
    - CoospoH9zConnector
  - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/BackgroundChecks.java
    ids:
    - BackgroundChecks
  - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/CollectionWork.java
    ids:
    - CollectionWork
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp
    pattern: minSdk|targetSdk|compileSdk|androidx|workmanager
    dir_exclude_mask:
    - tools
    - build
    - .gradle
    - .git
    file_include_mask:
    - '*.gradle'
    - '*.kts'
    - '*.xml'
    - '*.properties'
    - '*.toml'
    limit: 20
  reason: "Connector, Work, Checks lesen"
```
/answer b81e-9-0 allow
Control Request:
```yaml
id: b81e-a-9
result:
  structuredContent:
    search:
      results:
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp
    read:
      results:
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/coospo/CoospoH9zConnector.java
        nodes:
        - id: CoospoH9zConnector
          type: ClassOrInterfaceDeclaration
          excert: /**  * Start and stop on the main thread; listeners are called on that thread. …
          docstring: Start and stop on the main thread; listeners are called on that thread.
          children:
          - id: CoospoH9zConnector.8WZmNJ|Tb1LRF
            type: StatementGroup
            code: |2
                public static final String DEVICE_NAME = "H9Z 40647";
                private static final UUID HEART_RATE_SERVICE = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb");
                private static final UUID HEART_RATE_MEASUREMENT = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb");
                private static final UUID CLIENT_CONFIGURATION = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
                private static final long SCAN_TIMEOUT_MS = 15_000;
                private static final long SETUP_TIMEOUT_MS = 20_000;
                private static final long STREAM_TIMEOUT_MS = 60_000;
          - id: CoospoH9zConnector.State
            type: EnumDeclaration
            code: |2
                public enum State {

                  IDLE,
                  SCANNING,
                  CONNECTING,
                  STREAMING,
                  PERMISSION_REQUIRED,
                  BLUETOOTH_UNAVAILABLE,
                  SCAN_FAILED,
                  NOT_FOUND,
                  CONNECTION_FAILED,
                  SETUP_TIMEOUT,
                  PROFILE_UNAVAILABLE,
                  DISCONNECTED,
                  STREAM_TIMEOUT
                }
          - id: CoospoH9zConnector.Stage
            type: EnumDeclaration
            code: |2
                private enum Stage {

                  SCANNING, CONNECTING, DISCOVERING, SUBSCRIBING, STREAMING
                }
          - id: CoospoH9zConnector.RawListener
            type: ClassOrInterfaceDeclaration
            excert: "interface RawListener {"
            children:
            - id: CoospoH9zConnector.RawListener.accept
              type: MethodDeclaration
              code: |2
                    void accept(long timestampMillis, byte[] value);
          - id: CoospoH9zConnector.teYJaH|p7Wwc1
            type: StatementGroup
            code: |2
                private final Context context;
                private final Handler main = new Handler(Looper.getMainLooper());
                private final Consumer<State> onState;
                private final RawListener onMeasurement;
                private Session active;
          - id: CoospoH9zConnector.CoospoH9zConnector
            type: ConstructorDeclaration
            code: |2
                public CoospoH9zConnector(Context context, Consumer<State> onState, RawListener onMeasurement) {
                  this.context = context.getApplicationContext();
                  this.onState = onState;
                  this.onMeasurement = onMeasurement;
                }
          - id: CoospoH9zConnector.requiredPermissions
            type: MethodDeclaration
            code: |2
                public static String[] requiredPermissions() {
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
                    return new String[] { Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT };
                  return new String[] { Manifest.permission.ACCESS_FINE_LOCATION };
                }
          - id: CoospoH9zConnector.hasPermissions
            type: MethodDeclaration
            code: |2
                public static boolean hasPermissions(Context context) {
                  for (String permission : requiredPermissions()) {
                    if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED)
                      return false;
                  }
                  return true;
                }
          - id: CoospoH9zConnector.isActive
            type: MethodDeclaration
            code: |2
                public boolean isActive() {
                  return active != null;
                }
          - id: CoospoH9zConnector.start
            type: MethodDeclaration
            code: |2
                public void start() {
                  if (isActive())
                    return;
                  if (!hasPermissions(context)) {
                    finish(State.PERMISSION_REQUIRED);
                    return;
                  }
                  try {
                    BluetoothManager manager = context.getSystemService(BluetoothManager.class);
                    BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
                    BluetoothLeScanner scanner = adapter == null || !adapter.isEnabled() ? null : adapter.getBluetoothLeScanner();
                    if (scanner == null) {
                      finish(State.BLUETOOTH_UNAVAILABLE);
                      return;
                    }
                    Session session = new Session(scanner);
                    active = session;
                    scanner.startScan(Collections.singletonList(new ScanFilter.Builder().setDeviceName(DEVICE_NAME).build()), new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_BALANCED).build(), session.scanCallback);
                    main.postDelayed(session.timeout, SCAN_TIMEOUT_MS);
                    onState.accept(State.SCANNING);
                  } catch (SecurityException e) {
                    finish(State.PERMISSION_REQUIRED);
                  } catch (IllegalStateException e) {
                    finish(State.BLUETOOTH_UNAVAILABLE);
                  }
                }
          - id: CoospoH9zConnector.stop
            type: MethodDeclaration
            code: |2
                public void stop() {
                  if (isActive())
                    finish(State.IDLE);
                }
          - id: CoospoH9zConnector.finish
            type: MethodDeclaration
            code: |2
                private void finish(State state) {
                  Session session = active;
                  active = null;
                  if (session != null) {
                    main.removeCallbacks(session.timeout);
                    session.stopScan();
                    if (session.gatt != null)
                      try {
                        session.gatt.close();
                      } catch (SecurityException ignored) {
                      }
                  }
                  onState.accept(state);
                }
          - id: CoospoH9zConnector.Session
            type: ClassOrInterfaceDeclaration
            excert: "private final class Session extends BluetoothGattCallback {"
            children:
            - id: CoospoH9zConnector.Session.2JjiXS|uV2GHJ
              type: StatementGroup
              code: |2
                    private BluetoothLeScanner scanner;
                    private BluetoothGatt gatt;
                    private Stage stage = Stage.SCANNING;
                    private long lastMeasurementElapsed;
                    private final Runnable timeout = () -> {
                      if (active == this)
                        checkTimeout();
                    };
                    private final ScanCallback scanCallback = new ScanCallback() {

                      @Override
                      public void onScanResult(int callbackType, ScanResult result) {
                        ScanRecord record = result.getScanRecord();
                        if (record != null && DEVICE_NAME.equals(record.getDeviceName()))
                          main.post(() -> connect(result.getDevice()));
                      }

                      @Override
                      public void onScanFailed(int errorCode) {
                        main.post(() -> {
                          if (active == Session.this && stage == Stage.SCANNING)
                            finish(State.SCAN_FAILED);
                        });
                      }
                    };
            - id: CoospoH9zConnector.Session.Session
              type: ConstructorDeclaration
              code: |2
                    Session(BluetoothLeScanner scanner) {
                      this.scanner = scanner;
                    }
            - id: CoospoH9zConnector.Session.checkTimeout
              type: MethodDeclaration
              code: |2
                    private void checkTimeout() {
                      if (stage == Stage.STREAMING) {
                        long remaining = STREAM_TIMEOUT_MS - (SystemClock.elapsedRealtime() - lastMeasurementElapsed);
                        if (remaining > 0)
                          main.postDelayed(timeout, remaining);
                        else
                          finish(State.STREAM_TIMEOUT);
                      } else
                        finish(stage == Stage.SCANNING ? State.NOT_FOUND : State.SETUP_TIMEOUT);
                    }
            - id: CoospoH9zConnector.Session.stopScan
              type: MethodDeclaration
              code: |2
                    private void stopScan() {
                      if (scanner == null)
                        return;
                      try {
                        scanner.stopScan(scanCallback);
                      } catch (IllegalStateException | SecurityException ignored) {
                      }
                      scanner = null;
                    }
            - id: CoospoH9zConnector.Session.connect
              type: MethodDeclaration
              code: |2
                    private void connect(BluetoothDevice device) {
                      if (active != this || stage != Stage.SCANNING)
                        return;
                      stage = Stage.CONNECTING;
                      main.removeCallbacks(timeout);
                      stopScan();
                      try {
                        gatt = device.connectGatt(context, false, this, BluetoothDevice.TRANSPORT_LE);
                        if (gatt == null) {
                          finish(State.CONNECTION_FAILED);
                          return;
                        }
                        main.postDelayed(timeout, SETUP_TIMEOUT_MS);
                        onState.accept(State.CONNECTING);
                      } catch (SecurityException e) {
                        finish(State.PERMISSION_REQUIRED);
                      }
                    }
            - id: CoospoH9zConnector.Session.onConnectionStateChange
              type: MethodDeclaration
              code: |2
                    @Override
                    public void onConnectionStateChange(BluetoothGatt source, int status, int newState) {
                      main.post(() -> {
                        if (!isCurrent(source))
                          return;
                        if (status != BluetoothGatt.GATT_SUCCESS || newState == BluetoothProfile.STATE_DISCONNECTED)
                          finish(stage == Stage.STREAMING ? State.DISCONNECTED : State.CONNECTION_FAILED);
                        else if (stage == Stage.CONNECTING && newState == BluetoothProfile.STATE_CONNECTED) {
                          stage = Stage.DISCOVERING;
                          try {
                            if (!gatt.discoverServices())
                              finish(State.CONNECTION_FAILED);
                          } catch (SecurityException e) {
                            finish(State.PERMISSION_REQUIRED);
                          }
                        }
                      });
                    }
            - id: CoospoH9zConnector.Session.onServicesDiscovered
              type: MethodDeclaration
              code: |2
                    @Override
                    public void onServicesDiscovered(BluetoothGatt source, int status) {
                      main.post(() -> {
                        if (!isCurrent(source) || stage != Stage.DISCOVERING)
                          return;
                        if (status != BluetoothGatt.GATT_SUCCESS) {
                          finish(State.CONNECTION_FAILED);
                          return;
                        }
                        BluetoothGattService service = gatt.getService(HEART_RATE_SERVICE);
                        BluetoothGattCharacteristic measurement = service == null ? null : service.getCharacteristic(HEART_RATE_MEASUREMENT);
                        BluetoothGattDescriptor configuration = measurement == null ? null : measurement.getDescriptor(CLIENT_CONFIGURATION);
                        if (configuration == null || (measurement.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0) {
                          finish(State.PROFILE_UNAVAILABLE);
                          return;
                        }
                        try {
                          stage = Stage.SUBSCRIBING;
                          if (!gatt.setCharacteristicNotification(measurement, true) || !enableNotifications(configuration))
                            finish(State.CONNECTION_FAILED);
                        } catch (SecurityException e) {
                          finish(State.PERMISSION_REQUIRED);
                        }
                      });
                    }
            - id: CoospoH9zConnector.Session.enableNotifications
              type: MethodDeclaration
              code: |2
                    @SuppressWarnings("deprecation")
                    private boolean enableNotifications(BluetoothGattDescriptor configuration) {
                      byte[] value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
                      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                        return gatt.writeDescriptor(configuration, value) == BluetoothStatusCodes.SUCCESS;
                      return configuration.setValue(value) && gatt.writeDescriptor(configuration);
                    }
            - id: CoospoH9zConnector.Session.onDescriptorWrite
              type: MethodDeclaration
              code: |2
                    @Override
                    public void onDescriptorWrite(BluetoothGatt source, BluetoothGattDescriptor descriptor, int status) {
                      main.post(() -> {
                        if (!isCurrent(source) || stage != Stage.SUBSCRIBING || !CLIENT_CONFIGURATION.equals(descriptor.getUuid()) || !isMeasurement(descriptor.getCharacteristic()))
                          return;
                        if (status != BluetoothGatt.GATT_SUCCESS) {
                          finish(State.CONNECTION_FAILED);
                          return;
                        }
                        main.removeCallbacks(timeout);
                        stage = Stage.STREAMING;
                        lastMeasurementElapsed = SystemClock.elapsedRealtime();
                        main.postDelayed(timeout, STREAM_TIMEOUT_MS);
                        onState.accept(State.STREAMING);
                      });
                    }
            - id: CoospoH9zConnector.Session.onCharacteristicChanged
              type: MethodDeclaration
              code: |2
                    @Override
                    @SuppressWarnings("deprecation")
                    public void onCharacteristicChanged(BluetoothGatt source, BluetoothGattCharacteristic characteristic) {
                      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
                        onCharacteristicChanged(source, characteristic, characteristic.getValue());
                    }
            - id: CoospoH9zConnector.Session.onCharacteristicChanged_2
              type: MethodDeclaration
              code: |2
                    @Override
                    public void onCharacteristicChanged(BluetoothGatt source, BluetoothGattCharacteristic characteristic, byte[] value) {
                      if (!isMeasurement(characteristic) || value == null)
                        return;
                      long receivedAt = System.currentTimeMillis();
                      byte[] payload = value.clone();
                      main.post(() -> {
                        if (isCurrent(source) && (stage == Stage.SUBSCRIBING || stage == Stage.STREAMING)) {
                          lastMeasurementElapsed = SystemClock.elapsedRealtime();
                          onMeasurement.accept(receivedAt, payload);
                        }
                      });
                    }
            - id: CoospoH9zConnector.Session.isCurrent
              type: MethodDeclaration
              code: |2
                    private boolean isCurrent(BluetoothGatt source) {
                      return active == this && gatt == source;
                    }
            - id: CoospoH9zConnector.Session.isMeasurement
              type: MethodDeclaration
              code: |2
                    private boolean isMeasurement(BluetoothGattCharacteristic characteristic) {
                      return HEART_RATE_MEASUREMENT.equals(characteristic.getUuid()) && characteristic.getService() != null && HEART_RATE_SERVICE.equals(characteristic.getService().getUuid());
                    }
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/BackgroundChecks.java
        nodes:
        - id: BackgroundChecks
          type: ClassOrInterfaceDeclaration
          excert: "final class BackgroundChecks {"
          children:
          - id: BackgroundChecks.BackgroundChecks
            type: ConstructorDeclaration
            code: |2
                  private BackgroundChecks() {}
          - id: BackgroundChecks.hasBluetoothPermission
            type: MethodDeclaration
            code: |2
                  static boolean hasBluetoothPermission(Context context) {
                      return Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                              || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
                  }
          - id: BackgroundChecks.warnings
            type: MethodDeclaration
            code: |2
                  static List<String> warnings(Context context) {
                      var messages = new ArrayList<String>();
                      if (hasBluetoothPermission(context) && !bluetoothEnabled(context)) {
                          messages.add(context.getString(R.string.collection_bluetooth_unavailable));
                      }

                      var activity = context.getSystemService(ActivityManager.class);
                      var usage = context.getSystemService(UsageStatsManager.class);
                      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && activity != null && activity.isBackgroundRestricted()) {
                          messages.add(context.getString(R.string.background_restricted));
                      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && usage != null
                              && usage.getAppStandbyBucket() >= UsageStatsManager.STANDBY_BUCKET_RARE) {
                          messages.add(context.getString(R.string.background_standby_limited));
                      }

                      var power = context.getSystemService(PowerManager.class);
                      if (power != null && power.isPowerSaveMode()) {
                          messages.add(context.getString(R.string.background_battery_saver));
                      }
                      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !context.getPackageManager().isAutoRevokeWhitelisted()) {
                          messages.add(context.getString(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                                  ? R.string.background_unused_app_pause : R.string.background_unused_app_permissions));
                      }
                      return messages;
                  }
          - id: BackgroundChecks.bluetoothEnabled
            type: MethodDeclaration
            code: |2
                  private static boolean bluetoothEnabled(Context context) {
                      var manager = context.getSystemService(BluetoothManager.class);
                      var adapter = manager == null ? null : manager.getAdapter();
                      try {
                          return adapter != null && adapter.isEnabled();
                      } catch (SecurityException e) {
                          return false;
                      }
                  }
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/CollectionWork.java
        nodes:
        - id: CollectionWork
          type: ClassOrInterfaceDeclaration
          excert: "final class CollectionWork {"
          children:
          - id: CollectionWork.rIQyEP|oJLrlY
            type: StatementGroup
            code: |2
                  static final CollectionWork SHARED = new CollectionWork();
                  private CompletableFuture<String> active;
          - id: CollectionWork.startManual
            type: MethodDeclaration
            code: |2
                  Attempt startManual(Supplier<String> transfer) {
                      return start(transfer, false);
                  }
          - id: CollectionWork.startScheduled
            type: MethodDeclaration
            code: |2
                  Attempt startScheduled(Supplier<String> transfer) {
                      return start(transfer, true);
                  }
          - id: CollectionWork.start
            type: MethodDeclaration
            code: |2
                  private synchronized Attempt start(Supplier<String> transfer, boolean joinRunning) {
                      if (active != null) {
                          return joinRunning ? new Attempt(active, null) : null;
                      }
                      var result = new CompletableFuture<String>();
                      var worker = new Thread(() -> {
                          String message = null;
                          try {
                              message = transfer.get();
                          } finally {
                              synchronized (this) {
                                  active = null;
                              }
                              result.complete(message);
                          }
                      }, "Xiaomi collection");
                      worker.start();
                      active = result;
                      return new Attempt(result, worker);
                  }
          - id: CollectionWork.Attempt
            type: RecordDeclaration
            code: |2
                  record Attempt(CompletableFuture<String> result, Thread owner) {}
          - id: CollectionWork.fetch
            type: MethodDeclaration
            code: |2
                  static String fetch(Context context, XiaomiBand9Connector connector, CancellationSignal signal) {
                      try {
                          var archive = connector.fetchConfigured(signal);
                          return context.getString(R.string.collection_finished, archive.saved(), archive.skipped());
                      } catch (XiaomiFetchException e) {
                          logFailure(e, signal);
                          return failureMessage(context, e);
                      } catch (RuntimeException e) {
                          logFailure(e, signal);
                          return context.getString(R.string.collection_failed);
                      }
                  }
          - id: CollectionWork.logFailure
            type: MethodDeclaration
            code: |2
                  private static void logFailure(Throwable failure, CancellationSignal signal) {
                      if ((signal == null || !signal.isCanceled()) && Log.isLoggable("HrvCollector", Log.DEBUG)) {
                          Log.d("HrvCollector", "Xiaomi collection failed", failure);
                      }
                  }
          - id: CollectionWork.failureMessage
            type: MethodDeclaration
            code: |2
                  private static String failureMessage(Context context, XiaomiFetchException failure) {
                      int resource = switch (failure.phase()) {
                          case CONFIGURATION -> R.string.collection_configuration_failed;
                          case BLUETOOTH_UNAVAILABLE -> R.string.collection_bluetooth_unavailable;
                          case BLUETOOTH_PERMISSION -> R.string.bluetooth_permission_required;
                          case RFCOMM_CONNECT -> R.string.collection_rfcomm_failed;
                          case SPP_HANDSHAKE -> R.string.collection_spp_failed;
                          case AUTHENTICATION -> R.string.collection_auth_failed;
                          case FILE_LIST -> R.string.collection_list_failed;
                          case FILE_TRANSFER -> R.string.collection_transfer_failed;
                          case FILE_INTEGRITY -> R.string.collection_integrity_failed;
                          case FILE_STORAGE -> R.string.collection_storage_failed;
                          case RFCOMM_CLOSE -> R.string.collection_close_failed;
                      };
                      String message = context.getString(resource);
                      if (failure.timedOut()) {
                          message = context.getString(R.string.collection_timeout, message);
                      }
                      if (failure.filesSaved() > 0) {
                          message = context.getString(R.string.collection_partial, message, failure.filesSaved());
                      }
                      return message;
                  }
```
/answer b81e-a-9 allow
ReasoningToken: 23
Control Request:
```yaml
id: b81e-b-0
tool: ast_retrieve
arguments:
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp
    pattern: minSdk|targetSdk|min-sdk|target-sdk|android:minSdkVersion|android:targetSdkVersion|--min-sdk|platform-
    dir_exclude_mask:
    - tools
    - .git
    - build/intermediates
    file_exclude_mask:
    - '*.java'
    - '*.class'
    - '*.dex'
    - '*.apk'
    limit: 20
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp/src/main/java
    pattern: IGNORE_BATTERY|isIgnoringBatteryOptimizations|requestPermissions|POST_NOTIFICATIONS|areNotificationsEnabled|ACTION_APPLICATION_DETAILS|BATTERY|CompanionDevice
    file_include_mask:
    - '*.java'
    limit: 30
  reason: "Build-Konfiguration (minSdk/targetSdk), Xiaomi Connector, Batterie-Optimierungsanfrage und Berechtigungsfluss suchen"
```
/answer b81e-b-0 allow
Control Request:
```yaml
id: b81e-c-b
result:
  structuredContent:
    search:
      results:
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp/src/main/java
        matches:
        - path: xy/hrvapp/MainActivity.java
          matches:
          - "if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !uiPreferences.getBoolean(\"coospo_notification_requested\", false)) {"
          - permissions.add(Manifest.permission.POST_NOTIFICATIONS);
          - "requestPermissions(permissions.toArray(new String[0]), COOSPO_PERMISSION);"
          - "requestPermissions(new String[] { Manifest.permission.BLUETOOTH_CONNECT }, requestCode);"
          - "startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts(\"package\", getPackageName(), null)));"
```
/answer b81e-c-b allow
Thinking:
Coospo-Vordergrunddienst, Job-Scheduling und Boot-Receiver sind durchgesehen; als Nächstes folgen der Xiaomi-Fetch, der Permission-Fluss in der MainActivity und die Build-Konfiguration.


ReasoningToken: 48
Control Request:
```yaml
id: b81e-d-0
tool: ast_retrieve
arguments:
  read:
  - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/xiaomi/XiaomiBand9Connector.java
    ids:
    - XiaomiBand9Connector.fetchConfigured_2
    - XiaomiBand9Connector.fetch
    - XiaomiBand9Connector.connect
  - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/MainActivity.java
    ids:
    - MainActivity.startCoospo
    - MainActivity.toggleCoospo
    - MainActivity.onRequestPermissionsResult
    - MainActivity.requestBluetoothPermission
    - MainActivity.refreshHourly
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp
    pattern: sdk
    dir_exclude_mask:
    - tools
    - .git
    - src
    file_exclude_mask:
    - '*.class'
    - '*.dex'
    - '*.apk'
    - '*.jar'
    file_include_mask:
    - '*.sh'
    - Makefile
    - '*.mk'
    - '*.json'
    - '*.yml'
    - '*.yaml'
    - '*.gradle'
    - '*.kts'
    - '*.properties'
    - '*.toml'
    - '*.txt'
    limit: 20
  reason: "Xiaomi fetch, Timeouts und MainActivity-Permissionfluss lesen"
```
/answer b81e-d-0 allow
Control Request:
```yaml
id: b81e-e-d
result:
  structuredContent:
    search:
      results:
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp
    read:
      results:
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/xiaomi/XiaomiBand9Connector.java
        nodes:
        - id: XiaomiBand9Connector.fetchConfigured_2
          type: MethodDeclaration
          code: |2
              public FetchResult fetchConfigured(CancellationSignal cancellation) throws XiaomiFetchException {
                if (cancellation != null)
                  cancellation.throwIfCanceled();
                var trace = diagnostics.session();
                trace.accept("Collection started");
                try {
                  var values = preferences().getAll();
                  String address = (String) values.get("address");
                  String key = (String) values.get("authkey");
                  try (var config = address == null || key == null ? XiaomiBand9Config.defaults() : XiaomiBand9Config.fromValues(address, key)) {
                    if (!config.isConfigured())
                      throw new IOException("No usable Xiaomi configuration");
                    var result = fetch(config.address, config.key, trace, cancellation);
                    trace.accept("Collection finished available=" + result.available() + " saved=" + result.saved() + " skipped=" + result.skipped());
                    return result;
                  }
                } catch (IOException | ClassCastException e) {
                  var failure = e instanceof XiaomiFetchException fetchFailure ? fetchFailure : new XiaomiFetchException(Phase.CONFIGURATION, 0, e);
                  recordFailure(trace, failure.phase().name(), failure.filesSaved(), failure.timedOut(), failure.getCause());
                  throw failure;
                } catch (RuntimeException e) {
                  recordFailure(trace, "INTERNAL", 0, false, e);
                  throw e;
                }
              }
        - id: XiaomiBand9Connector.fetch
          type: MethodDeclaration
          code: |2
              private synchronized FetchResult fetch(String address, byte[] authKey, Consumer<String> trace, CancellationSignal cancellation) throws XiaomiFetchException {
                if (Looper.getMainLooper().isCurrentThread())
                  throw new IllegalStateException("Run Xiaomi data collection on a worker thread");
                if (authKey == null || authKey.length != 16)
                  throw new IllegalArgumentException("Expected a 16-byte Xiaomi authentication key");
                String deviceAddress = canonicalAddress(address);
                Phase phase = Phase.BLUETOOTH_UNAVAILABLE;
                int saved = 0;
                byte[] key = authKey.clone();
                try {
                  if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
                    throw new SecurityException("BLUETOOTH_CONNECT permission is required");
                  BluetoothManager manager = context.getSystemService(BluetoothManager.class);
                  BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
                  if (adapter == null || !adapter.isEnabled())
                    throw new IOException("Bluetooth is unavailable or disabled");
                  phase = Phase.RFCOMM_CONNECT;
                  trace.accept("RFCOMM connecting");
                  try (BluetoothSocket socket = adapter.getRemoteDevice(deviceAddress).createRfcommSocketToServiceRecord(SPP)) {
                    if (cancellation != null) {
                      cancellation.setOnCancelListener(() -> closeQuietly(socket));
                      cancellation.throwIfCanceled();
                    }
                    connect(socket);
                    phase = Phase.SPP_HANDSHAKE;
                    trace.accept("RFCOMM connected; starting SPP handshake");
                    boolean logcat = Log.isLoggable("HrvCollector", Log.DEBUG);
                    try (var link = new SppV2(socket.getInputStream(), socket.getOutputStream(), message -> {
                      trace.accept(message);
                      if (logcat)
                        Log.d("HrvCollector", message);
                    });
                      var session = new XiaomiActivitySession(link)) {
                      link.start();
                      phase = Phase.AUTHENTICATION;
                      trace.accept("SPP ready; authenticating");
                      String language = Locale.getDefault().getLanguage().toUpperCase(Locale.ROOT);
                      session.authenticate(key, Build.VERSION.SDK_INT, Build.MODEL, language.length() == 2 ? language : "EN");
                      phase = Phase.FILE_STORAGE;
                      trace.accept("Authenticated; listing activity files");
                      var result = new ActivityArchive(rawDirectory(deviceAddress)).fetch(session, Instant.now(), trace);
                      saved = result.saved();
                      phase = Phase.RFCOMM_CLOSE;
                      return new FetchResult(result.available(), saved, result.skipped());
                    }
                  } finally {
                    if (cancellation != null)
                      cancellation.setOnCancelListener(null);
                  }
                } catch (XiaomiFetchException e) {
                  throw e;
                } catch (SecurityException e) {
                  Phase failure = phase == Phase.FILE_STORAGE || phase == Phase.AUTHENTICATION ? phase : Phase.BLUETOOTH_PERMISSION;
                  throw new XiaomiFetchException(failure, saved, e);
                } catch (IOException e) {
                  throw new XiaomiFetchException(phase, saved, e);
                } finally {
                  Arrays.fill(key, (byte) 0);
                }
              }
        - id: XiaomiBand9Connector.connect
          type: MethodDeclaration
          code: |2
              private static void connect(BluetoothSocket socket) throws IOException {
                var timer = Executors.newSingleThreadScheduledExecutor();
                var timedOut = new AtomicBoolean();
                var timeout = timer.schedule(() -> {
                  timedOut.set(true);
                  closeQuietly(socket);
                }, 20, TimeUnit.SECONDS);
                try {
                  socket.connect();
                } catch (IOException e) {
                  if (!timedOut.get())
                    throw e;
                  var failure = new SocketTimeoutException("RFCOMM connection timed out");
                  failure.initCause(e);
                  throw failure;
                } finally {
                  timeout.cancel(false);
                  timer.shutdownNow();
                }
              }
      - path: /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/MainActivity.java
        nodes:
        - id: MainActivity.startCoospo
          type: MethodDeclaration
          code: |2
              private void startCoospo() {
                if (CoospoCollectorService.start(this)) {
                  coospoButton.setEnabled(false);
                  coospoStatus.setText(R.string.coospo_starting);
                } else
                  showCoospoState(false, R.string.coospo_start_failed, false);
              }
        - id: MainActivity.toggleCoospo
          type: MethodDeclaration
          code: |2
              private void toggleCoospo() {
                if (coospoRunning) {
                  if (coospo != null)
                    coospo.stopCollection();
                  return;
                }
                ArrayList<String> permissions = new ArrayList<>();
                for (String required : CoospoH9zConnector.requiredPermissions()) {
                  if (checkSelfPermission(required) != PackageManager.PERMISSION_GRANTED)
                    permissions.add(required);
                }
                SharedPreferences uiPreferences = getPreferences(MODE_PRIVATE);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !uiPreferences.getBoolean("coospo_notification_requested", false)) {
                  uiPreferences.edit().putBoolean("coospo_notification_requested", true).apply();
                  permissions.add(Manifest.permission.POST_NOTIFICATIONS);
                }
                if (permissions.isEmpty())
                  startCoospo();
                else
                  requestPermissions(permissions.toArray(new String[0]), COOSPO_PERMISSION);
              }
        - id: MainActivity.onRequestPermissionsResult
          type: MethodDeclaration
          code: |2
              @Override
              public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
                super.onRequestPermissionsResult(requestCode, permissions, results);
                if (requestCode == COOSPO_PERMISSION) {
                  if (!CoospoH9zConnector.hasPermissions(this))
                    showCoospoState(false, Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? R.string.coospo_permission_required : R.string.coospo_location_required, false);
                  else if (resumed)
                    startCoospo();
                  else
                    coospoConnectOnResume = true;
                  return;
                }
                if (requestCode != CONNECT_PERMISSION && requestCode != BACKGROUND_BLUETOOTH_PERMISSION)
                  return;
                connection.requestingPermission = false;
                if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                  connection.connectOnResume = requestCode == CONNECT_PERMISSION;
                  connection.message = getString(R.string.ready_to_connect);
                } else {
                  connection.connector.recordPermissionDenied();
                  connection.message = getString(R.string.bluetooth_permission_required);
                }
                refresh();
              }
        - id: MainActivity.requestBluetoothPermission
          type: MethodDeclaration
          code: |2
              private void requestBluetoothPermission(int requestCode) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
                  return;
                connection.requestingPermission = true;
                connection.message = getString(R.string.bluetooth_permission_required);
                refresh();
                requestPermissions(new String[] { Manifest.permission.BLUETOOTH_CONNECT }, requestCode);
              }
        - id: MainActivity.refreshHourly
          type: MethodDeclaration
          code: |2
              private void refreshHourly() {
                boolean enabled = HourlyCollection.enabled(this);
                boolean configured = connection.connector.hasConfiguration();
                boolean hasPermission = BackgroundChecks.hasBluetoothPermission(this);
                boolean scheduled = enabled && configured && HourlyCollection.isScheduled(this);
                hourlyStatus.setText(!enabled ? R.string.hourly_disabled : !configured ? R.string.hourly_needs_configuration : scheduled ? R.string.hourly_scheduled : R.string.hourly_schedule_failed);
                bluetoothPermissionButton.setVisibility(enabled && configured && !hasPermission ? Button.VISIBLE : Button.GONE);
                bluetoothPermissionButton.setEnabled(!connection.busy && !connection.requestingPermission);
                var snapshot = HourlyCollection.snapshot(this);
                var attempts = new ArrayList<String>();
                var date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
                if (enabled && snapshot.awaitingResult())
                  attempts.add(getString(R.string.hourly_started, date.format(new Date(snapshot.started()))));
                if (snapshot.finished() > 0 && snapshot.result() != null)
                  attempts.add(getString(R.string.hourly_last_result, date.format(new Date(snapshot.finished())), snapshot.result()));
                if (attempts.isEmpty() && scheduled)
                  attempts.add(getString(R.string.hourly_no_result));
                hourlyResult.setText(String.join("\n", attempts));
                hourlyResult.setVisibility(attempts.isEmpty() ? TextView.GONE : TextView.VISIBLE);
                var warnings = new ArrayList<String>();
                if (enabled && configured) {
                  if (!hasPermission)
                    warnings.add(getString(R.string.hourly_needs_permission));
                  warnings.addAll(BackgroundChecks.warnings(this));
                  if (scheduled && snapshot.delayed(System.currentTimeMillis()))
                    warnings.add(getString(R.string.hourly_delayed));
                }
                backgroundWarnings.setText(String.join("\n", warnings));
                backgroundWarnings.setVisibility(warnings.isEmpty() ? TextView.GONE : TextView.VISIBLE);
              }
```
/answer b81e-e-d allow
ReasoningToken: 21
Control Request:
```yaml
id: b81e-f-0
tool: ast_retrieve
arguments:
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp
    pattern: "uses-sdk|minSdk|targetSdk|android-[0-9]+|aapt2?"
    dir_exclude_mask:
    - tools
    - .git
    - node_modules
    file_exclude_mask:
    - '*.class'
    - '*.dex'
    - '*.apk'
    - '*.jar'
    - '*.java'
    limit: 20
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp/src/main
    pattern: uses-sdk|tools:|foregroundServiceType|allowBackup|usesCleartext
    file_include_mask:
    - AndroidManifest.xml
    limit: 10
  reason: minSdk/targetSdk im Manifest und Build-Dateien finden
```
/answer b81e-f-0 allow
Control Request:
```yaml
id: b81e-10-f
result:
  structuredContent:
    search:
      results:
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp/src/main
        matches:
        - path: AndroidManifest.xml
          matches:
          - <uses-permission android:name="android.permission.BLUETOOTH_SCAN" android:usesPermissionFlags="neverForLocation" tools:targetApi="s" />
          - android:allowBackup="false"
          - android:usesCleartextTraffic="false">
          - android:foregroundServiceType="connectedDevice|location" />
```
/answer b81e-10-f allow
ReasoningToken: 16
Control Request:
```yaml
id: b81e-11-0
tool: run_command
arguments:
  items:
  - cwd: /home/user/xyan/XY.Archiv/hrvapp
    id: runTests
  reason: "Projektdateien auflisten, um die Build-Konfiguration (minSdk/targetSdk) zu finden"
```
/answer b81e-11-0 allow
Control Request:
```yaml
id: b81e-12-11
result:
  structuredContent:
    results:
    - index: 0
      stdout: |
        OK: Android lint passed (1 warnings; .build/reports/lint-results-debug.txt); 29 JVM unit tests passed
```
/answer b81e-12-11 allow
ReasoningToken: 58
Control Request:
```yaml
id: b81e-13-0
tool: ast_retrieve
arguments:
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp
    pattern: "(min|target)[-_ ]?sdk|MIN_SDK|TARGET_SDK|API_LEVEL|platforms/android"
    dir_exclude_mask:
    - tools
    - .git
    - .build
    file_exclude_mask:
    - '*.class'
    - '*.dex'
    - '*.apk'
    - '*.jar'
    limit: 20
    intent: locate_for_edit
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp/.build/reports
    pattern: Warning|warning
    limit: 10
  reason: Build-Skripte mit SDK-Version finden (auch versteckte Dateien)
```
/answer b81e-13-0 allow
Control Request:
```yaml
id: b81e-14-13
result:
  structuredContent:
    search:
      results:
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp/.build/reports
```
/answer b81e-14-13 allow
ReasoningToken: 4071
Control Request:
```yaml
id: b81e-15-0
tool: ast_retrieve
arguments:
  search:
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp/src/main/res
    pattern: (?i)autostart|battery|dontkill|background_
    file_include_mask:
    - strings.xml
    limit: 20
  - directory:
    - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/coospo
    pattern: flush|force\(|sync\(|FileChannel|Executor|Thread|BATCH|schedule
    file_include_mask:
    - CoospoRawWriter.java
    - CoospoRawArchive.java
    limit: 20
  reason: "Prüfen, ob Autostart/Akku-Hinweise in Ressourcen existieren und wie CoospoRawWriter schreibt (Flush/Batching)"
```
/answer b81e-15-0 allow
Control Request:
```yaml
id: b81e-16-15
result:
  structuredContent:
    search:
      results:
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp/src/main/res
        matches:
        - path: values/strings.xml
          matches:
          - <string name="hourly_scheduled">Scheduled about once an hour. Android may delay collection to save battery.</string>
          - <string name="hourly_stopped_background_limit">Android stopped the scheduled collection because of a background execution limit.</string>
          - <string name="background_restricted">Android reports that background activity for this app is restricted. Check the app battery settings.</string>
          - <string name="background_standby_limited">Android currently applies stricter background limits to this app in standby.</string>
          - <string name="background_battery_saver">Battery Saver is on. Android may delay collection.</string>
          - <string name="background_unused_app_pause">Android can pause this app and reset Bluetooth permission when it is unused. Check the unused app setting.</string>
          - <string name="background_unused_app_permissions">Android can reset Bluetooth permission when this app is unused. Check the unused app setting.</string>
          - <string name="allow_background_bluetooth">Allow Nearby Devices</string>
          - "<string name=\"battery_settings\">App settings (battery, permissions)</string>"
      - directory:
        - /home/user/xyan/XY.Archiv/hrvapp/src/main/java/xy/hrvapp/coospo
        matches:
        - path: CoospoRawArchive.java
          matches:
          - "void sync() throws IOException {"
          - output.flush();
          - file.getFD().sync();
          - sync();
        - path: CoospoRawWriter.java
          matches:
          - import java.util.concurrent.ScheduledThreadPoolExecutor;
          - "private static final ScheduledThreadPoolExecutor IO = new ScheduledThreadPoolExecutor(1, task -> new Thread(task, \"coospo-archive\"));"
          - "pendingSync = IO.schedule(this::sync, SYNC_SECONDS, TimeUnit.SECONDS);"
          - "private void sync() {"
          - archive.sync();
```
/answer b81e-16-15 allow
Result Stats: id=dab1a35f-597c-44cf-a928-05ab34e0c4d5, total: 73780, in: 24, out: 17148, reason: 66, read: 372446, write: 56608, start: 1797789341957, end: 1797789375161, time: 33071, total: 133650, control: 133, recv: 961
ReasoningToken: 66
Ich habe nichts geändert. `runTests` lief durch (Lint ok, 29 Tests grün). Nicht prüfen konnte ich `minSdk` und `targetSdk`, weil ich keine Build-Datei mit diesen Werten gefunden habe. Aussagen zu bestimmten Android-Versionen sind deshalb bedingt.

Die beiden Pfade haben unterschiedliche Architekturen, daher bewerte ich sie getrennt:
- **Vordergrund (Coospo-HRV):** `CoospoCollectorService` ist ein Foreground Service mit BLE-GATT.
- **Hintergrund (Xiaomi):** `HourlyCollectionService` ist ein JobScheduler-Job mit klassischem RFCOMM/SPP-Socket, kein GATT.

## Vordergrund: Coospo HRV

| Hinweis | Status | Befund |
|---|---|---|
| 1. Foreground Service, Typ `connectedDevice`, Permission | erfüllt | Das Manifest hat `connectedDevice\|location` und `FOREGROUND_SERVICE_CONNECTED_DEVICE`. Der Start läuft über `startForegroundService()` und `startForeground()` mit dem Typ. |
| 2. Permissions | erfüllt | Die Maximalversionen (`maxSdkVersion=30`), `BLUETOOTH_SCAN` mit `neverForLocation`, `BLUETOOTH_CONNECT` und `POST_NOTIFICATIONS` entsprechen dem Hinweis. Die BT-Permissions werden vor dem Start geprüft: in der UI, in `resumeAfterBoot` und in `onStartCommand`. |
| 3. Scan einmal, MAC speichern, `autoConnect=true` | **nicht erfüllt** | `connectGatt(..., false, ...)` und ein neuer Scan nach jedem Abbruch (15 s, Name `H9Z 40647`). Es gibt keine gespeicherte MAC. |
| 3. Notifications per CCCD statt Polling | erfüllt | `setCharacteristicNotification` plus CCCD-Write. |
| 3. Serielle GATT-Queue | praktisch erfüllt | Die Stage-Maschine führt nur einen Vorgang gleichzeitig aus. Eine Queue wird erst nötig, wenn weitere Operationen dazukommen. |
| 3. Disconnect: `close()` und Neuverbindung mit Backoff | erfüllt | `finish()` ruft `gatt.close()` auf, `retryAfter` nutzt Backoff von 5 s bis 5 min. |
| 4. CompanionDeviceManager | nicht vorhanden | Siehe Verbesserungen. |
| 5. `START_STICKY`, Zustand persistieren, Boot-Receiver | weitgehend erfüllt | Die Prefs-Flag `enabled`, `CollectionBootReceiver` und `resumeAfterBoot` sind vorhanden. Der Resume gilt nur ab API 31 und ist abgesichert (`try/catch` auf `IllegalStateException` und `SecurityException`). |
| 5. Akku-Optimierung | **teilweise** | `BackgroundChecks` warnt bei Restricted, Standby-Bucket, Battery Saver und Auto-Revoke. Es gibt aber keinen Deep-Link zur Akku-Ausnahme (`ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) und keine Herstellerhinweise. Der Button `battery_settings` öffnet nur die App-Details. |
| 6. Daten sofort persistieren | erfüllt | `CoospoRawWriter` schreibt über einen eigenen IO-Thread und synchronisiert per `fsync` alle `SYNC_SECONDS`. |
| 7. Stromsparen | teilweise | Es gibt keinen Dauerscan, nur 15-s-Fenster mit Namensfilter. Der Modus ist `SCAN_MODE_BALANCED` statt `LOW_POWER`. |

### Fehler und Verbesserungen im Vordergrund

1. **Fehlendes `startForeground()` auf Frühausstiegen** (Muss).
   - In `onStartCommand` gibt es Pfade mit `endCollection`/`stopSelfResult` und `START_NOT_STICKY`, bevor `startForeground()` aufgerufen wird. Das betrifft fehlende Permissions und `enabled=false` ohne `ACTION_START`.
   - Wurde der Dienst per `startForegroundService()` gestartet, endet das nach etwa 5 s mit `ForegroundServiceDidNotStartInTimeException`.
   - Die UI und `resumeAfterBoot` prüfen vorher, aber Race-Fenster bleiben, zum Beispiel wenn der Nutzer die Permission entzieht.
   - Fix: bei jedem `startForegroundService`-Aufruf zuerst `startForeground()` mit der Notification und danach die Prüfungen. Bei Misserfolg danach `stopForeground` und `stopSelf`.

2. **Reconnect über Scan, `autoConnect=false` und `Handler.postDelayed`** (Soll).
   - `Handler` basiert auf `uptimeMillis` und tickt im Deep Sleep nicht. Bei ausgeschaltetem Display kann der Retry nach 5 s bis 5 min deutlich später laufen. Das kann Datenlücken bei HRV verursachen.
   - Besser: nach dem ersten Scan die MAC speichern und `connectGatt(autoConnect=true)` bzw. `gatt.connect()` verwenden. Der Controller verbindet dann ohne Scan und ohne App-Timer neu.
   - Der Scan mit Namensfilter bleibt als Fallback, wenn die gespeicherte Verbindung nach einem Timeout nicht zustande kommt.
   - Alternativ ein kurzer `PARTIAL_WAKELOCK` nur während Scan und Connect. Das ist die schlechtere Lösung.

3. **`ENABLED` wird bei vorübergehendem Startfehler gelöscht** (Soll).
   - Schlägt `startForeground` mit `IllegalStateException` fehl, etwa wegen `ForegroundServiceStartNotAllowedException` bei einem Neustart nach Kill oder Boot, ruft der Code `endCollection` auf. Das setzt `ENABLED=false`.
   - Der Nutzerwunsch geht dadurch dauerhaft verloren.
   - Besser: das Flag bei diesem Fehler behalten und beim nächsten UI-Start oder per Job wieder aufnehmen.

4. **Überflüssige Permission `FOREGROUND_SERVICE_LOCATION`** (Soll).
   - Der Typ `location` wird nur auf API 29–30 übergeben, und dort existiert die Permission nicht. Auf API 34+ ist sie ungenutzt.
   - Das erzeugt unnötigen Aufwand bei der Play-Deklaration. Entfernen und den Manifest-Typ `location` prüfen. Sie entfällt ganz, wenn `minSdk` ≥ 31 ist.

5. **Hinweis zur Boot-Einschränkung** (Info).
   - Nach meinem Kenntnisstand listet Android 15 für Starts aus `BOOT_COMPLETED` `dataSync`, `camera`, `mediaPlayback`, `phoneCall`, `mediaProjection` und `microphone`. `connectedDevice` steht dort nicht, anders als im Hinweis. Das sollte man gegen die aktuelle Doku prüfen.
   - Der Code fängt Fehler ohnehin ab. Er verhält sich dann so wie unter Punkt 3 beschrieben.

6. **Optional:**
   - `CompanionDeviceManager` mit `startObservingDevicePresence()` für Android 12+/13+. Das System weckt die App dann, wenn der Gurt in Reichweite kommt. Das ersetzt das Retry-Polling und passt gut zum Brustgurt.
   - `gatt.disconnect()` vor `close()` beim manuellen Stopp, damit die Verbindung sauber beendet wird.
   - `SCAN_MODE_LOW_POWER` für die Wiederholungsscans.

## Hintergrund: Xiaomi-Sync

Der Hinweis nennt `WorkManager`, hier wird `JobScheduler` benutzt. WorkManager sitzt auf JobScheduler auf. Das Projekt hat keine AndroidX-Abhängigkeit, daher ist JobScheduler eine konsistente Wahl. Die meisten Punkte treffen auf JobScheduler genauso zu.

| Hinweis (Stündlicher Job) | Status | Befund |
|---|---|---|
| Periodisch, 1 h, Flex | erfüllt | `setPeriodic(1h, 5min)` und `setPersisted(true)` mit `RECEIVE_BOOT_COMPLETED`. |
| Zeitlimit rund 10 min | erfüllt | Der RFCOMM-Connect hat 20 s Timeout, `onStopJob` und `onDestroy` setzen die `CancellationSignal`, schließen den Socket und unterbrechen den Thread. `STOP_REASON_TIMEOUT` und `QUOTA` werden unterschieden. |
| Kein Foreground Service aus dem Job | erfüllt | Der Job startet keinen FGS. Ein `setForeground` gibt es bei JobScheduler nicht, und das ist hier auch nicht nötig. |
| Kein AlarmManager, kein Hintergrund-Service mit Timern | erfüllt | Weder `SCHEDULE_EXACT_ALARM` noch Handler-Timer werden benutzt. |
| Gerät puffert selbst, stündliches Auslesen ideal | erfüllt | Das Band ist ein Logger. `ActivityArchive` speichert pro Datei und meldet bei Teilfehlern `filesSaved`. |
| Permissions | erfüllt | Es wird nur `BLUETOOTH_CONNECT` benötigt, weil direkt über die gespeicherte MAC per `getRemoteDevice` verbunden wird, ohne Scan. Der Job prüft sie und meldet fehlende Rechte sichtbar. |
| Boot, Update | erfüllt | Der persistierte Job überlebt den Reboot. Bei `BOOT_COMPLETED` und `MY_PACKAGE_REPLACED` wird, wenn nötig, neu geplant, mit einem Zusatzjob für den Nachlauf. |
| Akku, Standby, OEM | **teilweise** | Das ist dieselbe Lücke wie im Vordergrund. Der Job ist im Standby-Bucket `RARE` oder `RESTRICTED` stark gedrosselt. Die UI warnt, `hourly_delayed` greift nach 2 h, es gibt aber keinen Weg zur Akku-Ausnahme. |

### Verbesserungen im Hintergrund

1. **Akku-Ausnahme und OEM-Hinweise fehlen** (Soll). Für einen stündlichen Job ist das der größte Hebel. Ein optionaler Button für `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` (mit Blick auf die Play-Richtlinien) bzw. `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` sowie ein kurzer Hinweis auf Autostart bei Xiaomi, Huawei, Samsung und OnePlus würden helfen. `isIgnoringBatteryOptimizations` sollte in `BackgroundChecks` auftauchen.
2. **Boot-Nachlauf** (Info). Der `BOOT_JOB` startet mit 1 s Latenz, wenn Bluetooth oft noch nicht bereit ist. Das endet dann als sichtbarer Fehlversuch. Besser: eine Latenz von einigen Minuten, oder `JobInfo.setRequiredNetworkType` weglassen und nur bei BT-Bereitschaft laufen lassen.
3. **Keine Wiederholung bei Fehlschlag** (Info). `jobFinished(params, false)` bedeutet kein Backoff-Retry. Die nächste Ausführung kommt erst mit dem nächsten Periodenfenster. Weil das Band puffert, entsteht kein Datenverlust, nur Verzögerung. Zu beachten ist, dass der Puffer des Bands begrenzt ist. Ein Retry mit `true` plus Backoff bei Verbindungsfehlern wäre vertretbar.
4. **Xiaomi-Zeitfenster bei Reichweite** (Info). Ist das Band nicht in Reichweite, läuft der Job in den 20-s-Timeout und verbraucht ein Ausführungskontingent. Das ist unkritisch, solange der Fehler sichtbar bleibt.

## Zusammenfassung

- **Muss:** `startForeground()` auf allen Startpfaden von `CoospoCollectorService` (Crash-Risiko).
- **Soll:**
  - Coospo-Reconnect über gespeicherte MAC und `autoConnect=true` statt Handler-Retry.
  - `ENABLED` nicht bei vorübergehenden Startfehlern löschen.
  - Akku-Ausnahme und OEM-Hinweise für beide Pfade.
  - `FOREGROUND_SERVICE_LOCATION` entfernen.
- **Kann:** `CompanionDeviceManager` für den Gurt, `LOW_POWER`-Scan, ein längerer Boot-Nachlauf-Delay.

Soll ich Punkt 1 und 3 (die Service-Korrekturen) umsetzen?
