package xy.hrvapp;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import xy.hrvapp.coospo.CoospoExport;
import xy.hrvapp.export.HourlyHive;
import xy.hrvapp.export.ParquetExportLog;
import xy.hrvapp.xiaomi.XiaomiExport;
import xy.hrvapp.upload.B2UploadWorker;

public final class ParquetExportService extends JobService {
  private static final int JOB_ID = 3;
  private static final ExecutorService IO = Executors.newSingleThreadExecutor(task -> new Thread(task, "parquet-export"));
  private final Handler main = new Handler(Looper.getMainLooper());
  private Run active;

  static void schedule(Context context) {
    JobScheduler scheduler = context.getSystemService(JobScheduler.class);
    if (scheduler.getPendingJob(JOB_ID) != null)
      return;
    var job = new JobInfo.Builder(JOB_ID, new ComponentName(context, ParquetExportService.class)).setPeriodic(TimeUnit.MINUTES.toMillis(90), TimeUnit.MINUTES.toMillis(15)).setRequiresBatteryNotLow(true).setRequiresStorageNotLow(true).setPersisted(true).build();
    if (scheduler.schedule(job) != JobScheduler.RESULT_SUCCESS) {
      Context app = context.getApplicationContext();
      IO.execute(() -> diagnostics(app).warn("Could not schedule Parquet export", null));
    }
  }

  private static ParquetExportLog diagnostics(Context app) {
    return new ParquetExportLog(app.getNoBackupFilesDir().toPath().resolve("diagnostics"));
  }

  private static boolean hasBattery(Context context) {
    BatteryManager battery = context.getSystemService(BatteryManager.class);
    int percent = battery == null ? -1 : battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    return percent > 50 && percent <= 100;
  }

  @Override
  public boolean onStartJob(JobParameters params) {
    if (active != null)
      return false;
    Context app = getApplicationContext();
    if (!hasBattery(app)) {
      IO.execute(() -> diagnostics(app).debug("Parquet export skipped: battery must be above 50%"));
      return false;
    }
    Run run = new Run(params);
    active = run;
    IO.execute(() -> {
      var log = diagnostics(app);
      log.debug("Parquet export job started");
      try {
        BooleanSupplier allowed = () -> !run.stopped && hasBattery(app);
        HourlyHive.check(allowed);
        Path root = app.getNoBackupFilesDir().toPath();
        var hive = new HourlyHive(root.resolve("parquet"), allowed, log);
        export(log, "Coospo", () -> CoospoExport.run(app.getFilesDir(), root.resolve("parquet-state/coospo"), hive, log));
        export(log, "Xiaomi", () -> XiaomiExport.run(root.resolve("xiaomi-band-9"), root.resolve("parquet-state/xiaomi"), hive, log));
        log.debug("Parquet export job finished");
        if (!run.stopped)
          B2UploadWorker.enqueue(app);
      } catch (CancellationException ignored) {
        log.debug("Parquet export job cancelled: job stopped or battery no longer above 50%");
      } finally {
        main.post(() -> {
          if (active == run) {
            active = null;
            jobFinished(run.params, false);
          }
        });
      }
    });
    return true;
  }

  private static void export(ParquetExportLog log, String source, Export operation) {
    long started = System.nanoTime();
    log.debug(source + " export started");
    try {
      operation.run();
      log.debug(source + " export pass finished after " + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) + " ms");
    } catch (CancellationException e) {
      throw e;
    } catch (IOException | RuntimeException | LinkageError e) {
      log.warn(source + " export failed; input retained for retry", e);
    }
  }

  @Override
  public boolean onStopJob(JobParameters params) {
    stop();
    return false;
  }

  @Override
  public void onDestroy() {
    stop();
    super.onDestroy();
  }

  private void stop() {
    if (active != null) {
      active.stopped = true;
      active = null;
    }
  }

  @FunctionalInterface
  private interface Export {

    void run() throws IOException;
  }

  private static final class Run {
    final JobParameters params;
    volatile boolean stopped;

    Run(JobParameters params) {
      this.params = params;
    }
  }
}
