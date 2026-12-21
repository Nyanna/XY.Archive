package xy.hrvapp.xiaomi;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Looper;
import android.util.Log;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import xy.hrvapp.xiaomi.XiaomiFetchException.Phase;
import android.os.CancellationSignal;
import android.content.pm.ApplicationInfo;
import java.time.LocalDate;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.charset.StandardCharsets;

public final class XiaomiBand9Connector {
  private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
  private final Context context;
  private final XiaomiDiagnosticLog diagnostics;

  public XiaomiBand9Connector(Context context) {
    this.context = context.getApplicationContext();
    diagnostics = new XiaomiDiagnosticLog(this.context.getNoBackupFilesDir().toPath().resolve("diagnostics"));
  }

  public record FetchResult(int available, int saved, int skipped) {
  }

  public void importConfiguration(InputStream input) throws IOException {
    try (var config = XiaomiBand9Config.read(input)) {
      if (!preferences().edit().putString("address", config.address).putString("authkey", config.keyAsHex()).commit())
        throw new IOException("Could not save Xiaomi configuration");
    }
  }

  public void recordPermissionDenied() {
    diagnostics.session().accept("Collection blocked phase=BLUETOOTH_PERMISSION saved=0");
  }

  public FetchResult fetchConfigured() throws XiaomiFetchException {
    return fetchConfigured(null);
  }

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

  private static void recordFailure(Consumer<String> trace, String phase, int saved, boolean timedOut, Throwable cause) {
    var stack = cause.getStackTrace();
    String location = stack.length > 0 ? " at " + stack[0] : "";
    trace.accept("Collection failed phase=" + phase + " saved=" + saved + " timeout=" + timedOut + " cause=" + cause.getClass().getSimpleName() + location);
  }

  private SharedPreferences preferences() {
    return context.getSharedPreferences("xiaomi-band-9", Context.MODE_PRIVATE);
  }

  private synchronized FetchResult fetch(String address, byte[] authKey, Consumer<String> trace, CancellationSignal cancellation) throws XiaomiFetchException {
    if (Looper.getMainLooper().isCurrentThread())
      throw new IllegalStateException("Run Xiaomi data collection on a worker thread");
    if (authKey == null || authKey.length != 16)
      throw new IllegalArgumentException("Expected a 16-byte Xiaomi authentication key");
    String deviceAddress = canonicalAddress(address);
    Phase phase = Phase.BLUETOOTH_UNAVAILABLE;
    var progress = new ActivityArchive.Progress();
    byte[] key = authKey.clone();
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
        throw new SecurityException("BLUETOOTH_CONNECT permission is required");
      BluetoothManager manager = context.getSystemService(BluetoothManager.class);
      BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
      if (adapter == null || !adapter.isEnabled())
        throw new IOException("Bluetooth is unavailable or disabled");
      LocalDate probeDate = takeTransferProbeDate();
      phase = Phase.FILE_STORAGE;
      Path directory = rawDirectory(deviceAddress);
      var archive = new ActivityArchive(directory);
      if (probeDate == null)
        ActivityArchiveRepair.run(directory, trace);
      Instant now = Instant.now();
      for (int reconnects = 0; ; reconnects++) {
        if (cancellation != null)
          cancellation.throwIfCanceled();
        try {
          return fetchSession(adapter, deviceAddress, key, trace, cancellation, archive, progress, now, probeDate);
        } catch (XiaomiFetchException e) {
          if (probeDate != null || e.phase() != Phase.FILE_TRANSFER || !e.timedOut() || reconnects >= 2)
            throw e;
          trace.accept("RFCOMM reconnecting after file transfer timeout attempt=" + (reconnects + 1));
        }
      }
    } catch (XiaomiFetchException e) {
      throw e;
    } catch (SecurityException e) {
      throw new XiaomiFetchException(phase == Phase.FILE_STORAGE ? phase : Phase.BLUETOOTH_PERMISSION, progress.savedCount(), e);
    } catch (IOException e) {
      throw new XiaomiFetchException(phase, progress.savedCount(), e);
    } finally {
      Arrays.fill(key, (byte) 0);
    }
  }

  private FetchResult fetchSession(BluetoothAdapter adapter, String address, byte[] key, Consumer<String> trace, CancellationSignal cancellation, ActivityArchive archive, ActivityArchive.Progress progress, Instant now, LocalDate probeDate) throws XiaomiFetchException {
    Phase phase = Phase.RFCOMM_CONNECT;
    trace.accept("RFCOMM connecting");
    try (BluetoothSocket socket = adapter.getRemoteDevice(address).createRfcommSocketToServiceRecord(SPP)) {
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
        trace.accept("Authenticated; listing activity files");
        if (probeDate != null) {
          phase = Phase.FILE_LIST;
          var target = ActivityArchive.findSleep(session, probeDate, trace);
          if (target == null) {
            trace.accept("Transfer probe no supported sleep offer date=" + probeDate);
            return new FetchResult(0, 0, 0);
          }
          phase = Phase.FILE_TRANSFER;
          byte[] data = session.fetch(target, trace);
          phase = Phase.FILE_INTEGRITY;
          var received = ActivityFile.verify(data);
          trace.accept("Transfer probe request=1 complete id-match=" + target.equals(received) + " archive-written=false");
          phase = Phase.RFCOMM_CLOSE;
          return new FetchResult(1, 0, 1);
        }
        var result = archive.fetch(session, now, progress, trace);
        phase = Phase.RFCOMM_CLOSE;
        return new FetchResult(result.available(), result.saved(), result.skipped());
      }
    } catch (XiaomiFetchException e) {
      throw e;
    } catch (SecurityException e) {
      Phase failure = phase == Phase.AUTHENTICATION ? Phase.BLUETOOTH_PERMISSION : phase;
      throw new XiaomiFetchException(failure, progress.savedCount(), e);
    } catch (IOException e) {
      throw new XiaomiFetchException(phase, progress.savedCount(), e);
    } finally {
      if (cancellation != null)
        cancellation.setOnCancelListener(null);
    }
  }

  private LocalDate takeTransferProbeDate() throws IOException {
    if ((context.getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) == 0)
      return null;
    Path trigger = context.getNoBackupFilesDir().toPath().resolve("xiaomi-transfer-probe-date");
    byte[] date;
    try {
      date = Files.readAllBytes(trigger);
    } catch (NoSuchFileException ignored) {
      return null;
    }
    Files.delete(trigger);
    if (date.length != 10)
      throw new IOException("Invalid Xiaomi transfer probe date");
    try {
      return LocalDate.parse(new String(date, StandardCharsets.US_ASCII));
    } catch (java.time.format.DateTimeParseException e) {
      throw new IOException("Invalid Xiaomi transfer probe date");
    }
  }

  public Path rawDirectory(String address) {
    return context.getNoBackupFilesDir().toPath().resolve("xiaomi-band-9").resolve(canonicalAddress(address).replace(":", ""));
  }

  private static String canonicalAddress(String address) {
    if (address == null || !BluetoothAdapter.checkBluetoothAddress(address.toUpperCase(Locale.ROOT)))
      throw new IllegalArgumentException("Invalid Bluetooth device address");
    return address.toUpperCase(Locale.ROOT);
  }

  private static void closeQuietly(BluetoothSocket socket) {
    try {
      socket.close();
    } catch (IOException ignored) {
    }
  }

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
}
