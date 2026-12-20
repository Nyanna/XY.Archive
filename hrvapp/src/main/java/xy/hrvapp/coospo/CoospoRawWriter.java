package xy.hrvapp.coospo;

import android.os.Handler;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.CancellationException;
import xy.hrvapp.export.AtomicFiles;

final class CoospoRawWriter {
  private static final int SYNC_SECONDS = 30;
  private static final ScheduledThreadPoolExecutor IO = new ScheduledThreadPoolExecutor(1, task -> new Thread(task, "coospo-archive"));

  static {
    IO.setRemoveOnCancelPolicy(true);
  }
  private final Semaphore slots = new Semaphore(256);
  private static CoospoRawWriter current;
  private final File path;
  private final Handler main;
  private final Consumer<CoospoRawWriter> onError;
  private CoospoRawArchive archive;
  private ScheduledFuture<?> pendingSync;
  private boolean failed;

  CoospoRawWriter(File path, Handler main, Consumer<CoospoRawWriter> onReady, Consumer<CoospoRawWriter> onError) {
    this.path = path;
    this.main = main;
    this.onError = onError;
    IO.execute(() -> {
      try {
        archive = new CoospoRawArchive(path);
        current = this;
        main.post(() -> onReady.accept(this));
      } catch (IOException e) {
        fail(e);
      }
    });
  }

  static Path snapshot(File path) throws IOException {
    try {
      return IO.submit(() -> rotate(path)).get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new CancellationException();
    } catch (ExecutionException e) {
      if (e.getCause() instanceof IOException failure)
        throw failure;
      throw new IOException("Could not rotate Coospo input", e.getCause());
    }
  }

  private static Path rotate(File path) throws IOException {
    Path live = path.toPath();
    Path parent = live.getParent();
    if (!Files.isDirectory(parent))
      return null;
    try (var pending = Files.newDirectoryStream(parent, "pending-*.hrv")) {
      for (Path existing : pending) return existing;
    }
    if (!Files.isRegularFile(live))
      return null;
    CoospoRawWriter writer = current != null && current.path.equals(path) ? current : null;
    if (writer == null)
      CoospoRawArchive.recoverTail(path);
    else
      try {
        writer.archive.sync();
      } catch (IOException e) {
        writer.fail(e);
        throw e;
      }
    if (Files.size(live) <= Integer.BYTES)
      return null;
    Path pending = parent.resolve("pending-" + UUID.randomUUID() + ".hrv");
    if (writer == null)
      AtomicFiles.move(live, pending);
    else
      try {
        writer.detachArchive().close();
        AtomicFiles.move(live, pending);
      } finally {
        try {
          writer.archive = new CoospoRawArchive(path);
          current = writer;
        } catch (IOException e) {
          writer.fail(e);
          throw e;
        }
      }
    return pending;
  }

  boolean append(long timestampMillis, byte[] payload) {
    if (!slots.tryAcquire()) {
      Log.e("CoospoRawWriter", "Coospo archive queue is full");
      onError.accept(this);
      return false;
    }
    IO.execute(() -> {
      try {
        if (archive != null) {
          archive.append(timestampMillis, payload);
          if (pendingSync == null)
            pendingSync = IO.schedule(this::sync, SYNC_SECONDS, TimeUnit.SECONDS);
        }
      } catch (IOException e) {
        fail(e);
      } finally {
        slots.release();
      }
    });
    return true;
  }

  void close(Consumer<Boolean> onClosed) {
    IO.execute(() -> {
      boolean success;
      try {
        CoospoRawArchive toClose = detachArchive();
        if (toClose != null)
          toClose.close();
        success = !failed;
      } catch (IOException e) {
        fail(e);
        success = false;
      }
      if (onClosed != null) {
        boolean saved = success;
        main.post(() -> onClosed.accept(saved));
      }
    });
  }

  private void sync() {
    pendingSync = null;
    try {
      archive.sync();
    } catch (IOException e) {
      fail(e);
    }
  }

  private CoospoRawArchive detachArchive() {
    if (pendingSync != null) {
      pendingSync.cancel(false);
      pendingSync = null;
    }
    CoospoRawArchive previous = archive;
    archive = null;
    if (current == this)
      current = null;
    return previous;
  }

  private void fail(IOException error) {
    failed = true;
    CoospoRawArchive brokenArchive = detachArchive();
    try {
      if (brokenArchive != null)
        brokenArchive.abort();
    } catch (IOException suppressed) {
      error.addSuppressed(suppressed);
    }
    Log.e("CoospoRawWriter", "Could not persist Coospo data", error);
    main.post(() -> onError.accept(this));
  }
}
