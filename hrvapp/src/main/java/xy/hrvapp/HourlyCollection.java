package xy.hrvapp;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.util.concurrent.TimeUnit;
import xy.hrvapp.xiaomi.XiaomiBand9Connector;

final class HourlyCollection {
  private static final int PERIODIC_JOB = 1;
  private static final int BOOT_JOB = 2;
  private static final long INTERVAL = TimeUnit.HOURS.toMillis(1);
  private static final long FLEX = TimeUnit.MINUTES.toMillis(5);
  private static final String ENABLED = "enabled";
  private static final String SCHEDULED_SINCE = "scheduled_since";
  private static final String LAST_STARTED = "last_started";
  private static final String LAST_RESULT = "last_result";
  private static final String LAST_FINISHED = "last_finished";

  private HourlyCollection() {
  }

  static SharedPreferences preferences(Context context) {
    return context.getSharedPreferences("hourly_collection", Context.MODE_PRIVATE);
  }

  static boolean enabled(Context context) {
    return preferences(context).getBoolean(ENABLED, true);
  }

  static void setEnabled(Context context, boolean enabled) {
    var editor = preferences(context).edit().putBoolean(ENABLED, enabled);
    if (!enabled)
      editor.remove(SCHEDULED_SINCE);
    editor.apply();
    if (enabled)
      schedule(context, false);
    else {
      JobScheduler scheduler = context.getSystemService(JobScheduler.class);
      scheduler.cancel(PERIODIC_JOB);
      scheduler.cancel(BOOT_JOB);
    }
  }

  static boolean isScheduled(Context context) {
    return context.getSystemService(JobScheduler.class).getPendingJob(PERIODIC_JOB) != null;
  }

  static void schedule(Context context, boolean afterBoot) {
    if (!enabled(context) || !new XiaomiBand9Connector(context).hasConfiguration())
      return;
    JobScheduler scheduler = context.getSystemService(JobScheduler.class);
    ComponentName service = new ComponentName(context, HourlyCollectionService.class);
    var prefs = preferences(context);
    boolean existing = scheduler.getPendingJob(PERIODIC_JOB) != null;
    boolean scheduled = existing || enqueue(scheduler, new JobInfo.Builder(PERIODIC_JOB, service).setPeriodic(INTERVAL, FLEX).setPersisted(true).build());
    if (scheduled && (!existing || !prefs.contains(SCHEDULED_SINCE)))
      prefs.edit().putLong(SCHEDULED_SINCE, System.currentTimeMillis()).apply();
    if (afterBoot && scheduler.getPendingJob(BOOT_JOB) == null)
      enqueue(scheduler, new JobInfo.Builder(BOOT_JOB, service).setMinimumLatency(TimeUnit.SECONDS.toMillis(1)).build());
  }

  static void recordStart(Context context) {
    preferences(context).edit().putLong(LAST_STARTED, System.currentTimeMillis()).apply();
  }

  static void recordResult(Context context, String result) {
    preferences(context).edit().putString(LAST_RESULT, result).putLong(LAST_FINISHED, System.currentTimeMillis()).apply();
  }

  static Snapshot snapshot(Context context) {
    var prefs = preferences(context);
    return new Snapshot(prefs.getLong(SCHEDULED_SINCE, 0), prefs.getLong(LAST_STARTED, 0), prefs.getLong(LAST_FINISHED, 0), prefs.getString(LAST_RESULT, null));
  }

  private static boolean enqueue(JobScheduler scheduler, JobInfo job) {
    if (scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS)
      return true;
    Log.w("HrvCollector", "Could not schedule Xiaomi collection job " + job.getId());
    return false;
  }

  record Snapshot(long scheduledSince, long started, long finished, String result) {

    boolean awaitingResult() {
      return started > finished && started >= scheduledSince;
    }

    boolean delayed(long now) {
      long reference = Math.max(scheduledSince, Math.max(started, finished));
      return reference > 0 && now - reference >= 2 * INTERVAL;
    }
  }
}
