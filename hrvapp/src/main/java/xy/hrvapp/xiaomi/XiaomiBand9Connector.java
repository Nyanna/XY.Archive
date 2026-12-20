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

public final class XiaomiBand9Connector {
    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
    private final Context context;
    private final XiaomiDiagnosticLog diagnostics;

    public XiaomiBand9Connector(Context context) {
        this.context = context.getApplicationContext();
        diagnostics = new XiaomiDiagnosticLog(this.context.getNoBackupFilesDir().toPath().resolve("diagnostics"));
    }

    public record FetchResult(int available, int saved, int skipped) {}

    public boolean hasConfiguration() {
        var prefs = preferences();
        return prefs.contains("address") && prefs.contains("authkey");
    }

    public void importConfiguration(InputStream input) throws IOException {
        try (var config = XiaomiBand9Config.read(input)) {
            if (!preferences().edit().putString("address", config.address)
                    .putString("authkey", config.keyAsHex()).commit()) {
                throw new IOException("Could not save Xiaomi configuration");
            }
        }
    }

    public void recordPermissionDenied() {
        diagnostics.session().accept("Collection blocked phase=BLUETOOTH_PERMISSION saved=0");
    }

    public FetchResult fetchConfigured() throws XiaomiFetchException {
        var trace = diagnostics.session();
        trace.accept("Collection started");
        try {
            var values = preferences().getAll();
            String address = (String) values.get("address");
            String key = (String) values.get("authkey");
            try (var config = address == null || key == null
                    ? XiaomiBand9Config.defaults() : XiaomiBand9Config.fromValues(address, key)) {
                if (!config.isConfigured()) {
                    throw new IOException("No usable Xiaomi configuration");
                }
                var result = fetch(config.address, config.key, trace);
                trace.accept("Collection finished available=" + result.available()
                        + " saved=" + result.saved() + " skipped=" + result.skipped());
                return result;
            }
        } catch (IOException | ClassCastException e) {
            var failure = e instanceof XiaomiFetchException fetchFailure
                    ? fetchFailure : new XiaomiFetchException(Phase.CONFIGURATION, 0, e);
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
        trace.accept("Collection failed phase=" + phase + " saved=" + saved + " timeout=" + timedOut
                + " cause=" + cause.getClass().getSimpleName() + location);
    }

    private SharedPreferences preferences() {
        return context.getSharedPreferences("xiaomi-band-9", Context.MODE_PRIVATE);
    }

    private synchronized FetchResult fetch(String address, byte[] authKey, Consumer<String> trace)
            throws XiaomiFetchException {
        if (Looper.getMainLooper().isCurrentThread()) {
            throw new IllegalStateException("Run Xiaomi data collection on a worker thread");
        }
        if (authKey == null || authKey.length != 16) {
            throw new IllegalArgumentException("Expected a 16-byte Xiaomi authentication key");
        }
        String deviceAddress = canonicalAddress(address);
        Phase phase = Phase.BLUETOOTH_UNAVAILABLE;
        int saved = 0;
        byte[] key = authKey.clone();
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                    && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                throw new SecurityException("BLUETOOTH_CONNECT permission is required");
            }
            BluetoothManager manager = context.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                throw new IOException("Bluetooth is unavailable or disabled");
            }
            phase = Phase.RFCOMM_CONNECT;
            trace.accept("RFCOMM connecting");
            try (BluetoothSocket socket = adapter.getRemoteDevice(deviceAddress).createRfcommSocketToServiceRecord(SPP)) {
                connect(socket);
                phase = Phase.SPP_HANDSHAKE;
                trace.accept("RFCOMM connected; starting SPP handshake");
                boolean logcat = Log.isLoggable("HrvCollector", Log.DEBUG);
                try (var link = new SppV2(socket.getInputStream(), socket.getOutputStream(), message -> {
                    trace.accept(message);
                    if (logcat) {
                        Log.d("HrvCollector", message);
                    }
                }); var session = new XiaomiActivitySession(link)) {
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
            }
        } catch (XiaomiFetchException e) {
            throw e;
        } catch (SecurityException e) {
            Phase failure = phase == Phase.FILE_STORAGE || phase == Phase.AUTHENTICATION
                    ? phase : Phase.BLUETOOTH_PERMISSION;
            throw new XiaomiFetchException(failure, saved, e);
        } catch (IOException e) {
            throw new XiaomiFetchException(phase, saved, e);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    public Path rawDirectory(String address) {
        return context.getNoBackupFilesDir().toPath().resolve("xiaomi-band-9")
                .resolve(canonicalAddress(address).replace(":", ""));
    }

    private static String canonicalAddress(String address) {
        if (address == null || !BluetoothAdapter.checkBluetoothAddress(address.toUpperCase(Locale.ROOT))) {
            throw new IllegalArgumentException("Invalid Bluetooth device address");
        }
        return address.toUpperCase(Locale.ROOT);
    }

    private static void connect(BluetoothSocket socket) throws IOException {
        var timer = Executors.newSingleThreadScheduledExecutor();
        var timedOut = new AtomicBoolean();
        var timeout = timer.schedule(() -> {
            timedOut.set(true);
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }, 20, TimeUnit.SECONDS);
        try {
            socket.connect();
        } catch (IOException e) {
            if (!timedOut.get()) {
                throw e;
            }
            var failure = new SocketTimeoutException("RFCOMM connection timed out");
            failure.initCause(e);
            throw failure;
        } finally {
            timeout.cancel(false);
            timer.shutdownNow();
        }
    }
}
