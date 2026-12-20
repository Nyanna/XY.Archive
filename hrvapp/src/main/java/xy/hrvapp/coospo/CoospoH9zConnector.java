package xy.hrvapp.coospo;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanFilter;
import android.bluetooth.le.ScanRecord;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.util.Collections;
import java.util.UUID;
import java.util.function.Consumer;
import android.content.SharedPreferences;

/**
 * Start and stop on the main thread; listeners are called on that thread.
 */
@SuppressLint("MissingPermission")
public final class CoospoH9zConnector {
  public static final String DEVICE_NAME = "H9Z 40647";
  private static final UUID HEART_RATE_SERVICE = UUID.fromString("0000180d-0000-1000-8000-00805f9b34fb");
  private static final UUID HEART_RATE_MEASUREMENT = UUID.fromString("00002a37-0000-1000-8000-00805f9b34fb");
  private static final UUID CLIENT_CONFIGURATION = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
  private static final String DEVICE_ADDRESS = "device_address";
  private static final long SCAN_TIMEOUT_MS = 15_000;
  private static final long AUTO_CONNECT_TIMEOUT_MS = 120_000;
  private static final long SETUP_TIMEOUT_MS = 20_000;
  private static final long STREAM_TIMEOUT_MS = 60_000;

  public enum State {

    IDLE,
    SCANNING,
    WAITING_FOR_DEVICE,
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

  private enum Stage {

    SCANNING, CONNECTING, DISCOVERING, SUBSCRIBING, STREAMING
  }

  interface RawListener {

    void accept(long timestampMillis, byte[] value);
  }
  private final Context context;
  private final SharedPreferences preferences;
  private final Handler main = new Handler(Looper.getMainLooper());
  private final Consumer<State> onState;
  private final RawListener onMeasurement;
  private Session active;

  CoospoH9zConnector(Context context, SharedPreferences preferences, Consumer<State> onState, RawListener onMeasurement) {
    this.context = context.getApplicationContext();
    this.preferences = preferences;
    this.onState = onState;
    this.onMeasurement = onMeasurement;
  }

  public static String[] requiredPermissions() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
      return new String[] { Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT };
    return new String[] { Manifest.permission.ACCESS_FINE_LOCATION };
  }

  public static boolean hasPermissions(Context context) {
    for (String permission : requiredPermissions()) {
      if (context.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED)
        return false;
    }
    return true;
  }

  public boolean isActive() {
    return active != null;
  }

  public void start() {
    start(false);
  }

