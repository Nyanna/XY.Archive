package xy.hrvapp.export;

import android.util.Log;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import xy.hrvapp.RotatingLogFile;

public final class ParquetExportLog {
  private static final String TAG = "ParquetExport";
  private final RotatingLogFile file;

  public ParquetExportLog(Path directory) {
    file = new RotatingLogFile(directory.resolve("parquet.log"), 512 * 1024);
  }

  public void debug(String message) {
    Log.d(TAG, message);
    append("DEBUG", message);
  }

  public void warn(String message, Throwable failure) {
    Log.w(TAG, message, failure);
    append("WARN", failure == null ? message : message + "\n" + Log.getStackTraceString(failure).trim());
  }

  private void append(String level, String message) {
    try {
      file.append(Instant.now() + " " + level + " " + message + "\n");
    } catch (IOException | SecurityException e) {
      Log.w(TAG, "Could not write Parquet diagnostics", e);
    }
  }
}
