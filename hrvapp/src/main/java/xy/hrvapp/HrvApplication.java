package xy.hrvapp;

import android.app.Application;
import android.os.FileObserver;
import androidx.annotation.NonNull;
import androidx.work.Configuration;
import xy.hrvapp.upload.B2UploadWorker;

public final class HrvApplication extends Application implements Configuration.Provider {
  private FileObserver uploadConfiguration;

  @NonNull
  @Override
  public Configuration getWorkManagerConfiguration() {
    return new Configuration.Builder().setJobSchedulerJobIdRange(10_000, 11_000).build();
  }

  @Override
  public void onCreate() {
    super.onCreate();
    uploadConfiguration = B2UploadWorker.watchConfiguration(this);
  }
}
