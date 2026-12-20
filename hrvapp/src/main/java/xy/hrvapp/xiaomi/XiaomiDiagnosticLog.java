package xy.hrvapp.xiaomi;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

final class XiaomiDiagnosticLog {
    private static final long MAX_BYTES = 512 * 1024;
    private static final AtomicInteger DROPPED = new AtomicInteger();
    private static final ThreadPoolExecutor WRITER = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(512), task -> {
                var thread = new Thread(task, "xiaomi-diagnostic-log");
                thread.setDaemon(true);
                return thread;
            });

    private final Path directory;
    private final long limit;

    XiaomiDiagnosticLog(Path directory) {
        this(directory, MAX_BYTES);
    }

    XiaomiDiagnosticLog(Path directory, long limit) {
        this.directory = directory;
        this.limit = limit;
    }

    Consumer<String> session() {
        String id = UUID.randomUUID().toString().substring(0, 8);
        return event -> enqueue(Instant.now() + " [" + id + "] " + event + "\n");
    }

    private void enqueue(String line) {
        try {
            WRITER.execute(() -> {
                try {
                    int dropped = DROPPED.getAndSet(0);
                    if (dropped > 0) {
                        append(Instant.now() + " Dropped log entries: " + dropped + "\n");
                    }
                    append(line);
                } catch (IOException | SecurityException ignored) {
                }
            });
        } catch (RejectedExecutionException ignored) {
            DROPPED.incrementAndGet();
        }
    }

    void append(String line) throws IOException {
        byte[] bytes = line.getBytes(StandardCharsets.UTF_8);
        if (bytes.length > limit) {
            throw new IOException("Diagnostic log entry exceeds file size limit");
        }
        Files.createDirectories(directory);
        Path current = directory.resolve("xiaomi.log");
        Path previous = directory.resolve("xiaomi.log.1");
        if (Files.exists(current) && Files.size(current) + bytes.length > limit) {
            Files.move(current, previous, StandardCopyOption.REPLACE_EXISTING);
        }
        Files.write(current, bytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
    }
}
