package xy.hrvapp.xiaomi;

import org.junit.Test;

import java.io.IOException;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public final class XiaomiMessagesTest {
    @Test
    public void encodesReadOnlyHealthRequests() throws IOException {
        assertArrayEquals(new byte[] {8, 8, 16, 1, 82, 4, 42, 2, 8, 0}, XiaomiMessages.listToday());
        assertArrayEquals(new byte[] {8, 8, 16, 2}, XiaomiMessages.listPast());
        assertArrayEquals(new byte[] {8, 8, 16, 3, 82, 9, 18, 7, 1, 2, 3, 4, 5, 6, 7},
                XiaomiMessages.requestFile(new byte[] {1, 2, 3, 4, 5, 6, 7}));
    }

    @Test
    public void decodesHealthReplyAndStatus() throws IOException {
        var response = XiaomiMessages.Command.parse(new byte[] {8, 8, 16, 2, 82, 9, 18, 7, 1, 2, 3, 4, 5, 6, 7});
        assertEquals(XiaomiMessages.HEALTH, response.type());
        assertEquals(XiaomiMessages.PAST, response.subtype());
        response.requireSuccess();
        assertArrayEquals(new byte[] {1, 2, 3, 4, 5, 6, 7}, XiaomiMessages.field(response.health(), 2));
        var failure = XiaomiMessages.Command.parse(new byte[] {8, 8, 16, 3, (byte) 0xa0, 6, 1});
        assertThrows(IOException.class, failure::requireSuccess);
    }
}
