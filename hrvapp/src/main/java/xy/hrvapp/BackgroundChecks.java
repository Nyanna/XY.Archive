package xy.hrvapp;

import android.Manifest;
import android.app.ActivityManager;
import android.app.usage.UsageStatsManager;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.PowerManager;
import java.util.ArrayList;
import java.util.List;

final class BackgroundChecks {

  private BackgroundChecks() {
  }

  static boolean hasBluetoothPermission(Context context) {
    return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
  }

  static List<String> warnings(Context context) {
    var messages = new ArrayList<String>();
    if (hasBluetoothPermission(context) && !bluetoothEnabled(context))
      messages.add(context.getString(R.string.collection_bluetooth_unavailable));
    var activity = context.getSystemService(ActivityManager.class);
    var usage = context.getSystemService(UsageStatsManager.class);
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && activity != null && activity.isBackgroundRestricted())
      messages.add(context.getString(R.string.background_restricted));
    else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && usage != null && usage.getAppStandbyBucket() >= UsageStatsManager.STANDBY_BUCKET_RARE)
      messages.add(context.getString(R.string.background_standby_limited));
    var power = context.getSystemService(PowerManager.class);
    if (power != null && !isIgnoringBatteryOptimizations(context))
      messages.add(context.getString(R.string.background_battery_optimized));
    if (power != null && power.isPowerSaveMode())
      messages.add(context.getString(R.string.background_battery_saver));
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !context.getPackageManager().isAutoRevokeWhitelisted())
      messages.add(context.getString(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ? R.string.background_unused_app_pause : R.string.background_unused_app_permissions));
    return messages;
  }

  static boolean isIgnoringBatteryOptimizations(Context context) {
    var power = context.getSystemService(PowerManager.class);
    return power != null && power.isIgnoringBatteryOptimizations(context.getPackageName());
  }

  private static boolean bluetoothEnabled(Context context) {
    var manager = context.getSystemService(BluetoothManager.class);
    var adapter = manager == null ? null : manager.getAdapter();
    try {
      return adapter != null && adapter.isEnabled();
    } catch (SecurityException e) {
      return false;
    }
  }
}
