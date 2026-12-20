package xy.hrvapp;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import xy.hrvapp.xiaomi.XiaomiBand9Connector;

public final class HourlyCollectionService extends JobService {
  private final Handler main = new Handler(Looper.getMainLooper());
  private Run active;

  @Override
  public boolean onStartJob(JobParameters params) {
    if (active != null || !HourlyCollection.enabled(this))
      return false;
    HourlyCollection.recordStart(this);
    var connector = new XiaomiBand9Connector(this);
    boolean configured = connector.hasConfiguration();
    if (!configured || !BackgroundChecks.hasBluetoothPermission(this)) {
      HourlyCollection.recordResult(this, getString(!configured ? R.string.hourly_needs_configuration : R.string.hourly_needs_permission));
      return false;
    }
    var run = new Run(params);
    var attempt = CollectionWork.SHARED.startScheduled(() -> {
      if (run.signal.isCanceled() || !HourlyCollection.enabled(this))
        return null;
      return CollectionWork.fetch(getApplicationContext(), connector, run.signal);
    });
    run.owner = attempt.owner();
    active = run;
    attempt.result().thenAccept(result -> main.post(() -> finish(run, result)));
    return true;
  }

  @Override
  public boolean onStopJob(JobParameters params) {
    if (active != null && active.params.getJobId() == params.getJobId())
      cancelActive(stopMessage(params));
    return false;
  }

  @Override
  public void onDestroy() {
    cancelActive(R.string.hourly_stopped);
    super.onDestroy();
  }

  private void finish(Run run, String result) {
    if (active != run)
      return;
    active = null;
    if (HourlyCollection.enabled(this))
      HourlyCollection.recordResult(this, result != null ? result : getString(R.string.hourly_stopped));
    jobFinished(run.params, false);
  }

  private void cancelActive(int message) {
    if (active != null) {
      Run run = active;
      active = null;
      if (run.owner != null) {
        run.signal.cancel();
        run.owner.interrupt();
      }
      if (HourlyCollection.enabled(this))
        HourlyCollection.recordResult(this, getString(message));
    }
  }

  private static int stopMessage(JobParameters params) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
      return switch(params.getStopReason()) {
        case JobParameters.STOP_REASON_TIMEOUT ->
          R.string.hourly_stopped_timeout;
        case JobParameters.STOP_REASON_BACKGROUND_RESTRICTION, JobParameters.STOP_REASON_APP_STANDBY, JobParameters.STOP_REASON_QUOTA ->
          R.string.hourly_stopped_background_limit;
        default ->
          R.string.hourly_stopped;
      };
    return R.string.hourly_stopped;
  }

  private static final class Run {
    final JobParameters params;
    final CancellationSignal signal = new CancellationSignal();
    Thread owner;

    Run(JobParameters params) {
      this.params = params;
    }
  }
}
