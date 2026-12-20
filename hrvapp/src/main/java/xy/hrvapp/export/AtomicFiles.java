package xy.hrvapp.export;

import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Properties;

public final class AtomicFiles {

  private AtomicFiles() {
  }

  public static void directory(Path path) throws IOException {
    if (Files.isDirectory(path))
      return;
    directory(path.getParent());
    try {
      Files.createDirectory(path);
    } catch (FileAlreadyExistsException e) {
      if (!Files.isDirectory(path))
        throw e;
    }
    syncDirectory(path.getParent());
  }

  public static void replace(Path path, Write write) throws IOException {
    directory(path.getParent());
    Path temp = Files.createTempFile(path.getParent(), ".export-", ".tmp");
    try {
      write.to(temp);
      try (var file = new RandomAccessFile(temp.toFile(), "rw")) {
        file.getFD().sync();
      }
      move(temp, path);
    } finally {
      Files.deleteIfExists(temp);
    }
  }

  public static void move(Path from, Path to) throws IOException {
    if (!from.getParent().equals(to.getParent()))
      throw new IllegalArgumentException("Atomic move requires the same directory");
    Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    syncDirectory(to.getParent());
  }

  public static void delete(Path path) throws IOException {
    if (Files.deleteIfExists(path))
      syncDirectory(path.getParent());
  }

  private static void syncDirectory(Path path) throws IOException {
    try {
      var fd = Os.open(path.toString(), OsConstants.O_RDONLY, 0);
      try {
        Os.fsync(fd);
      } finally {
        Os.close(fd);
      }
    } catch (ErrnoException e) {
      throw new IOException("Could not sync export directory", e);
    }
  }

  public static Properties load(Path path) throws IOException {
    var result = new Properties();
    if (Files.exists(path))
      try (InputStream input = Files.newInputStream(path)) {
        result.load(input);
      }
    return result;
  }

  public static void store(Path path, Properties properties) throws IOException {
    replace(path, temp -> {
      try (var output = Files.newOutputStream(temp)) {
        properties.store(output, null);
      }
    });
  }

  @FunctionalInterface
  public interface Write {

    void to(Path path) throws IOException;
  }
}
