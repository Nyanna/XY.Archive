package xy.hrvapp.upload;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.FileObserver;
import android.util.Log;
import androidx.annotation.NonNull;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import okhttp3.OkHttpClient;

public final class B2UploadWorker extends Worker {
  private static final String TAG = "B2Upload";
  private static final String WORK = "parquet-b2-upload";
  private static final String CREDENTIALS = "b2-credentials.env";
  private static final AtomicLong CONFIG_REVISION = new AtomicLong();
  private static final OkHttpClient HTTP = new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).callTimeout(90, TimeUnit.SECONDS).build();
  private volatile B2Client active;

  public B2UploadWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
    super(context, parameters);
  }

  public static void enqueue(Context context) {
    try {
      if (!Files.isRegularFile(credentialsPath(context), LinkOption.NOFOLLOW_LINKS)) {
        Log.d(TAG, "Parquet upload not scheduled: no local B2 configuration");
        return;
      }
      var request = new OneTimeWorkRequest.Builder(B2UploadWorker.class).setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES).build();
      WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request);
      Log.d(TAG, "Parquet upload enqueued");
    } catch (RuntimeException e) {
      Log.w(TAG, "Could not schedule Parquet upload", e);
    }
  }

  @SuppressWarnings("deprecation")
  public static FileObserver watchConfiguration(Context context) {
    var observer = new FileObserver(context.getNoBackupFilesDir().getAbsolutePath(),
        FileObserver.CLOSE_WRITE | FileObserver.MOVED_TO | FileObserver.MOVED_FROM | FileObserver.DELETE) {
      @Override
      public void onEvent(int event, String path) {
        if (CREDENTIALS.equals(path)) {
          CONFIG_REVISION.incrementAndGet();
          enqueue(context);
        }
      }
    };
    observer.startWatching();
    return observer;
  }

  private static Path credentialsPath(Context context) {
    return context.getNoBackupFilesDir().toPath().resolve(CREDENTIALS);
  }

  @NonNull
  @Override
  public Result doWork() {
    Context context = getApplicationContext();
    long revision = CONFIG_REVISION.get();
    B2Credentials credentials;
    try {
      Path path = credentialsPath(context);
      if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
        return Result.success();
      credentials = B2Credentials.read(path);
    } catch (NoSuchFileException e) {
      return Result.success();
    } catch (IllegalArgumentException e) {
      Log.w(TAG, e.getMessage());
      return Result.failure();
    } catch (IOException e) {
      Log.w(TAG, "Could not read local B2 configuration");
      return Result.retry();
    }
    BatteryManager battery = context.getSystemService(BatteryManager.class);
    ConnectivityManager connectivity = context.getSystemService(ConnectivityManager.class);
    B2Client.Guard guard = () -> {
      if (isStopped() || revision != CONFIG_REVISION.get())
        throw new IOException("Upload stopped");
      int percent = battery == null ? -1 : battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
      if (percent < 50 || percent > 100)
        throw new Deferred("battery below 50% or unavailable");
      NetworkCapabilities network = connectivity == null ? null : connectivity.getNetworkCapabilities(connectivity.getActiveNetwork());
      if (network == null || !network.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
        throw new Deferred("no validated internet connection");
    };
    try {
      guard.check();
      Log.i(TAG, "Parquet synchronization started");
      B2Client client = new B2Client(HTTP, credentials, guard);
      active = client;
      int uploaded = HiveUpload.sync(context.getNoBackupFilesDir().toPath().resolve("parquet"), client, guard);
      Log.i(TAG, "Parquet synchronization finished; uploaded " + uploaded + " files");
      return Result.success();
    } catch (Deferred | B2Client.HttpFailure e) {
      Log.w(TAG, e.getMessage());
      if (e instanceof B2Client.HttpFailure failure && !failure.retryable())
        return Result.failure();
      return Result.retry();
    } catch (B2Client.ConfigurationFailure e) {
      Log.w(TAG, e.getMessage());
      return Result.failure();
    } catch (IOException e) {
      if (revision != CONFIG_REVISION.get())
        return Result.success();
      Log.w(TAG, "Parquet synchronization interrupted; will retry");
      return Result.retry();
    } finally {
      active = null;
    }
  }

  @Override
  public void onStopped() {
    B2Client client = active;
    if (client != null)
      client.cancel();
  }

  private static final class Deferred extends IOException {

    Deferred(String reason) {
      super("Parquet upload deferred: " + reason);
    }
  }
}
