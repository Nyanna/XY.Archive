package xy.hrvapp;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Button;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.io.IOException;
import java.text.DateFormat;
import java.util.Date;
import java.util.concurrent.Executors;
import xy.hrvapp.xiaomi.XiaomiBand9Connector;
import android.os.Build;
import java.util.ArrayList;

public final class MainActivity extends Activity {
  private static final int PICK_CONFIG = 1;
  private static final int CONNECT_PERMISSION = 2;
  private static final int BACKGROUND_BLUETOOTH_PERMISSION = 3;
  private Connection connection;
  private TextView status;
  private TextView hourlyStatus;
  private TextView hourlyResult;
  private TextView backgroundWarnings;
  private Button importButton;
  private Button connectButton;
  private Button bluetoothPermissionButton;
  private Switch hourlySwitch;
  private boolean resumed;
  private final SharedPreferences.OnSharedPreferenceChangeListener hourlyListener = (preferences, key) -> {
    refreshHourly();
  };

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_main);
    status = findViewById(R.id.collection_status);
    hourlyStatus = findViewById(R.id.hourly_status);
    hourlyResult = findViewById(R.id.hourly_result);
    backgroundWarnings = findViewById(R.id.background_warnings);
    importButton = findViewById(R.id.import_configuration);
    connectButton = findViewById(R.id.connect_band);
    bluetoothPermissionButton = findViewById(R.id.allow_background_bluetooth);
    hourlySwitch = findViewById(R.id.hourly_collection);
    connection = (Connection) getLastNonConfigurationInstance();
    if (connection == null)
      connection = new Connection(getApplicationContext());
    connection.onChange = this::refresh;
    importButton.setOnClickListener(v -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK_CONFIG));
    connectButton.setOnClickListener(v -> connect());
    bluetoothPermissionButton.setOnClickListener(v -> requestBluetoothPermission(BACKGROUND_BLUETOOTH_PERMISSION));
    hourlySwitch.setChecked(HourlyCollection.enabled(this));
    hourlySwitch.setOnCheckedChangeListener((button, checked) -> {
      HourlyCollection.setEnabled(this, checked);
      refreshHourly();
    });
    findViewById(R.id.battery_settings).setOnClickListener(v -> openAppSettings());
    refresh();
  }

  @Override
  protected void onResume() {
    super.onResume();
    resumed = true;
    HourlyCollection.preferences(this).registerOnSharedPreferenceChangeListener(hourlyListener);
    HourlyCollection.schedule(this, false);
    refresh();
  }

  @Override
  protected void onPause() {
    resumed = false;
    HourlyCollection.preferences(this).unregisterOnSharedPreferenceChangeListener(hourlyListener);
    super.onPause();
  }

  @Override
  public void onWindowFocusChanged(boolean hasFocus) {
    super.onWindowFocusChanged(hasFocus);
    if (hasFocus && resumed)
      refreshHourly();
  }

  @Override
  public Object onRetainNonConfigurationInstance() {
    return connection;
  }

  @Override
  protected void onDestroy() {
    connection.onChange = null;
    if (!isChangingConfigurations())
      connection.worker.shutdownNow();
    super.onDestroy();
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode == PICK_CONFIG && resultCode == RESULT_OK && data != null && data.getData() != null)
      connection.importConfiguration(data.getData());
  }

  @Override
  public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
    super.onRequestPermissionsResult(requestCode, permissions, results);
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

  private void refresh() {
    status.setText(connection.message);
    importButton.setEnabled(!connection.busy && !connection.requestingPermission);
    connectButton.setEnabled(!connection.busy && !connection.requestingPermission);
    refreshHourly();
    if (resumed && connection.connectOnResume) {
      connection.connectOnResume = false;
      connect();
    }
  }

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

  private void connect() {
    if (BackgroundChecks.hasBluetoothPermission(this))
      connection.fetch();
    else
      requestBluetoothPermission(CONNECT_PERMISSION);
  }

  private void requestBluetoothPermission(int requestCode) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
      return;
    connection.requestingPermission = true;
    connection.message = getString(R.string.bluetooth_permission_required);
    refresh();
    requestPermissions(new String[] { Manifest.permission.BLUETOOTH_CONNECT }, requestCode);
  }

  private void openAppSettings() {
    try {
      startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
    } catch (ActivityNotFoundException e) {
      Toast.makeText(this, R.string.app_settings_unavailable, Toast.LENGTH_SHORT).show();
    }
  }

  private static final class Connection {
    private final Context app;
    private final XiaomiBand9Connector connector;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor();
    private Runnable onChange;
    private boolean connectOnResume;
    private boolean busy;
    private boolean requestingPermission;
    private String message;

    Connection(Context app) {
      this.app = app;
      connector = new XiaomiBand9Connector(app);
      message = app.getString(R.string.ready_to_connect);
    }

    void importConfiguration(Uri uri) {
      start(R.string.importing_configuration);
      worker.execute(() -> {
        try (var input = app.getContentResolver().openInputStream(uri)) {
          connector.importConfiguration(input);
          main.post(() -> {
            HourlyCollection.schedule(app, false);
            complete(app.getString(R.string.ready_to_connect));
          });
        } catch (IOException | RuntimeException e) {
          main.post(() -> complete(app.getString(R.string.configuration_import_failed)));
        }
      });
    }

    void fetch() {
      start(R.string.connecting_band);
      var attempt = CollectionWork.SHARED.startManual(() -> CollectionWork.fetch(app, connector, null));
      if (attempt == null) {
        complete(app.getString(R.string.collection_busy));
        return;
      }
      attempt.result().thenAccept(result -> main.post(() -> complete(result)));
    }

    private void start(int status) {
      busy = true;
      message = app.getString(status);
      notifyActivity();
    }

    private void complete(String status) {
      busy = false;
      message = status;
      notifyActivity();
    }

    private void notifyActivity() {
      if (onChange != null)
        onChange.run();
    }
  }
}
