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
import android.view.View;
import xy.hrvapp.coospo.CoospoH9zConnector;
import xy.hrvapp.coospo.HeartRateMeasurement;
import android.text.TextUtils;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.os.IBinder;
import xy.hrvapp.coospo.CoospoCollectorService;
import java.util.Collections;
import xy.hrvapp.upload.B2UploadWorker;

public final class MainActivity extends Activity {
  private static final int PICK_CONFIG = 1;
  private static final int CONNECT_PERMISSION = 2;
  private static final int BACKGROUND_BLUETOOTH_PERMISSION = 3;
  private static final int COOSPO_PERMISSION = 4;
  private static final String COOSPO_AUTO_PERMISSION_REQUESTED = "coospo_auto_permission_requested";
  private static final String ACTIONS_SETTINGS_EXPANDED = "actions_settings_expanded";
  private boolean coospoPermissionRequestInFlight;
  private CoospoCollectorService.LocalBinder coospo;
  private boolean coospoBound;
  private boolean coospoRunning;
  private Button coospoButton;
  private Button coospoDisablePendingButton;
  private TextView coospoStatus;
  private TextView coospoReading;
  private boolean coospoConnectOnResume;
  private Connection connection;
  private TextView status;
  private TextView hourlyStatus;
  private TextView hourlyResult;
  private TextView hourlyWarnings;
  private TextView backgroundWarnings;
  private Button batteryOptimizationButton;
  private Button importButton;
  private Button connectButton;
  private Button bluetoothPermissionButton;
  private Switch hourlySwitch;
  private boolean resumed;
  private final SharedPreferences.OnSharedPreferenceChangeListener hourlyListener = (preferences, key) -> {
    refreshHourly();
  };
  private final CoospoCollectorService.Observer coospoObserver = new CoospoCollectorService.Observer() {

    @Override
    public void onState(boolean running, int status, boolean retrying) {
      showCoospoState(running, status, retrying);
    }

    @Override
    public void onMeasurement(HeartRateMeasurement measurement) {
      showCoospoMeasurement(measurement);
    }
  };
  private final ServiceConnection coospoConnection = new ServiceConnection() {

    @Override
    public void onServiceConnected(ComponentName name, IBinder service) {
      coospo = (CoospoCollectorService.LocalBinder) service;
      coospo.observe(coospoObserver);
    }

    @Override
    public void onServiceDisconnected(ComponentName name) {
      coospo = null;
      showCoospoState(false, R.string.coospo_start_failed, false);
    }
  };

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    ParquetExportService.schedule(this);
    if (savedInstanceState == null)
      B2UploadWorker.enqueue(this);
    CoospoCollectorService.enableOnFirstLaunch(this);
    setContentView(R.layout.activity_main);
    Button actionsSettingsToggle = findViewById(R.id.actions_settings_toggle);
    View actionsSettingsContent = findViewById(R.id.actions_settings_content);
    actionsSettingsToggle.setOnClickListener(v -> setActionsSettingsExpanded(actionsSettingsContent.getVisibility() != View.VISIBLE));
    setActionsSettingsExpanded(savedInstanceState != null && savedInstanceState.getBoolean(ACTIONS_SETTINGS_EXPANDED));
    coospoButton = findViewById(R.id.coospo_connect);
    coospoStatus = findViewById(R.id.coospo_status);
    coospoReading = findViewById(R.id.coospo_reading);
    coospoButton.setEnabled(false);
    coospoButton.setOnClickListener(v -> toggleCoospo());
    coospoDisablePendingButton = findViewById(R.id.coospo_disable_pending);
    coospoDisablePendingButton.setOnClickListener(v -> {
      if (coospo != null)
        coospo.stopCollection();
    });
    status = findViewById(R.id.collection_status);
    hourlyStatus = findViewById(R.id.hourly_status);
    hourlyResult = findViewById(R.id.hourly_result);
    hourlyWarnings = findViewById(R.id.hourly_warnings);
    backgroundWarnings = findViewById(R.id.background_warnings);
    batteryOptimizationButton = findViewById(R.id.battery_optimization_settings);
    batteryOptimizationButton.setOnClickListener(v -> openBatteryOptimizationSettings());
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
  protected void onSaveInstanceState(Bundle outState) {
    super.onSaveInstanceState(outState);
    outState.putBoolean(ACTIONS_SETTINGS_EXPANDED, findViewById(R.id.actions_settings_content).getVisibility() == View.VISIBLE);
  }

  private void setActionsSettingsExpanded(boolean expanded) {
    findViewById(R.id.actions_settings_content).setVisibility(expanded ? View.VISIBLE : View.GONE);
    Button toggle = findViewById(R.id.actions_settings_toggle);
    toggle.setText(expanded ? R.string.hide_actions_settings : R.string.show_actions_settings);
  }

  @Override
  protected void onStart() {
    super.onStart();
    coospoBound = bindService(new Intent(this, CoospoCollectorService.class), coospoConnection, BIND_AUTO_CREATE);
    if (!coospoBound)
      showCoospoState(false, R.string.coospo_start_failed, false);
  }

