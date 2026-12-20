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
import android.util.Log;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import xy.hrvapp.coospo.CoospoExport;
import xy.hrvapp.export.HourlyHive;
import xy.hrvapp.xiaomi.XiaomiExport;

public final class ParquetExportService extends JobService {
  private static final int JOB_ID = 3;
  private static final ExecutorService IO = Executors.newSingleThreadExecutor(task -> new Thread(task, "parquet-export"));
  private final Handler main = new Handler(Looper.getMainLooper());
  private Run active;

  static void schedule(Context context) {
    JobScheduler scheduler = context.getSystemService(JobScheduler.class);
    if (scheduler.getPendingJob(JOB_ID) != null)
      return;
    var job = new JobInfo.Builder(JOB_ID, new ComponentName(context, ParquetExportService.class))
        .setPeriodic(TimeUnit.MINUTES.toMillis(90), TimeUnit.MINUTES.toMillis(15))
        .setRequiresBatteryNotLow(true)
        .setRequiresStorageNotLow(true)
        .setPersisted(true)
        .build();
    if (scheduler.schedule(job) != JobScheduler.RESULT_SUCCESS)
      Log.w("ParquetExport", "Could not schedule Parquet export");
  }

  private static boolean hasBattery(Context context) {
    BatteryManager battery = context.getSystemService(BatteryManager.class);
    int percent = battery == null ? -1 : battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    return percent > 50 && percent <= 100;
  }

  @Override
  public boolean onStartJob(JobParameters params) {
    if (active != null || !hasBattery(this))
      return false;
    Run run = new Run(params);
    active = run;
    Context app = getApplicationContext();
    IO.execute(() -> {
      try {
        BooleanSupplier allowed = () -> !run.stopped && hasBattery(app);
        HourlyHive.check(allowed);
        Path root = app.getNoBackupFilesDir().toPath();
        var hive = new HourlyHive(root.resolve("parquet"), allowed);
        export("Coospo", () -> CoospoExport.run(app.getFilesDir(), root.resolve("parquet-state/coospo"), hive));
        export("Xiaomi", () -> XiaomiExport.run(root.resolve("xiaomi-band-9"), root.resolve("parquet-state/xiaomi"), hive));
      } catch (CancellationException ignored) {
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

  private static void export(String source, Export operation) {
    try {
      operation.run();
    } catch (CancellationException e) {
      throw e;
    } catch (IOException | RuntimeException | LinkageError e) {
      Log.w("ParquetExport", source + " export failed; input retained for retry", e);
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
