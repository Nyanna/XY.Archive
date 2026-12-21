package xy.hrvapp.xiaomi;

import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import java.io.FilterInputStream;

public final class SppV2Test {
  private static final byte[] VERSION = { (byte) 0xba, (byte) 0xdc, (byte) 0xfe, 0, 0, 6, 0, 0, 0, 0, 2, 0, 0x61, (byte) 0xef };

  @Test
  public void encodesCrc16Arc() {
    byte[] frame = SppV2.encode(3, 0, "123456789".getBytes(StandardCharsets.US_ASCII));
    assertEquals(0x3d, frame[6] & 255);
    assertEquals(0xbb, frame[7] & 255);
  }

  @Test
  public void acknowledgesTransportAndDeliversDataThatArrivesBeforeAck() throws IOException {
    var inbound = new ByteArrayOutputStream();
    inbound.write(VERSION);
    inbound.write(SppV2.encode(2, 0, new byte[] { 2 }));
    inbound.write(SppV2.encode(3, 7, new byte[] { 1, 1, 19 }));
    inbound.write(SppV2.encode(1, 0, new byte[0]));
    inbound.write(SppV2.encode(3, 7, new byte[] { 1, 1, 19 }));
    inbound.write(SppV2.encode(3, 8, new byte[] { 5, 2, 23 }));
    var outbound = new ByteArrayOutputStream();
    try (var link = new SppV2(new ByteArrayInputStream(inbound.toByteArray()), outbound)) {
      link.start();
      link.sendCommand(false, new byte[] { 18 });
      var command = link.receive(SppV2.deadline(1));
      assertEquals(1, command.channel());
      assertFalse(command.encrypted());
      assertArrayEquals(new byte[] { 19 }, command.payload());
      var activity = link.receive(SppV2.deadline(1));
      assertEquals(5, activity.channel());
      assertTrue(activity.encrypted());
      assertArrayEquals(new byte[] { 23 }, activity.payload());
    }
    byte[] output = outbound.toByteArray();
    byte[] request = { (byte) 0xba, (byte) 0xdc, (byte) 0xfe, 0, (byte) 0xc0, 3, 0, 0, 0, 0, (byte) 0xef };
    assertArrayEquals(request, Arrays.copyOf(output, request.length));
    assertArrayEquals(SppV2.encode(1, 8, new byte[0]), Arrays.copyOfRange(output, output.length - 8, output.length));
  }

  @Test
  public void buffersMoreThanAReadQueueOfDataBeforeCommandAck() throws IOException {
    var inbound = new ByteArrayOutputStream();
    inbound.write(VERSION);
    inbound.write(SppV2.encode(2, 0, new byte[] { 2 }));
    for (int i = 0; i < 64; i++) {
      inbound.write(SppV2.encode(3, i, new byte[] { 5, 2, (byte) i }));
    }
    inbound.write(SppV2.encode(1, 0, new byte[0]));
    try (var link = new SppV2(new ByteArrayInputStream(inbound.toByteArray()), new ByteArrayOutputStream())) {
      link.start();
      link.sendCommand(true, new byte[] { 18 });
      for (int i = 0; i < 64; i++) {
        assertArrayEquals(new byte[] { (byte) i }, link.receive(SppV2.deadline(1)).payload());
      }
    }
  }

  @Test
  public void reassemblesFragmentedActivityFramesAndHandlesDuplicatesAcrossSequenceWrap() throws IOException {
    var inbound = new ByteArrayOutputStream();
    inbound.write(VERSION);
    inbound.write(SppV2.encode(2, 0, new byte[] { 2 }));
    for (int sequence : new int[] { 254, 254, 0, 255, 0, 0, 1 }) {
      inbound.write(SppV2.encode(3, sequence, new byte[] { 5, 2, (byte) sequence }));
    }
    var fragmented = new FilterInputStream(new ByteArrayInputStream(inbound.toByteArray())) {

      @Override
      public int read(byte[] bytes, int offset, int length) throws IOException {
        return super.read(bytes, offset, Math.min(3, length));
      }
    };
    var outbound = new ByteArrayOutputStream();
    try (var link = new SppV2(fragmented, outbound)) {
      link.start();
      for (int sequence : new int[] { 254, 255, 0, 1 }) {
        var activity = link.receive(SppV2.deadline(1));
        assertEquals(5, activity.channel());
        assertArrayEquals(new byte[] { (byte) sequence }, activity.payload());
      }
    }
    var acknowledgements = new ByteArrayOutputStream();
    for (int sequence : new int[] { 254, 254, -255, 255, 0, 0, 1 }) {
      acknowledgements.write(SppV2.encode(sequence < 0 ? 0 : 1, Math.abs(sequence), new byte[0]));
    }
    byte[] output = outbound.toByteArray();
    assertArrayEquals(acknowledgements.toByteArray(), Arrays.copyOfRange(output, output.length - acknowledgements.size(), output.length));
  }

  @Test
  public void rejectsBadFrameChecksum() throws IOException {
    var inbound = new ByteArrayOutputStream();
    inbound.write(VERSION);
    byte[] config = SppV2.encode(2, 0, new byte[] { 2 });
    config[8] ^= 1;
    inbound.write(config);
    try (var link = new SppV2(new ByteArrayInputStream(inbound.toByteArray()), new ByteArrayOutputStream())) {
      assertThrows(IOException.class, link::start);
    }
  }
}
