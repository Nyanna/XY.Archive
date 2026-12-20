package xy.hrvapp;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import androidx.core.content.ContextCompat;
import xy.hrvapp.upload.B2UploadWorker;
import androidx.annotation.NonNull;
import androidx.work.Configuration;

public final class HrvApplication extends Application implements Configuration.Provider {

  @NonNull
  @Override
  public Configuration getWorkManagerConfiguration() {
    return new Configuration.Builder().setJobSchedulerJobIdRange(10_000, 10_999).build();
  }

  @Override
  public void onCreate() {
    super.onCreate();
    ContextCompat.registerReceiver(this, new BroadcastReceiver() {

      @Override
      public void onReceive(Context context, Intent intent) {
        B2UploadWorker.managedConfigurationChanged(context);
      }
    }, new IntentFilter(Intent.ACTION_APPLICATION_RESTRICTIONS_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED);
  }
}
