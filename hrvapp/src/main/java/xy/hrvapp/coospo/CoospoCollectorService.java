package xy.hrvapp.coospo;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import java.io.File;
import xy.hrvapp.MainActivity;
import xy.hrvapp.R;
import java.util.function.Consumer;

public final class CoospoCollectorService extends Service {
  private static final String CHANNEL = "coospo_collection";
  private static final int NOTIFICATION_ID = 1909;
  private static final String ACTION_STOP = "xy.hrvapp.coospo.STOP";
  private static final String ENABLED = "enabled";
  private static final String ARCHIVE_FAILED = "archive_failed";
  private static final long INITIAL_RETRY_MS = 5_000;
  private static final long MAX_RETRY_MS = 300_000;

  public interface Observer {

    void onState(boolean running, int status, boolean retrying);

    void onMeasurement(HeartRateMeasurement measurement);
  }

  public final class LocalBinder extends Binder {

    public void observe(Observer observer) {
      CoospoCollectorService.this.observer = observer;
      observer.onState(writer != null, status, retrying);
    }

    public void clearObserver(Observer observer) {
      if (CoospoCollectorService.this.observer == observer)
        CoospoCollectorService.this.observer = null;
    }

    public void stopCollection() {
      endCollection(R.string.coospo_idle);
    }
  }
  private final Handler main = new Handler(Looper.getMainLooper());
  private final LocalBinder binder = new LocalBinder();
  private final Runnable retry = this::reconnect;
  private CoospoH9zConnector connector;
  private CoospoRawWriter writer;
  private Observer observer;
  private int status = R.string.coospo_idle;
  private int lastStartId;
  private int runGeneration;
  private boolean foreground;
  private boolean retrying;
  private long nextRetryMs = INITIAL_RETRY_MS;

  public static boolean start(Context context) {
    preferences(context).edit().putBoolean(ENABLED, true).apply();
    return requestStart(context);
  }

  public static void enableOnFirstLaunch(Context context) {
    SharedPreferences preferences = preferences(context);
    if (!preferences.contains(ENABLED))
      preferences.edit().putBoolean(ENABLED, true).apply();
  }

  public static boolean enabled(Context context) {
    return preferences(context).getBoolean(ENABLED, false);
  }