  private void start(boolean scanOnly) {
    if (isActive())
      return;
    if (!hasPermissions(context)) {
      finish(State.PERMISSION_REQUIRED);
      return;
    }
    try {
      BluetoothManager manager = context.getSystemService(BluetoothManager.class);
      BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
      if (adapter == null || !adapter.isEnabled()) {
        finish(State.BLUETOOTH_UNAVAILABLE);
        return;
      }
      String address = scanOnly ? null : preferences.getString(DEVICE_ADDRESS, null);
      if (BluetoothAdapter.checkBluetoothAddress(address)) {
        active = new Session(null);
        active.connect(adapter.getRemoteDevice(address), true);
        return;
      }
      BluetoothLeScanner scanner = adapter.getBluetoothLeScanner();
      if (scanner == null) {
        finish(State.BLUETOOTH_UNAVAILABLE);
        return;
      }
      Session session = new Session(scanner);
      active = session;
      scanner.startScan(Collections.singletonList(new ScanFilter.Builder().setDeviceName(DEVICE_NAME).build()), new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_POWER).build(), session.scanCallback);
      main.postDelayed(session.timeout, SCAN_TIMEOUT_MS);
      onState.accept(State.SCANNING);
    } catch (SecurityException e) {
      finish(State.PERMISSION_REQUIRED);
    } catch (IllegalStateException e) {
      finish(State.BLUETOOTH_UNAVAILABLE);
    }
  }

  public void stop() {
    if (isActive())
      finish(State.IDLE);
  }

  private void finish(State state) {
    Session session = active;
    active = null;
    if (session != null) {
      main.removeCallbacks(session.timeout);
      session.stopScan();
      if (session.gatt != null) {
        if (state == State.IDLE)
          try {
            session.gatt.disconnect();
          } catch (SecurityException ignored) {
          }
        try {
          session.gatt.close();
        } catch (SecurityException ignored) {
        }
      }
      if (session.autoConnect && (state == State.CONNECTION_FAILED || state == State.SETUP_TIMEOUT || state == State.PROFILE_UNAVAILABLE || state == State.STREAM_TIMEOUT)) {
        start(true);
        return;
      }
    }
    onState.accept(state);
  }

  private final class Session extends BluetoothGattCallback {
    private BluetoothLeScanner scanner;
    private BluetoothGatt gatt;
    private boolean autoConnect;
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
          main.post(() -> connect(result.getDevice(), false));
      }

      @Override
      public void onScanFailed(int errorCode) {
        main.post(() -> {
          if (active == Session.this && stage == Stage.SCANNING)
            finish(State.SCAN_FAILED);
        });
      }
    };

    Session(BluetoothLeScanner scanner) {
      this.scanner = scanner;
    }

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

    private void stopScan() {
      if (scanner == null)
        return;
      try {
        scanner.stopScan(scanCallback);
      } catch (IllegalStateException | SecurityException ignored) {
      }
      scanner = null;
    }

    private void connect(BluetoothDevice device, boolean autoConnect) {
      if (active != this || stage != Stage.SCANNING)
        return;
      this.autoConnect = autoConnect;
      stage = Stage.CONNECTING;
      main.removeCallbacks(timeout);
      stopScan();
      try {
        gatt = device.connectGatt(context, autoConnect, this, BluetoothDevice.TRANSPORT_LE);
        if (gatt == null) {
          finish(State.CONNECTION_FAILED);
          return;
        }
        main.postDelayed(timeout, autoConnect ? AUTO_CONNECT_TIMEOUT_MS : SETUP_TIMEOUT_MS);
        onState.accept(autoConnect ? State.WAITING_FOR_DEVICE : State.CONNECTING);
      } catch (SecurityException e) {
        finish(State.PERMISSION_REQUIRED);
      } catch (IllegalStateException e) {
        finish(State.BLUETOOTH_UNAVAILABLE);
      }
    }

    @Override
    public void onConnectionStateChange(BluetoothGatt source, int status, int newState) {
      main.post(() -> {
        if (!isCurrent(source))
          return;
        if (status != BluetoothGatt.GATT_SUCCESS || newState == BluetoothProfile.STATE_DISCONNECTED)
          finish(stage == Stage.STREAMING ? State.DISCONNECTED : State.CONNECTION_FAILED);
        else if (stage == Stage.CONNECTING && newState == BluetoothProfile.STATE_CONNECTED) {
          stage = Stage.DISCOVERING;
          if (autoConnect) {
            main.removeCallbacks(timeout);
            main.postDelayed(timeout, SETUP_TIMEOUT_MS);
            onState.accept(State.CONNECTING);
          }
          try {
            if (!gatt.discoverServices())
              finish(State.CONNECTION_FAILED);
          } catch (SecurityException e) {
            finish(State.PERMISSION_REQUIRED);
          }
        }
      });
    }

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

    @SuppressWarnings("deprecation")
    private boolean enableNotifications(BluetoothGattDescriptor configuration) {
      byte[] value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        return gatt.writeDescriptor(configuration, value) == BluetoothStatusCodes.SUCCESS;
      return configuration.setValue(value) && gatt.writeDescriptor(configuration);
    }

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
        if (!autoConnect)
          preferences.edit().putString(DEVICE_ADDRESS, source.getDevice().getAddress()).apply();
        lastMeasurementElapsed = SystemClock.elapsedRealtime();
        main.postDelayed(timeout, STREAM_TIMEOUT_MS);
        onState.accept(State.STREAMING);
      });
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onCharacteristicChanged(BluetoothGatt source, BluetoothGattCharacteristic characteristic) {
      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU)
        onCharacteristicChanged(source, characteristic, characteristic.getValue());
    }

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

    private boolean isCurrent(BluetoothGatt source) {
      return active == this && gatt == source;
    }

    private boolean isMeasurement(BluetoothGattCharacteristic characteristic) {
      return HEART_RATE_MEASUREMENT.equals(characteristic.getUuid()) && characteristic.getService() != null && HEART_RATE_SERVICE.equals(characteristic.getService().getUuid());
    }
  }
}
