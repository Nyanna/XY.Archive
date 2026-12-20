package xy.hrvapp.xiaomi;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.CRC32;
import xy.hrvapp.export.HourlyHive.Metric;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public final class XiaomiSamplesTest {

  @Test
  public void dailyPulsesUseEachSampleTimeAcrossAnHourBoundary() throws Exception {
    long start = 1_700_002_740L;
    var data = ByteBuffer.allocate(6).put(new byte[] { 0, 0, (byte) 0xc0, 0, 66, 70 });
    byte[] file = file(start, 1, 0, data.array());
    var samples = XiaomiSamples.read(file, ActivityFile.verify(file));
    assertEquals(2, samples.size());
    assertEquals(new XiaomiSamples.Sample(Metric.HEART_RATE, start * 1000, 66), samples.get(0));
    assertEquals(new XiaomiSamples.Sample(Metric.HEART_RATE, (start + 60) * 1000, 70), samples.get(1));
  }

  @Test
  public void dailyV4ConsumesBothBytesOfBodyMomentum() throws Exception {
    long start = 1_700_002_740L;
    byte[] data = { 0, 0, (byte) 0xc0, 0, 0, (byte) 0x80, 66, 0x34, 0x12, 70, 0x78, 0x56 };
    byte[] file = file(start, 4, 0, data);
    var samples = XiaomiSamples.read(file, ActivityFile.verify(file));
    assertEquals(2, samples.size());
    assertEquals(new XiaomiSamples.Sample(Metric.HEART_RATE, start * 1000, 66), samples.get(0));
    assertEquals(new XiaomiSamples.Sample(Metric.HEART_RATE, (start + 60) * 1000, 70), samples.get(1));
  }

  @Test
  public void sleepEventFlagsDoNotConsumeStagePayload() throws Exception {
    var data = ByteBuffer.allocate(10 + 17 + 19).order(ByteOrder.LITTLE_ENDIAN);
    data.position(10);
    data.putInt(0xfffcfafb).put((byte) 17).putLong(99).put((byte) 0).put((byte) 9);
    data.put((byte) 0x80).put((byte) 0);
    data.putInt(0xfffcfafb).put((byte) 17).putLong(100).put((byte) 0).put((byte) 17);
    data.put((byte) 0).put((byte) 2).put((byte) 0x10).put((byte) 5);
    byte[] file = file(55, 4, 8 << 2, data.array());
    var samples = XiaomiSamples.read(file, ActivityFile.verify(file));
    assertEquals(1, samples.size());
    assertEquals(new XiaomiSamples.Sample(Metric.SLEEP_STAGE, 100_000, 3), samples.get(0));
  }

  @Test
  public void manualRecordsUseTheirOwnTimestampsAndIgnoreOtherMetrics() throws Exception {
    var data = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN);
    data.putInt(100).put((byte) 0x11).put((byte) 81);
    data.putInt(101).put((byte) 0x12).put((byte) 99);
    byte[] file = file(55, 2, 6 << 2, data.array());
    var samples = XiaomiSamples.read(file, ActivityFile.verify(file));
    assertEquals(1, samples.size());
    assertEquals(new XiaomiSamples.Sample(Metric.HEART_RATE, 100_000, 81), samples.get(0));
  }

  @Test
  public void malformedFileDoesNotBecomeAValidEmptyRevision() throws Exception {
    byte[] file = file(55, 2, 6 << 2, new byte[] { 1, 2, 3 });
    assertThrows(java.io.IOException.class, () -> XiaomiSamples.read(file, ActivityFile.verify(file)));
  }

  private static byte[] file(long timestamp, int version, int flags, byte[] payload) {
    var bytes = ByteBuffer.allocate(12 + payload.length).order(ByteOrder.LITTLE_ENDIAN);
    bytes.putInt((int) timestamp).put((byte) 0).put((byte) version).put((byte) flags).put((byte) 0).put(payload);
    var crc = new CRC32();
    crc.update(bytes.array(), 0, bytes.position());
    bytes.putInt((int) crc.getValue());
    return bytes.array();
  }
}
