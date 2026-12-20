package xy.hrvapp.coospo;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.StringJoiner;
import xy.hrvapp.export.AtomicFiles;
import xy.hrvapp.export.HourlyHive;
import xy.hrvapp.export.HourlyHive.Changes;
import xy.hrvapp.export.HourlyHive.Metric;
import xy.hrvapp.export.HourlyHive.Partition;
import xy.hrvapp.export.HourlyHive.Row;
import xy.hrvapp.export.ParquetExportLog;

public final class CoospoExport {
  private static final int FRAMES_PER_COMMIT = 4096;

  private CoospoExport() {
  }

  public static void run(File files, Path stateRoot, HourlyHive hive, ParquetExportLog log) throws IOException {
    hive.check();
    Path pending = CoospoRawWriter.snapshot(new File(files, CoospoRawArchive.RELATIVE_PATH));
    if (pending == null) {
      log.debug("Coospo: no raw input to convert");
      return;
    }
    String batch = pending.getFileName().toString();
    Path state = stateRoot.resolve("progress.properties");
    Properties progress = AtomicFiles.load(state);
    Packet last = loadPacket(progress);
    try (var input = new RandomAccessFile(pending.toFile(), "r")) {
      CoospoRawArchive.checkHeader(input);
      long offset = batch.equals(progress.getProperty("batch")) ? Long.parseLong(progress.getProperty("offset")) : input.getFilePointer();
      long end = input.length();
      if (offset < input.getFilePointer() || offset > end)
        throw new IOException("Invalid Coospo export offset");
      log.debug("Coospo: converting raw archive (offset=" + offset + ", bytes=" + end + ")");
      input.seek(offset);
      while (offset < end) {
        hive.check();
        var changes = new Changes();
        Packet publishedTail = last;
        for (int count = 0; count < FRAMES_PER_COMMIT && offset < end; count++) {
          String owner = batch + ":" + offset;
          CoospoRawArchive.Frame frame = CoospoRawArchive.readFrame(input);
          offset = input.getFilePointer();
          HeartRateMeasurement data = HeartRateMeasurement.decode(frame.timestamp(), frame.payload());
          if (data == null)
            continue;
          changes.add(Metric.HEART_RATE, new Row(frame.timestamp(), data.beatsPerMinute(), owner, 0));
          List<Integer> intervals = new ArrayList<>();
          for (int rr : data.rrIntervalsMillis()) {
            if (rr > 0)
              intervals.add(rr);
          }
          if (intervals.isEmpty())
            continue;
          Long gap = last == null ? null : Math.max(0, frame.timestamp() - last.timestamp());
          if (last != null) {
            // A tail published by an earlier commit can move when its next packet arrives.
            if (last == publishedTail)
              for (long beat : last.beats(null)) changes.remove(Partition.of(Metric.RR_INTERVAL, beat), last.owner());
            emit(changes, last, gap);
          }
          last = new Packet(frame.timestamp(), intervals, owner, gap);
        }
        if (last != publishedTail)
          emit(changes, last, null);
        hive.apply("coospo", changes);
        save(state, batch, offset, last);
      }
    }
    AtomicFiles.delete(pending);
    log.debug("Coospo: raw archive converted and checkpointed");
  }

  private static void emit(Changes changes, Packet packet, Long nextGap) {
    long[] beats = packet.beats(nextGap);
    for (int i = 0; i < beats.length; i++) changes.add(Metric.RR_INTERVAL, new Row(beats[i], packet.intervals().get(i), packet.owner(), i));
  }

  private static Packet loadPacket(Properties state) {
    String owner = state.getProperty("last.owner");
    if (owner == null)
      return null;
    var rr = new ArrayList<Integer>();
    for (String value : state.getProperty("last.rr").split(",")) rr.add(Integer.valueOf(value));
    String gap = state.getProperty("last.gap");
    return new Packet(Long.parseLong(state.getProperty("last.time")), rr, owner, gap == null ? null : Long.valueOf(gap));
  }

  private static void save(Path state, String batch, long offset, Packet tail) throws IOException {
    var progress = new Properties();
    progress.setProperty("batch", batch);
    progress.setProperty("offset", Long.toString(offset));
    if (tail != null) {
      progress.setProperty("last.owner", tail.owner());
      progress.setProperty("last.time", Long.toString(tail.timestamp()));
      var rr = new StringJoiner(",");
      for (Integer interval : tail.intervals()) rr.add(interval.toString());
      progress.setProperty("last.rr", rr.toString());
      if (tail.previousGap() != null)
        progress.setProperty("last.gap", tail.previousGap().toString());
    }
    AtomicFiles.store(state, progress);
  }

  private record Packet(long timestamp, List<Integer> intervals, String owner, Long previousGap) {

    long[] beats(Long nextGap) {
      return BeatTimes.reconstruct(timestamp, intervals, previousGap, nextGap);
    }
  }
}
