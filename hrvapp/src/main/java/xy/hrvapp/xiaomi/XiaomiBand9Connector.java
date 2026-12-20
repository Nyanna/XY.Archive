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

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class XiaomiBand9Connector {
    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");
    private final Context context;

    public XiaomiBand9Connector(Context context) {
        this.context = context.getApplicationContext();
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

    public FetchResult fetchConfigured() throws IOException {
        var prefs = preferences();
        var values = prefs.getAll();
        String address = (String) values.get("address");
        String key = (String) values.get("authkey");
        try (var config = address == null || key == null
                ? XiaomiBand9Config.defaults() : XiaomiBand9Config.fromValues(address, key)) {
            if (!config.isConfigured()) {
                throw new IOException("No Xiaomi Band 9 configuration has been imported");
            }
            return fetch(config.address, config.key);
        }
    }

    private SharedPreferences preferences() {
        return context.getSharedPreferences("xiaomi-band-9", Context.MODE_PRIVATE);
    }

    public synchronized FetchResult fetch(String address, byte[] authKey) throws IOException {
        if (Looper.getMainLooper().isCurrentThread()) {
            throw new IllegalStateException("Run Xiaomi data collection on a worker thread");
        }
        if (authKey == null || authKey.length != 16) {
            throw new IllegalArgumentException("Expected a 16-byte Xiaomi authentication key");
        }
        String deviceAddress = canonicalAddress(address);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            throw new SecurityException("BLUETOOTH_CONNECT permission is required");
        }
        BluetoothManager manager = context.getSystemService(BluetoothManager.class);
        BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            throw new IOException("Bluetooth is unavailable or disabled");
        }
        byte[] key = authKey.clone();
        try (BluetoothSocket socket = adapter.getRemoteDevice(deviceAddress).createRfcommSocketToServiceRecord(SPP)) {
            connect(socket);
            try (var link = new SppV2(socket.getInputStream(), socket.getOutputStream());
                    var session = new XiaomiActivitySession(link)) {
                link.start();
                String language = Locale.getDefault().getLanguage().toUpperCase(Locale.ROOT);
                session.authenticate(key, Build.VERSION.SDK_INT, Build.MODEL, language.length() == 2 ? language : "EN");
                var result = new ActivityArchive(rawDirectory(deviceAddress)).fetch(session, Instant.now());
                return new FetchResult(result.available(), result.saved(), result.skipped());
            }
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
        var timeout = timer.schedule(() -> {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }, 20, TimeUnit.SECONDS);
        try {
            socket.connect();
        } finally {
            timeout.cancel(false);
            timer.shutdownNow();
        }
    }
}
