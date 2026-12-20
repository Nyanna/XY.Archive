package xy.hrvapp.xiaomi;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import xy.hrvapp.RotatingLogFile;

final class XiaomiDiagnosticLog {
    private static final long MAX_BYTES = 512 * 1024;
    private static final AtomicInteger DROPPED = new AtomicInteger();
    private static final ThreadPoolExecutor WRITER = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(512), task -> {
                var thread = new Thread(task, "xiaomi-diagnostic-log");
                thread.setDaemon(true);
                return thread;
            });

    private final RotatingLogFile file;

    XiaomiDiagnosticLog(Path directory) {
        this(directory, MAX_BYTES);
    }

    XiaomiDiagnosticLog(Path directory, long limit) {
        file = new RotatingLogFile(directory.resolve("xiaomi.log"), limit);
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
        file.append(line);
    }
}
