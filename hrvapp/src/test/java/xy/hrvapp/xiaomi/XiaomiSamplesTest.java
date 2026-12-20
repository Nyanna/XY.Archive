package xy.hrvapp.xiaomi;

import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.zip.CRC32;
import xy.hrvapp.export.HourlyHive.Metric;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import java.util.List;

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

  @Test
  public void sleepStagesV2ExportsReportedDurationsWithoutInventingStatus() throws Exception {
    long start = 1_750_000_000L;
    long end = start + 3_600;
    var data = ByteBuffer.allocate(34).order(ByteOrder.LITTLE_ENDIAN);
    data.position(7);
    data.putShort((short) 42).putInt((int) start).putInt((int) end);
    data.position(data.position() + 3);
    data.putShort((short) 11).putShort((short) 24).putShort((short) 7).putShort((short) 0);
    data.put((byte) 0).putInt((int) start).put((byte) 2);
    byte[] file = file(start, 2, 3 << 2, data.array());
    assertEquals(List.of(new XiaomiSamples.Sample(Metric.SLEEP_TIMESTAMP, end * 1000, start * 1000), new XiaomiSamples.Sample(Metric.SLEEP_TOTAL_DURATION, end * 1000, 42), new XiaomiSamples.Sample(Metric.SLEEP_DEEP_SLEEP_DURATION, end * 1000, 11), new XiaomiSamples.Sample(Metric.SLEEP_LIGHT_SLEEP_DURATION, end * 1000, 24), new XiaomiSamples.Sample(Metric.SLEEP_REM_SLEEP_DURATION, end * 1000, 7), new XiaomiSamples.Sample(Metric.SLEEP_AWAKE_DURATION, end * 1000, 0), new XiaomiSamples.Sample(Metric.SLEEP_STAGE, start * 1000, 2)), XiaomiSamples.read(file, ActivityFile.verify(file)));
  }

  @Test
  public void sleepDetailsExportReportedSummaryAndUntouchedIntervalPackets() throws Exception {
    long start = 1_750_000_000L;
    long end = start + 3_600;
    long anchor = 1_750_000_010_000L;
    var data = ByteBuffer.allocate(28 + 17 + 3 + 17 + 2 + 17 + 13).order(ByteOrder.LITTLE_ENDIAN);
    data.putShort((short) 0).put((byte) 1).putInt((int) start).putInt((int) end);
    data.position(28);
    packet(data, anchor, 0x01, new byte[] { 82, 0, (byte) 255 });
    packet(data, anchor, 0x01, new byte[] { 70, 71 });
    packet(data, start, 0x10, new byte[] { 0, 0, 53, 0, 7, 0, 22, 0, 0, 0, 31, 0, 0 });
    byte[] file = file(start, 5, 8 << 2, data.array());
    assertEquals(List.of(new XiaomiSamples.Sample(Metric.SLEEP_TIMESTAMP, end * 1000, start * 1000), new XiaomiSamples.Sample(Metric.SLEEP_IS_AWAKE, end * 1000, 1), new XiaomiSamples.Sample(Metric.SLEEP_PULSE_INTERVAL_PACKET, start * 1000, anchor, ByteBuffer.wrap(new byte[] { 82, 0, (byte) 255 })), new XiaomiSamples.Sample(Metric.SLEEP_PULSE_INTERVAL_PACKET, start * 1000, anchor, ByteBuffer.wrap(new byte[] { 70, 71 })), new XiaomiSamples.Sample(Metric.SLEEP_TOTAL_DURATION, end * 1000, 53), new XiaomiSamples.Sample(Metric.SLEEP_DEEP_SLEEP_DURATION, end * 1000, 31), new XiaomiSamples.Sample(Metric.SLEEP_LIGHT_SLEEP_DURATION, end * 1000, 22), new XiaomiSamples.Sample(Metric.SLEEP_REM_SLEEP_DURATION, end * 1000, 0), new XiaomiSamples.Sample(Metric.SLEEP_AWAKE_DURATION, end * 1000, 7)), XiaomiSamples.read(file, ActivityFile.verify(file)));
  }

  @Test
  public void sleepDetailsWithoutSummaryDoNotInventDurations() throws Exception {
    var data = ByteBuffer.allocate(10).order(ByteOrder.LITTLE_ENDIAN);
    data.put((byte) 0).put((byte) 0).putInt(100).putInt(2_000);
    byte[] file = file(55, 4, 8 << 2, data.array());
    assertEquals(List.of(new XiaomiSamples.Sample(Metric.SLEEP_TIMESTAMP, 2_000_000, 100_000), new XiaomiSamples.Sample(Metric.SLEEP_IS_AWAKE, 2_000_000, 0)), XiaomiSamples.read(file, ActivityFile.verify(file)));
  }

  @Test
  public void truncatedSummaryCannotBecomeAValidRevision() throws Exception {
    var data = ByteBuffer.allocate(10 + 17 + 10).order(ByteOrder.LITTLE_ENDIAN);
    data.put((byte) 0).put((byte) 0).putInt(100).putInt(2_000);
    packet(data, 100, 0x10, new byte[10]);
    byte[] file = file(55, 4, 8 << 2, data.array());
    assertThrows(java.io.IOException.class, () -> XiaomiSamples.read(file, ActivityFile.verify(file)));
  }

  private static void packet(ByteBuffer data, long time, int type, byte[] payload) {
    data.putInt(0xfffcfafb).put((byte) 17).putLong(time).put((byte) 0).put((byte) type);
    data.put((byte) (payload.length >>> 8)).put((byte) payload.length).put(payload);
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
