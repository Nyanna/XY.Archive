package xy.hrvapp.xiaomi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Consumer;
import xy.hrvapp.xiaomi.XiaomiFetchException.Phase;
import java.time.LocalDate;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.net.SocketTimeoutException;

final class ActivityArchive {
  private static final Duration REFRESH_WINDOW = Duration.ofHours(36);
  private final Path directory;

  ActivityArchive(Path directory) {
    this.directory = directory;
  }

  interface Source {

    byte[] listToday() throws IOException;

    byte[] listPast() throws IOException;

    byte[] fetch(ActivityFile.Id id) throws IOException;
  }

  record Result(int available, int saved, int skipped) {
  }

  static final class Progress {
    private final Set<ActivityFile.Id> offered = new LinkedHashSet<>();
    private final Set<ActivityFile.Id> saved = new LinkedHashSet<>();
    private final Set<ActivityFile.Id> timedOut = new LinkedHashSet<>();
    private int sequence;

    int savedCount() {
      return saved.size();
    }
  }

  Result fetch(Source source, Instant now) throws XiaomiFetchException {
    return fetch(source, now, ignored -> {
    });
  }

  Result fetch(Source source, Instant now, Consumer<String> trace) throws XiaomiFetchException {
    return fetch(source, now, new Progress(), trace);
  }

  Result fetch(Source source, Instant now, Progress progress, Consumer<String> trace) throws XiaomiFetchException {
    Set<ActivityFile.Id> attempted = new LinkedHashSet<>();
    Phase phase = Phase.FILE_LIST;
    try {
      Instant refreshCutoff = now.minus(REFRESH_WINDOW);
      for (String scope : List.of("today", "past")) {
        phase = Phase.FILE_LIST;
        var offers = collect(scope.equals("today") ? source.listToday() : source.listPast(), scope, trace);
        offers.keySet().stream().filter(ActivityFile.Id::isHeartRateOrSleep).forEach(progress.offered::add);
        for (var entry : offers.entrySet()) {
          var requested = entry.getKey();
          if (!requested.isHeartRateOrSleep() || !attempted.add(requested))
            continue;
          phase = Phase.FILE_STORAGE;
          String skip = progress.timedOut.contains(requested) ? "timeout" : skipReason(requested, progress.saved, refreshCutoff);
          if (skip != null) {
            trace.accept("Activity request skipped " + describe(requested) + " reason=" + skip);
            continue;
          }
          phase = Phase.FILE_TRANSFER;
          String transfer = " list=" + scope + " seq=" + ++progress.sequence;
          trace.accept("Activity transfer request" + transfer + " offer=" + entry.getValue() + " id=" + requested.hex() + " " + describe(requested));
          byte[] data;
          try {
            data = source.fetch(requested);
          } catch (SocketTimeoutException e) {
            progress.timedOut.add(requested);
            trace.accept("Activity transfer timeout" + transfer + " id=" + requested.hex());
            throw e;
          }
          phase = Phase.FILE_INTEGRITY;
          var received = ActivityFile.verify(data);
          Integer responsePosition = offers.get(received);
          String response = "Activity transfer response" + transfer + " offer=" + (responsePosition == null ? "unlisted" : responsePosition) + " id=" + received.hex() + " " + describe(received) + " id-match=" + requested.equals(received);
          phase = Phase.FILE_STORAGE;
          skip = received.isHeartRateOrSleep() ? skipReason(received, progress.saved, refreshCutoff) : "unsupported";
          if (skip != null) {
            trace.accept(response + " outcome=" + skip);
            continue;
          }
          store(path(received), data);
          progress.saved.add(received);
          trace.accept(response + " outcome=saved");
          trace.accept("Activity file saved count=" + progress.saved.size() + " bytes=" + data.length);
        }
      }
      trace.accept("Activity files listed count=" + progress.offered.size());
      return new Result(progress.offered.size(), progress.saved.size(), Math.max(0, progress.offered.size() - progress.saved.size()));
    } catch (IOException | SecurityException e) {
      throw new XiaomiFetchException(phase, progress.saved.size(), e);
    }
  }

  static ActivityFile.Id findSleep(Source source, LocalDate date, Consumer<String> trace) throws IOException {
    var offers = collect(source.listToday(), "today", trace);
    for (var id : offers.keySet()) {
      int type = id.flags() >>> 2;
      if (id.isHeartRateOrSleep() && id.date().equals(date) && (type == 3 || type == 8))
        return id;
    }
    return null;
  }

  private String skipReason(ActivityFile.Id id, Set<ActivityFile.Id> saved, Instant refreshCutoff) {
    if (saved.contains(id))
      return "duplicate";
    return alreadyArchived(id, refreshCutoff) ? "archived" : null;
  }

  static String describe(ActivityFile.Id id) {
    int flags = id.flags();
    String category = (flags & 0x80) == 0 ? "activity" : "sport";
    return "date=" + id.date() + " category=" + category + " type=" + ((flags & 0x7f) >>> 2) + "/" + (flags & 3);
  }

  private boolean alreadyArchived(ActivityFile.Id id, Instant refreshCutoff) {
    return id.timestamp().isBefore(refreshCutoff) && Files.isRegularFile(path(id));
  }

  private Path path(ActivityFile.Id id) {
    return directory.resolve(id.date().toString()).resolve(id.hex() + ".bin");
  }

  private static Map<ActivityFile.Id, Integer> collect(byte[] list, String scope, Consumer<String> trace) throws IOException {
    if (list.length % ActivityFile.ID_LENGTH != 0)
      throw new IOException("Invalid activity file list length");
    var offers = new LinkedHashMap<ActivityFile.Id, Integer>();
    trace.accept("Activity offers list=" + scope + " count=" + list.length / ActivityFile.ID_LENGTH);
    for (int i = 0; i < list.length; i += ActivityFile.ID_LENGTH) {
      var id = ActivityFile.Id.parse(list, i);
      if (id == null)
        continue;
      int position = i / ActivityFile.ID_LENGTH + 1;
      trace.accept("Activity offer list=" + scope + " offer=" + position + " id=" + id.hex() + " " + describe(id) + " supported=" + id.isHeartRateOrSleep());
      offers.putIfAbsent(id, position);
    }
    return offers;
  }

  private static void store(Path target, byte[] data) throws IOException {
    Files.createDirectories(target.getParent());
    Path temporary = Files.createTempFile(target.getParent(), ".incoming-", ".tmp");
    try {
      Files.write(temporary, data);
      Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    } finally {
      Files.deleteIfExists(temporary);
    }
  }
}
