package xy.hrvapp.xiaomi;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Pattern;

final class XiaomiBand9Config implements AutoCloseable {
    private static final String DUMMY_ADDRESS = "08:16:D5:99:33:7B";
    private static final String DUMMY_AUTH_KEY = "fa9e7fc3aa60bb5ef2ffc2edefdd8374";
    private static final Pattern ADDRESS = Pattern.compile("(?:[0-9A-F]{2}:){5}[0-9A-F]{2}");
    private static final Pattern KEY = Pattern.compile("(?:0x)?([0-9a-f]{32})", Pattern.CASE_INSENSITIVE);
    private static final int MAX_BYTES = 4096;

    final String address;
    final byte[] key;

    private XiaomiBand9Config(String address, String authKey) {
        this.address = address;
        key = new byte[16];
        for (int i = 0; i < key.length; i++) {
            key[i] = (byte) Integer.parseInt(authKey.substring(i * 2, i * 2 + 2), 16);
        }
    }

    static XiaomiBand9Config defaults() {
        return new XiaomiBand9Config(DUMMY_ADDRESS, DUMMY_AUTH_KEY);
    }

    boolean isConfigured() {
        return !address.isEmpty();
    }

    static XiaomiBand9Config read(InputStream input) throws IOException {
        if (input == null) {
            throw new IOException("Could not open Xiaomi configuration");
        }
        byte[] buffer = new byte[MAX_BYTES + 1];
        var properties = new Properties();
        try {
            int length = 0;
            while (length < buffer.length) {
                int count = input.read(buffer, length, buffer.length - length);
                if (count < 0) {
                    break;
                }
                length += count;
            }
            if (length > MAX_BYTES) {
                throw new IOException("Xiaomi configuration is too large");
            }
            properties.load(new ByteArrayInputStream(buffer, 0, length));
        } catch (IllegalArgumentException e) {
            throw new IOException("Invalid Xiaomi configuration");
        } finally {
            Arrays.fill(buffer, (byte) 0);
        }
        return fromValues(properties.getProperty("address", ""), properties.getProperty("authkey", ""));
    }

    static XiaomiBand9Config fromValues(String deviceAddress, String key) throws IOException {
        String address = deviceAddress.trim().toUpperCase(Locale.ROOT);
        var authKey = KEY.matcher(key.trim());
        if (!ADDRESS.matcher(address).matches() || !authKey.matches() || DUMMY_AUTH_KEY.equals(authKey.group(1))) {
            throw new IOException("Expected a Bluetooth address and a non-placeholder 16-byte Xiaomi auth key");
        }
        return new XiaomiBand9Config(address, authKey.group(1));
    }

    String keyAsHex() {
        var hex = new StringBuilder(32);
        for (byte b : key) {
            hex.append(Character.forDigit((b & 0xff) >>> 4, 16));
            hex.append(Character.forDigit(b & 0xf, 16));
        }
        return hex.toString();
    }

    @Override
    public void close() {
        Arrays.fill(key, (byte) 0);
    }
}
