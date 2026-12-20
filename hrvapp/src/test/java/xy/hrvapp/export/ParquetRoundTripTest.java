package xy.hrvapp.export;

import static org.junit.Assert.assertEquals;
import java.nio.file.Path;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import xy.hrvapp.export.HourlyHive.Row;

public final class ParquetRoundTripTest {
  @Rule
  public final TemporaryFolder temp = new TemporaryFolder();

  @Test
  public void gzipPartitionRoundTripsAllColumns() throws Exception {
    Path file = temp.newFile("part.parquet").toPath();
    List<Row> rows = List.of(new Row(1_750_000_000_000L, 812, "first:0", 0), new Row(1_750_000_000_812L, 843, "first:0", 1), new Row(1_750_000_001_655L, 791, "second-\u00e9:1", 0));
    HourlyHive.Parquet.write(file, rows);
    assertEquals(rows, HourlyHive.Parquet.read(file));
  }
}
