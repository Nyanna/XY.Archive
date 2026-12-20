package xy.hrvapp.export;

import static org.junit.Assert.assertEquals;
import java.nio.file.Path;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import xy.hrvapp.export.HourlyHive.Row;
import java.nio.ByteBuffer;
import xy.hrvapp.export.HourlyHive.Metric;

public final class ParquetRoundTripTest {
  @Rule
  public final TemporaryFolder temp = new TemporaryFolder();

  @Test
  public void gzipPartitionRoundTripsAllColumns() throws Exception {
    Path file = temp.newFile("part.parquet").toPath();
    List<Row> rows = List.of(new Row(1_750_000_000_000L, 812, "first:0", 0), new Row(1_750_000_000_812L, 843, "first:0", 1), new Row(1_750_000_001_655L, 791, "second-\u00e9:1", 0));
    HourlyHive.Parquet.write(file, rows, Metric.RR_INTERVAL);
    assertEquals(rows, HourlyHive.Parquet.read(file, Metric.RR_INTERVAL));
  }

  @Test
  public void sleepStartRoundTripsAsEpochMillis() throws Exception {
    Path file = temp.newFile().toPath();
    List<Row> rows = List.of(new Row(1_750_020_000_000L, 1_750_000_000_000L, "a", 0));
    HourlyHive.Parquet.write(file, rows, Metric.SLEEP_TIMESTAMP);
    assertEquals(rows, HourlyHive.Parquet.read(file, Metric.SLEEP_TIMESTAMP));
  }

  @Test
  public void intervalPacketsRoundTripWithOriginalAnchorsAndBoundaries() throws Exception {
    Path file = temp.newFile().toPath();
    long fileTime = 1_750_000_000_000L;
    long packetTime = 1_750_000_001_555_123_456L;
    List<Row> rows = List.of(new Row(fileTime, packetTime, "a", 0, ByteBuffer.wrap(new byte[] { 82, 0, (byte) 255 })), new Row(fileTime, packetTime, "a", 1, ByteBuffer.wrap(new byte[] { 70, 71 })), new Row(fileTime, packetTime, "a", 2, ByteBuffer.allocate(0)));
    HourlyHive.Parquet.write(file, rows, Metric.SLEEP_PULSE_INTERVAL_PACKET);
    assertEquals(rows, HourlyHive.Parquet.read(file, Metric.SLEEP_PULSE_INTERVAL_PACKET));
  }
}
