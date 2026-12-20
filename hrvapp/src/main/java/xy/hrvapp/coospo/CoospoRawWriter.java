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

final class CoospoRawWriter {
  private static final int SYNC_SECONDS = 30;
  private static final ScheduledThreadPoolExecutor IO = new ScheduledThreadPoolExecutor(1, task -> new Thread(task, "coospo-archive"));

  static {
    IO.setRemoveOnCancelPolicy(true);
  }
  private final Semaphore slots = new Semaphore(256);
  private final Handler main;
  private final Consumer<CoospoRawWriter> onError;
  private CoospoRawArchive archive;
  private ScheduledFuture<?> pendingSync;
  private boolean failed;

  CoospoRawWriter(File path, Handler main, Consumer<CoospoRawWriter> onReady, Consumer<CoospoRawWriter> onError) {
    this.main = main;
    this.onError = onError;
    IO.execute(() -> {
      try {
        archive = new CoospoRawArchive(path);
        main.post(() -> onReady.accept(this));
      } catch (IOException e) {
        fail(e);
      }
    });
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