  @Override
  protected void onResume() {
    super.onResume();
    resumed = true;
    resumeCoospo();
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
  protected void onStop() {
    if (coospo != null) {
      coospo.clearObserver(coospoObserver);
      coospo = null;
    }
    if (coospoBound) {
      unbindService(coospoConnection);
      coospoBound = false;
    }
    coospoRunning = false;
    coospoButton.setEnabled(false);
    coospoDisablePendingButton.setVisibility(View.GONE);
    super.onStop();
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
    if (requestCode == COOSPO_PERMISSION) {
      coospoPermissionRequestInFlight = false;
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
    boolean hasPermission = BackgroundChecks.hasBluetoothPermission(this);
    boolean scheduled = enabled && HourlyCollection.isScheduled(this);
    hourlyStatus.setText(!enabled ? R.string.hourly_disabled : scheduled ? R.string.hourly_scheduled : R.string.hourly_schedule_failed);
    bluetoothPermissionButton.setVisibility(enabled && !hasPermission ? Button.VISIBLE : Button.GONE);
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
    if (enabled) {
      if (!hasPermission)
        warnings.add(getString(R.string.hourly_needs_permission));
      if (scheduled && snapshot.delayed(System.currentTimeMillis()))
        warnings.add(getString(R.string.hourly_delayed));
    }
    hourlyWarnings.setText(String.join("\n", warnings));
    hourlyWarnings.setVisibility(warnings.isEmpty() ? View.GONE : View.VISIBLE);
    refreshBackgroundChecks();
  }

  private void resumeCoospo() {
    if (coospoPermissionRequestInFlight)
      return;
    if (coospoConnectOnResume) {
      coospoConnectOnResume = false;
      startCoospo();
    } else if (!coospoRunning && CoospoCollectorService.enabled(this))
      if (CoospoH9zConnector.hasPermissions(this))
        startCoospo();
      else {
        SharedPreferences uiPreferences = getPreferences(MODE_PRIVATE);
        if (!uiPreferences.getBoolean(COOSPO_AUTO_PERMISSION_REQUESTED, false)) {
          uiPreferences.edit().putBoolean(COOSPO_AUTO_PERMISSION_REQUESTED, true).apply();
          requestCoospoStart(false);
        }
      }
  }

  private void toggleCoospo() {
    if (coospoRunning) {
      if (coospo != null)
        coospo.stopCollection();
      return;
    }
    requestCoospoStart(true);
  }

  private void requestCoospoStart(boolean requestNotifications) {
    if (coospoPermissionRequestInFlight)
      return;
    ArrayList<String> permissions = new ArrayList<>();
    for (String required : CoospoH9zConnector.requiredPermissions()) {
      if (checkSelfPermission(required) != PackageManager.PERMISSION_GRANTED)
        permissions.add(required);
    }
    SharedPreferences uiPreferences = getPreferences(MODE_PRIVATE);
    if (requestNotifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED && !uiPreferences.getBoolean("coospo_notification_requested", false)) {
      uiPreferences.edit().putBoolean("coospo_notification_requested", true).apply();
      permissions.add(Manifest.permission.POST_NOTIFICATIONS);
    }
    if (permissions.isEmpty())
      startCoospo();
    else {
      coospoPermissionRequestInFlight = true;
      requestPermissions(permissions.toArray(new String[0]), COOSPO_PERMISSION);
    }
  }

  private void startCoospo() {
    if (CoospoCollectorService.start(this)) {
      coospoButton.setEnabled(false);
      coospoStatus.setText(R.string.coospo_starting);
      coospoDisablePendingButton.setVisibility(View.GONE);
      refreshBackgroundChecks();
    } else
      showCoospoState(false, R.string.coospo_start_failed, false);
  }

  private void showCoospoState(boolean running, int message, boolean retrying) {
    coospoRunning = running;
    boolean pending = !running && CoospoCollectorService.enabled(this);
    if (pending && !CoospoH9zConnector.hasPermissions(this))
      message = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? R.string.coospo_permission_required : R.string.coospo_location_required;
    coospoDisablePendingButton.setVisibility(pending && coospo != null ? View.VISIBLE : View.GONE);
    refreshBackgroundChecks();
    coospoStatus.setText(retrying ? getString(R.string.coospo_retrying, getString(message)) : getString(message));
    coospoButton.setText(running ? R.string.coospo_stop : pending ? R.string.coospo_retry_start : R.string.coospo_start);
    coospoButton.setEnabled(coospo != null);
    coospoReading.setText("");
    coospoReading.setVisibility(View.GONE);
  }

  private void showCoospoMeasurement(HeartRateMeasurement sample) {
    String intervals = sample.rrIntervalsMillis().isEmpty() ? getString(R.string.coospo_no_rr) : getString(R.string.coospo_rr_values, TextUtils.join(", ", sample.rrIntervalsMillis()));
    coospoReading.setText(getString(R.string.coospo_reading, sample.beatsPerMinute(), intervals));
    coospoReading.setVisibility(View.VISIBLE);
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

  private void refreshBackgroundChecks() {
    boolean collecting = CoospoCollectorService.enabled(this) || HourlyCollection.enabled(this);
    var warnings = collecting ? BackgroundChecks.warnings(this) : Collections.<String>emptyList();
    backgroundWarnings.setText(String.join("\n", warnings));
    backgroundWarnings.setVisibility(warnings.isEmpty() ? View.GONE : View.VISIBLE);
    batteryOptimizationButton.setVisibility(collecting && !BackgroundChecks.isIgnoringBatteryOptimizations(this) ? View.VISIBLE : View.GONE);
    findViewById(R.id.background_oem_hint).setVisibility(collecting ? View.VISIBLE : View.GONE);
  }

  private void openBatteryOptimizationSettings() {
    try {
      startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    } catch (ActivityNotFoundException | SecurityException e) {
      openAppSettings();
    }
  }

  private void openAppSettings() {
    try {
      startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
    } catch (ActivityNotFoundException | SecurityException e) {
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
