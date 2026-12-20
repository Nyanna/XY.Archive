package xy.hrvapp.xiaomi;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import xy.hrvapp.export.AtomicFiles;
import xy.hrvapp.export.HourlyHive;
import xy.hrvapp.export.HourlyHive.Changes;
import xy.hrvapp.export.HourlyHive.Metric;
import xy.hrvapp.export.HourlyHive.Partition;
import xy.hrvapp.export.HourlyHive.Row;
import xy.hrvapp.export.ParquetExportLog;

public final class XiaomiExport {
  private static final String VERSION = "3";
  private static final int MAX_FILE_BYTES = 16 * 1024 * 1024;

  private XiaomiExport() {
  }

  public static void run(Path rawRoot, Path stateRoot, HourlyHive hive, ParquetExportLog log) throws IOException {
    if (!Files.isDirectory(rawRoot)) {
      log.debug("Xiaomi: no raw input directory");
      return;
    }
    int converted = 0;
    int unchanged = 0;
    int failed = 0;
    try (var devices = Files.newDirectoryStream(rawRoot, Files::isDirectory)) {
      for (Path device : devices) {
        hive.check();
        if (!device.getFileName().toString().matches("[0-9A-Fa-f]{12}"))
          continue;
        Path index = stateRoot.resolve(device.getFileName());
        String deviceId = deviceId(index.resolve("device.properties"));
        try (var files = Files.find(device, 2, (path, attr) -> attr.isRegularFile() && path.getFileName().toString().matches("[0-9a-f]{14}\\.bin"))) {
          var iterator = files.iterator();
          while (iterator.hasNext()) {
            hive.check();
            Path file = iterator.next();
            String owner = deviceId + ":" + file.getFileName();
            Path entry = index.resolve(device.relativize(file).toString() + ".properties");
            try {
              if (convert(file, entry, owner, hive))
                converted++;
              else
                unchanged++;
            } catch (IOException e) {
              failed++;
              log.warn("Xiaomi activity conversion failed; input retained for retry", e);
            }
          }
        }
      }
    }
    log.debug("Xiaomi: activity files converted=" + converted + ", unchanged=" + unchanged + ", failed=" + failed);
  }

  private static String deviceId(Path path) throws IOException {
    Properties properties = AtomicFiles.load(path);
    String id = properties.getProperty("id");
    if (id == null) {
      id = UUID.randomUUID().toString();
      properties.setProperty("id", id);
      AtomicFiles.store(path, properties);
    }
    return id;
  }

  private static boolean convert(Path file, Path entry, String owner, HourlyHive hive) throws IOException {
    Stamp stamp = Stamp.read(file);
    Properties indexed;
    Set<Partition> before;
    try {
      indexed = AtomicFiles.load(entry);
      before = coverage(indexed);
    } catch (IllegalArgumentException e) {
      indexed = new Properties();
      before = hive.coverage("xiaomi", owner);
    }
    if (VERSION.equals(indexed.getProperty("version")) && stamp.key().equals(indexed.getProperty("stamp")) && validRange(indexed, before))
      return false;
    if ((!indexed.isEmpty() && !indexed.containsKey("hours")) || (indexed.containsKey("stamp") && !validRange(indexed, before)))
      before.addAll(hive.coverage("xiaomi", owner));
    byte[] data = Files.readAllBytes(file);
    if (data.length != stamp.size() || footer(data) != stamp.crc() || !stamp.equals(Stamp.read(file)))
      throw new IOException("Xiaomi input changed while reading");
    ActivityFile.Id id = ActivityFile.verify(data);
    if (!file.getFileName().toString().equals(id.hex() + ".bin"))
      throw new IOException("Xiaomi activity file ID does not match path");
    var changes = new Changes();
    long first = Long.MAX_VALUE;
    long last = Long.MIN_VALUE;
    int sequence = 0;
    for (var sample : XiaomiSamples.read(data, id)) {
      changes.add(sample.metric(), new Row(sample.time(), sample.value(), owner, sequence++, sample.intervals()));
      first = Math.min(first, sample.time());
      last = Math.max(last, sample.time());
    }
    Set<Partition> after = changes.partitions();
    for (Partition partition : before) changes.remove(partition, owner);
    hive.check();
    // Persist the union first so a replaced input cannot strand a partial publication.
    AtomicFiles.store(entry, entry(changes.partitions()));
    hive.apply("xiaomi", changes);
    Properties complete = entry(after);
    complete.setProperty("version", VERSION);
    complete.setProperty("stamp", stamp.key());
    complete.setProperty("size", Long.toString(stamp.size()));
    complete.setProperty("crc", Integer.toUnsignedString(stamp.crc()));
    if (sequence != 0) {
      complete.setProperty("first_ms", Long.toString(first));
      complete.setProperty("last_ms", Long.toString(last));
    }
    AtomicFiles.store(entry, complete);
    return true;
  }

  private static int footer(byte[] data) {
    return ByteBuffer.wrap(data, data.length - Integer.BYTES, Integer.BYTES).getInt();
  }

  private static Set<Partition> coverage(Properties entry) {
    var result = new HashSet<Partition>();
    String coverage = entry.getProperty("hours", "");
    if (!coverage.isEmpty())
      for (String encoded : coverage.split(",")) {
        int colon = encoded.indexOf(':');
        if (colon < 1)
          throw new IllegalArgumentException("Invalid Xiaomi index coverage");
        result.add(new Partition(Metric.valueOf(encoded.substring(0, colon)), Long.parseLong(encoded.substring(colon + 1))));
      }
    return result;
  }

  private static boolean validRange(Properties entry, Set<Partition> partitions) {
    if (!entry.containsKey("hours"))
      return false;
    try {
      long first = Long.parseLong(entry.getProperty("first_ms"));
      long last = Long.parseLong(entry.getProperty("last_ms"));
      if (first < 0 || last < first || partitions.isEmpty())
        return false;
      long minHour = Math.floorDiv(first, HourlyHive.HOUR_MS);
      long maxHour = Math.floorDiv(last, HourlyHive.HOUR_MS);
      return partitions.stream().mapToLong(Partition::hour).min().getAsLong() == minHour && partitions.stream().mapToLong(Partition::hour).max().getAsLong() == maxHour;
    } catch (NumberFormatException e) {
      return partitions.isEmpty() && !entry.containsKey("first_ms") && !entry.containsKey("last_ms");
    }
  }

  private static Properties entry(Set<Partition> partitions) {
    List<String> encoded = new ArrayList<>();
    for (Partition partition : partitions) encoded.add(partition.metric().name() + ":" + partition.hour());
    Collections.sort(encoded);
    var result = new Properties();
    result.setProperty("hours", String.join(",", encoded));
    return result;
  }

  private record Stamp(long size, String modified, String fileKey, int crc) {

    static Stamp read(Path path) throws IOException {
      var attributes = Files.readAttributes(path, BasicFileAttributes.class);
      long size = attributes.size();
      if (size < 13 || size > MAX_FILE_BYTES)
        throw new IOException("Invalid Xiaomi input size");
      try (var file = new RandomAccessFile(path.toFile(), "r")) {
        if (file.length() != size)
          throw new IOException("Xiaomi input size changed while reading");
        file.seek(size - Integer.BYTES);
        return new Stamp(size, attributes.lastModifiedTime().toString(), Objects.toString(attributes.fileKey(), ""), file.readInt());
      }
    }

    String key() {
      return size + "/" + modified + "/" + fileKey + "/" + Integer.toUnsignedString(crc);
    }
  }
}