  public static void resumeAfterBoot(Context context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && enabled(context))
      requestStart(context);
  }

  private static boolean requestStart(Context context) {
    if (!CoospoH9zConnector.hasPermissions(context))
      return false;
    try {
      context.startForegroundService(new Intent(context, CoospoCollectorService.class));
      return true;
    } catch (IllegalStateException | SecurityException e) {
      Log.w("CoospoCollector", "Could not start background collection", e);
      return false;
    }
  }

  private static SharedPreferences preferences(Context context) {
    return context.getSharedPreferences(CHANNEL, MODE_PRIVATE);
  }

  @Override
  public void onCreate() {
    super.onCreate();
    if (preferences(this).getBoolean(ARCHIVE_FAILED, false))
      status = R.string.coospo_archive_failed;
    connector = new CoospoH9zConnector(this, preferences(this), this::onConnectionState, this::onRawMeasurement);
  }

  @Override
  public IBinder onBind(Intent intent) {
    return binder;
  }

  @Override
  public int onStartCommand(Intent intent, int flags, int startId) {
    lastStartId = startId;
    if (intent != null && ACTION_STOP.equals(intent.getAction())) {
      endCollection(R.string.coospo_idle);
      return START_NOT_STICKY;
    }
    if (!foreground && !enterForeground()) {
      stopCollection(CoospoH9zConnector.hasPermissions(this) ? R.string.coospo_start_failed : permissionMessage());
      return START_NOT_STICKY;
    }
    if (!enabled(this) || !CoospoH9zConnector.hasPermissions(this)) {
      stopCollection(enabled(this) ? permissionMessage() : R.string.coospo_idle);
      return START_NOT_STICKY;
    }
    if (writer != null)
      return START_STICKY;
    ++runGeneration;
    preferences(this).edit().remove(ARCHIVE_FAILED).apply();
    nextRetryMs = INITIAL_RETRY_MS;
    writer = new CoospoRawWriter(new File(getFilesDir(), CoospoRawArchive.RELATIVE_PATH), main, ready -> {
      if (writer == ready)
        connector.start();
    }, this::onArchiveError);
    publish(R.string.coospo_starting, false);
    return START_STICKY;
  }

  private boolean enterForeground() {
    NotificationManager manager = getSystemService(NotificationManager.class);
    manager.createNotificationChannel(new NotificationChannel(CHANNEL, getString(R.string.coospo_title), NotificationManager.IMPORTANCE_LOW));
    Notification notification = notification(R.string.coospo_starting);
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        int type = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE;
        // Legacy BLE scans need the location type on Android 10 and 11 only.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
          type |= ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION;
        startForeground(NOTIFICATION_ID, notification, type);
      } else
        startForeground(NOTIFICATION_ID, notification);
      foreground = true;
      return true;
    } catch (IllegalStateException | SecurityException e) {
      Log.w("CoospoCollector", "Could not enter foreground mode", e);
      return false;
    }
  }

  @Override
  public void onDestroy() {
    observer = null;
    closeCollection(null);
    super.onDestroy();
  }

  private void endCollection(int message) {
    preferences(this).edit().putBoolean(ENABLED, false).putBoolean(ARCHIVE_FAILED, message == R.string.coospo_archive_failed).apply();
    stopCollection(message);
  }

  private void stopCollection(int message) {
    int generation = ++runGeneration;
    int startId = lastStartId;
    closeCollection(saved -> {
      if (runGeneration == generation) {
        if (!saved) {
          preferences(this).edit().putBoolean(ENABLED, false).putBoolean(ARCHIVE_FAILED, true).apply();
          publish(R.string.coospo_archive_failed, false);
        }
        if (foreground) {
          stopForeground(STOP_FOREGROUND_REMOVE);
          foreground = false;
        }
        stopSelfResult(startId);
      }
    });
    publish(message, false);
  }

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

  private void onArchiveError(CoospoRawWriter failed) {
    if (writer == failed)
      endCollection(R.string.coospo_archive_failed);
  }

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

  private void onConnectionState(CoospoH9zConnector.State state) {
    if (writer == null)
      return;
    switch(state) {
      case IDLE ->
        {
        }
      case SCANNING ->
        publish(R.string.coospo_scanning, false);
      case WAITING_FOR_DEVICE ->
        publish(R.string.coospo_waiting_for_device, false);
      case CONNECTING ->
        publish(R.string.coospo_connecting, false);
      case STREAMING ->
        publish(R.string.coospo_streaming, false);
      case PERMISSION_REQUIRED ->
        stopCollection(permissionMessage());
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
      case DISCONNECTED, STREAM_TIMEOUT ->
        reconnect();
    }
  }

  private int permissionMessage() {
    return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? R.string.coospo_permission_required : R.string.coospo_location_required;
  }

  private void reconnect() {
    if (writer != null)
      connector.start();
  }

  private void retryAfter(int message) {
    main.postDelayed(retry, nextRetryMs);
    nextRetryMs = Math.min(nextRetryMs * 2, MAX_RETRY_MS);
    publish(message, true);
  }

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

  private Notification notification(int status) {
    int flags = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT;
    PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), flags);
    PendingIntent stop = PendingIntent.getService(this, 0, new Intent(this, CoospoCollectorService.class).setAction(ACTION_STOP), flags);
    return new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_coospo_notification).setContentTitle(getString(R.string.coospo_title)).setContentText(getString(status)).setContentIntent(open).setOnlyAlertOnce(true).setOngoing(true).addAction(new Notification.Action.Builder(null, getString(R.string.coospo_stop), stop).build()).build();
  }
}
