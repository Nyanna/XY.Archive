package xy.hrvapp.xiaomi;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.Test;

public final class XiaomiBand9ConfigTest {
    private static final String ADDRESS = "02:11:22:33:44:55";
    private static final String KEY = "0123456789abcdef0123456789abcdef";

    @Test
    public void defaultsDoNotConfigureAConnection() {
        try (var config = XiaomiBand9Config.defaults()) {
            assertFalse(config.isConfigured());
            assertArrayEquals(new byte[16], config.key);
        }
    }

    @Test
    public void importsAndNormalizesProperties() throws IOException {
        try (var input = input("address=02:11:22:33:aa:bb\nauthkey=0X0123456789ABCDEF0123456789ABCDEF\n");
                var config = XiaomiBand9Config.read(input)) {
            assertTrue(config.isConfigured());
            assertEquals("02:11:22:33:AA:BB", config.address);
            assertEquals(KEY, config.keyAsHex());
        }
    }

    @Test
    public void rejectsDummyMissingAndMalformedValues() {
        assertThrows(IOException.class, () -> XiaomiBand9Config.fromValues(ADDRESS, "0".repeat(32)));
        assertThrows(IOException.class, () -> XiaomiBand9Config.fromValues(ADDRESS, ""));
        assertThrows(IOException.class, () -> XiaomiBand9Config.fromValues(ADDRESS, KEY.substring(1)));
        assertThrows(IOException.class, () -> XiaomiBand9Config.fromValues(ADDRESS, "g" + KEY.substring(1)));
        assertThrows(IOException.class, () -> XiaomiBand9Config.fromValues("missing", KEY));
    }

    @Test
    public void rejectsOversizedFile() {
        assertThrows(IOException.class, () -> XiaomiBand9Config.read(input("#" + " ".repeat(4096))));
    }

    private static ByteArrayInputStream input(String properties) {
        return new ByteArrayInputStream(properties.getBytes(StandardCharsets.US_ASCII));
    }
}
