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
import java.nio.ByteBuffer;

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

    HEART_RATE,
    RR_INTERVAL,
    SLEEP_STAGE,
    SLEEP_DURATION,
    SLEEP_TIMESTAMP,
    SLEEP_IS_AWAKE,
    SLEEP_TOTAL_DURATION,
    SLEEP_DEEP_SLEEP_DURATION,
    SLEEP_LIGHT_SLEEP_DURATION,
    SLEEP_REM_SLEEP_DURATION,
    SLEEP_AWAKE_DURATION,
    SLEEP_PULSE_INTERVAL_PACKET
  }

  public record Partition(Metric metric, long hour) {

    public static Partition of(Metric metric, long timestamp) {
      return new Partition(metric, Math.floorDiv(timestamp, HOUR_MS));
    }
  }

  public record Row(long timestamp, long value, String owner, int sequence, ByteBuffer intervals) {

    public Row(long timestamp, long value, String owner, int sequence) {
      this(timestamp, value, owner, sequence, null);
    }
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
      List<Row> existing = Files.isRegularFile(path) ? read(path, label, partition.metric()) : Collections.emptyList();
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
        AtomicFiles.replace(path, file -> Parquet.write(file, rows, partition.metric()));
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
              if (Files.isRegularFile(path) && read(path, source + "/" + metric.name().toLowerCase(Locale.ROOT), metric).stream().anyMatch(row -> row.owner().equals(owner)))
                result.add(new Partition(metric, day.toEpochDay() * 24L + value));
            }
          }
        }
      }
    }
    return result;
  }

  private List<Row> read(Path file, String label, Metric metric) {
    log.debug(label + ": reading Parquet partition");
    List<Row> rows = Parquet.read(file, metric);
    log.debug(label + ": read Parquet partition (rows=" + rows.size() + ")");
    return rows;
  }

  static final class Parquet {
    private static final DataField TIME = DataField.Companion.int64("ts_ms", false);
    private static final DataField VALUE = DataField.Companion.int32("value", false);
    private static final DataField LONG_VALUE = DataField.Companion.int64("value", false);
    private static final DataField OWNER = DataField.Companion.string("input_id", false);
    private static final DataField SEQUENCE = DataField.Companion.int32("seq", false);
    private static final DataField PACKET_TIME = DataField.Companion.int64("packet_ts", false);
    private static final DataField INTERVALS = DataField.Companion.byteArray("intervals_10ms", false);
    private static final ParquetSchema SCHEMA = new ParquetSchema(Arrays.asList(TIME, VALUE, OWNER, SEQUENCE), null);
    private static final ParquetSchema LONG_SCHEMA = new ParquetSchema(Arrays.asList(TIME, LONG_VALUE, OWNER, SEQUENCE), null);
    private static final ParquetSchema PACKET_SCHEMA = new ParquetSchema(Arrays.asList(TIME, PACKET_TIME, OWNER, SEQUENCE, INTERVALS), null);

    static List<Row> read(Path file, Metric metric) {
      var rows = new ArrayList<Row>();
      boolean packet = metric == Metric.SLEEP_PULSE_INTERVAL_PACKET;
      for (RowGroup group : ParquetFile.INSTANCE.read(file.toFile())) {
        var time = group.getColumn("ts_ms");
        var value = group.getColumn(packet ? "packet_ts" : "value");
        var owner = group.getColumn("input_id");
        var seq = group.getColumn("seq");
        var intervals = packet ? group.getColumn("intervals_10ms") : null;
        for (int i = 0; i < group.getRowCount(); i++) {
          Object rawId = owner.get(i);
          String inputId = rawId instanceof byte[] bytes ? new String(bytes, StandardCharsets.UTF_8) : (String) rawId;
          ByteBuffer payload = packet ? ByteBuffer.wrap((byte[]) intervals.get(i)).asReadOnlyBuffer() : null;
          rows.add(new Row(((Number) time.get(i)).longValue(), ((Number) value.get(i)).longValue(), inputId, ((Number) seq.get(i)).intValue(), payload));
        }
      }
      return rows;
    }

    static void write(Path file, List<Row> rows, Metric metric) {
      int count = rows.size();
      boolean packet = metric == Metric.SLEEP_PULSE_INTERVAL_PACKET;
      boolean wide = packet || metric == Metric.SLEEP_TIMESTAMP;
      var time = new Long[count];
      var owner = new String[count];
      var sequence = new Integer[count];
      var value = wide ? null : new Integer[count];
      var longValue = wide ? new Long[count] : null;
      var intervals = packet ? new byte[count][] : null;
      for (int i = 0; i < count; i++) {
        Row row = rows.get(i);
        time[i] = row.timestamp();
        owner[i] = row.owner();
        sequence[i] = row.sequence();
        if (wide)
          longValue[i] = row.value();
        else
          value[i] = Math.toIntExact(row.value());
        if (packet) {
          var payload = row.intervals().duplicate();
          intervals[i] = new byte[payload.remaining()];
          payload.get(intervals[i]);
        }
      }
      var columns = new ArrayList<DataColumn<?>>();
      columns.add(new DataColumn<>(TIME, time, null, null));
      columns.add(wide ? new DataColumn<>(packet ? PACKET_TIME : LONG_VALUE, longValue, null, null) : new DataColumn<>(VALUE, value, null, null));
      columns.add(new DataColumn<>(OWNER, owner, null, null));
      columns.add(new DataColumn<>(SEQUENCE, sequence, null, null));
      if (packet)
        columns.add(new DataColumn<>(INTERVALS, intervals, null, null));
      var schema = packet ? PACKET_SCHEMA : wide ? LONG_SCHEMA : SCHEMA;
      ParquetFile.INSTANCE.write(file.toFile(), schema, Collections.singletonList(new RowGroup(schema, columns)), CompressionCodec.GZIP);
    }
  }
}
