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

    record Result(int available, int saved, int skipped) {}

    Result fetch(Source source, Instant now) throws XiaomiFetchException {
        return fetch(source, now, ignored -> {});
    }

    Result fetch(Source source, Instant now, Consumer<String> trace) throws XiaomiFetchException {
        Set<ActivityFile.Id> ids = new LinkedHashSet<>();
        Set<ActivityFile.Id> saved = new LinkedHashSet<>();
        Phase phase = Phase.FILE_LIST;
        try {
            collect(ids, source.listToday());
            collect(ids, source.listPast());
            trace.accept("Activity files listed count=" + ids.size());
            Instant refreshCutoff = now.minus(REFRESH_WINDOW);
            for (var requested : ids) {
                phase = Phase.FILE_STORAGE;
                if (saved.contains(requested) || alreadyArchived(requested, refreshCutoff)) {
                    continue;
                }
                phase = Phase.FILE_TRANSFER;
                byte[] data = source.fetch(requested);
                phase = Phase.FILE_INTEGRITY;
                var received = ActivityFile.verify(data);
                phase = Phase.FILE_STORAGE;
                if (!received.isHeartRateOrSleep() || saved.contains(received) || alreadyArchived(received, refreshCutoff)) {
                    continue;
                }
                store(path(received), data);
                saved.add(received);
                trace.accept("Activity file saved count=" + saved.size() + " bytes=" + data.length);
            }
            return new Result(ids.size(), saved.size(), ids.size() - saved.size());
        } catch (IOException | SecurityException e) {
            throw new XiaomiFetchException(phase, saved.size(), e);
        }
    }

    private boolean alreadyArchived(ActivityFile.Id id, Instant refreshCutoff) {
        return id.timestamp().isBefore(refreshCutoff) && Files.isRegularFile(path(id));
    }

    private Path path(ActivityFile.Id id) {
        return directory.resolve(id.date().toString()).resolve(id.hex() + ".bin");
    }

    private static void collect(Set<ActivityFile.Id> ids, byte[] list) throws IOException {
        if (list.length % ActivityFile.ID_LENGTH != 0) {
            throw new IOException("Invalid activity file list length");
        }
        for (int i = 0; i < list.length; i += ActivityFile.ID_LENGTH) {
            var id = ActivityFile.Id.parse(list, i);
            if (id != null && id.isHeartRateOrSleep()) {
                ids.add(id);
            }
        }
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
