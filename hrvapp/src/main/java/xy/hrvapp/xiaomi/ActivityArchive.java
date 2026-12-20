package xy.hrvapp.xiaomi;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Set;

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

    Result fetch(Source source, Instant now) throws IOException {
        Set<ActivityFile.Id> ids = new LinkedHashSet<>();
        collect(ids, source.listToday());
        collect(ids, source.listPast());
        int saved = 0;
        for (var id : ids) {
            Path target = directory.resolve(id.date().toString()).resolve(id.hex() + ".bin");
            if (id.timestamp().isBefore(now.minus(REFRESH_WINDOW)) && Files.isRegularFile(target)) {
                continue;
            }
            byte[] data = source.fetch(id);
            ActivityFile.verify(id, data);
            store(target, data);
            saved++;
        }
        return new Result(ids.size(), saved, ids.size() - saved);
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
