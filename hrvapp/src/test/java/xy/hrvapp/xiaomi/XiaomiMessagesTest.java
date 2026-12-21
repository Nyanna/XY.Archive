package xy.hrvapp.xiaomi;

import org.junit.Test;
import java.io.IOException;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public final class XiaomiMessagesTest {

  @Test
  public void encodesReadOnlyHealthRequests() throws IOException {
    assertArrayEquals(new byte[] { 8, 8, 16, 1, 82, 4, 42, 2, 8, 0 }, XiaomiMessages.listToday());
    assertArrayEquals(new byte[] { 8, 8, 16, 2 }, XiaomiMessages.listPast());
    assertArrayEquals(new byte[] { 8, 8, 16, 3, 82, 9, 18, 7, 1, 2, 3, 4, 5, 6, 7 }, XiaomiMessages.requestFile(new byte[] { 1, 2, 3, 4, 5, 6, 7 }));
  }

  @Test
  public void preservesEveryByteOfAnOfferedFileIdInTheRequest() throws IOException {
    byte[] offered = { (byte) 0xab, (byte) 0x89, (byte) 0x83, 0x65, (byte) 0xfc, 4, 0x21 };
    byte[] list = new byte[3 * ActivityFile.ID_LENGTH];
    System.arraycopy(offered, 0, list, ActivityFile.ID_LENGTH, offered.length);
    var id = ActivityFile.Id.parse(list, ActivityFile.ID_LENGTH);
    var request = XiaomiMessages.Command.parse(XiaomiMessages.requestFile(id.bytes()));
    assertEquals(XiaomiMessages.HEALTH, request.type());
    assertEquals(XiaomiMessages.REQUEST_FILE, request.subtype());
    assertArrayEquals(offered, XiaomiMessages.field(request.health(), 2));
  }

  @Test
  public void encodesTheExactFileIdInTheAcknowledgement() throws IOException {
    byte[] offered = { (byte) 0xab, (byte) 0x89, (byte) 0x83, 0x65, (byte) 0xfc, 4, 0x21 };
    var id = ActivityFile.Id.parse(offered, 0);
    assertArrayEquals(new byte[] { 8, 8, 16, 5, 82, 9, 26, 7, (byte) 0xab, (byte) 0x89, (byte) 0x83, 0x65, (byte) 0xfc, 4, 0x21 }, XiaomiMessages.acknowledgeFile(id.bytes()));
  }

  @Test
  public void decodesHealthReplyAndStatus() throws IOException {
    var response = XiaomiMessages.Command.parse(new byte[] { 8, 8, 16, 2, 82, 9, 18, 7, 1, 2, 3, 4, 5, 6, 7 });
    assertEquals(XiaomiMessages.HEALTH, response.type());
    assertEquals(XiaomiMessages.PAST, response.subtype());
    response.requireSuccess();
    assertArrayEquals(new byte[] { 1, 2, 3, 4, 5, 6, 7 }, XiaomiMessages.field(response.health(), 2));
    var failure = XiaomiMessages.Command.parse(new byte[] { 8, 8, 16, 3, (byte) 0xa0, 6, 1 });
    assertThrows(IOException.class, failure::requireSuccess);
  }
}
