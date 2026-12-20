package xy.hrvapp;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import xy.hrvapp.coospo.CoospoCollectorService;

public final class CollectionBootReceiver extends BroadcastReceiver {

  @Override
  public void onReceive(Context context, Intent intent) {
    String action = intent.getAction();
    if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
      HourlyCollection.schedule(context, Intent.ACTION_BOOT_COMPLETED.equals(action));
      CoospoCollectorService.resumeAfterBoot(context);
      ParquetExportService.schedule(context);
    }
  }
}
