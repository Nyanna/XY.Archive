package xy.hrvapp.export;

import com.molo17.parquetkt.core.ParquetFile;
import com.molo17.parquetkt.data.DataColumn;
import com.molo17.parquetkt.data.RowGroup;
import com.molo17.parquetkt.schema.CompressionCodec;
import com.molo17.parquetkt.schema.DataField;
import com.molo17.parquetkt.schema.ParquetSchema;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

public final class HourlyHive {
  public static final long HOUR_MS = 3_600_000;
  private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;
  private static final DateTimeFormatter HOUR = DateTimeFormatter.ofPattern("HH", Locale.ROOT);
  private static final Comparator<Row> ORDER = Comparator.comparingLong(Row::timestamp).thenComparing(Row::owner).thenComparingInt(Row::sequence);
  private final Path root;
  private final BooleanSupplier allowed;
  private final ParquetExportLog log;

  public HourlyHive(Path root, BooleanSupplier allowed, ParquetExportLog log) {
    this.root = root;
    this.allowed = allowed;
    this.log = log;
  }

  public static void check(BooleanSupplier allowed) {
    if (!allowed.getAsBoolean())
      throw new CancellationException();
  }

  public void check() {
    check(allowed);
  }

  public enum Metric {

    HEART_RATE, RR_INTERVAL, SLEEP_STAGE, SLEEP_DURATION
  }

  public record Partition(Metric metric, long hour) {

    public static Partition of(Metric metric, long timestamp) {
      return new Partition(metric, Math.floorDiv(timestamp, HOUR_MS));
    }
  }

  public record Row(long timestamp, int value, String owner, int sequence) {
  }

  public static final class Changes {
    private final Map<Partition, Update> updates = new HashMap<>();

    public void remove(Partition partition, String owner) {
      updates.computeIfAbsent(partition, key -> new Update()).owners.add(owner);
    }

    public void add(Metric metric, Row row) {
      Partition partition = Partition.of(metric, row.timestamp());
      remove(partition, row.owner());
      updates.get(partition).rows.add(row);
    }

    public Set<Partition> partitions() {
      return new HashSet<>(updates.keySet());
    }
  }

  private static final class Update {
    final Set<String> owners = new HashSet<>();
    final List<Row> rows = new ArrayList<>();
  }

  public void apply(String source, Changes changes) throws IOException {
    for (var entry : changes.updates.entrySet()) {
      check();
      Partition partition = entry.getKey();
      Update update = entry.getValue();
      var stamp = Instant.ofEpochMilli(partition.hour() * HOUR_MS).atOffset(ZoneOffset.UTC);
      Path path = root.resolve(partition.metric().name().toLowerCase(Locale.ROOT)).resolve("source=" + source).resolve("date=" + DATE.format(stamp)).resolve("hour=" + HOUR.format(stamp)).resolve("part.parquet");
      String label = source + "/" + partition.metric().name().toLowerCase(Locale.ROOT);
      List<Row> existing = Files.isRegularFile(path) ? read(path, label) : Collections.emptyList();
      List<Row> rows = new ArrayList<>(existing.size() + update.rows.size());
      for (Row row : existing) {
        if (!update.owners.contains(row.owner()))
          rows.add(row);
      }
      rows.addAll(update.rows);
      rows.sort(ORDER);
      if (rows.equals(existing))
        continue;
      if (rows.isEmpty()) {
        AtomicFiles.delete(path);
        log.debug(label + ": removed empty Parquet partition");
      } else {
        log.debug(label + ": writing Parquet partition (rows=" + rows.size() + ", codec=GZIP)");
        AtomicFiles.replace(path, file -> Parquet.write(file, rows));
        log.debug(label + ": published Parquet partition (rows=" + rows.size() + ")");
      }
    }
  }

  public Set<Partition> coverage(String source, String owner) throws IOException {
    Set<Partition> result = new HashSet<>();
    for (Metric metric : Metric.values()) {
      Path base = root.resolve(metric.name().toLowerCase(Locale.ROOT)).resolve("source=" + source);
      if (!Files.isDirectory(base))
        continue;
      try (var dates = Files.newDirectoryStream(base, "date=*")) {
        for (Path date : dates) {
          LocalDate day = LocalDate.parse(date.getFileName().toString().substring(5));
          try (var hours = Files.newDirectoryStream(date, "hour=*")) {
            for (Path hour : hours) {
              check();
              int value = Integer.parseInt(hour.getFileName().toString().substring(5));
              Path path = hour.resolve("part.parquet");
              if (Files.isRegularFile(path) && read(path, source + "/" + metric.name().toLowerCase(Locale.ROOT)).stream().anyMatch(row -> row.owner().equals(owner)))
                result.add(new Partition(metric, day.toEpochDay() * 24L + value));
            }
          }
        }
      }
    }
    return result;
  }

  private List<Row> read(Path file, String label) {
    log.debug(label + ": reading Parquet partition");
    List<Row> rows = Parquet.read(file);
    log.debug(label + ": read Parquet partition (rows=" + rows.size() + ")");
    return rows;
  }

  static final class Parquet {
    private static final DataField TIME = DataField.Companion.int64("ts_ms", false);
    private static final DataField VALUE = DataField.Companion.int32("value", false);
    private static final DataField OWNER = DataField.Companion.string("input_id", false);
    private static final DataField SEQUENCE = DataField.Companion.int32("seq", false);
    private static final ParquetSchema SCHEMA = new ParquetSchema(Arrays.asList(TIME, VALUE, OWNER, SEQUENCE), null);

    static List<Row> read(Path file) {
      var rows = new ArrayList<Row>();
      for (RowGroup group : ParquetFile.INSTANCE.read(file.toFile())) {
        var time = group.getColumn("ts_ms");
        var value = group.getColumn("value");
        var owner = group.getColumn("input_id");
        var seq = group.getColumn("seq");
        for (int i = 0; i < group.getRowCount(); i++) {
          Object rawId = owner.get(i);
          String inputId = rawId instanceof byte[] bytes ? new String(bytes, StandardCharsets.UTF_8) : (String) rawId;
          rows.add(new Row(((Number) time.get(i)).longValue(), ((Number) value.get(i)).intValue(), inputId, ((Number) seq.get(i)).intValue()));
        }
      }
      return rows;
    }

    static void write(Path file, List<Row> rows) {
      int count = rows.size();
      var time = new Long[count];
      var value = new Integer[count];
      var owner = new String[count];
      var sequence = new Integer[count];
      for (int i = 0; i < count; i++) {
        Row row = rows.get(i);
        time[i] = row.timestamp();
        value[i] = row.value();
        owner[i] = row.owner();
        sequence[i] = row.sequence();
      }
      List<DataColumn<?>> columns = Arrays.asList(new DataColumn<>(TIME, time, null, null), new DataColumn<>(VALUE, value, null, null), new DataColumn<>(OWNER, owner, null, null), new DataColumn<>(SEQUENCE, sequence, null, null));
      ParquetFile.INSTANCE.write(file.toFile(), SCHEMA, Collections.singletonList(new RowGroup(SCHEMA, columns)), CompressionCodec.GZIP);
    }
  }
}
