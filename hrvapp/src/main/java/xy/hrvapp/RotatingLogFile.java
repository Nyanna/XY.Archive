package xy.hrvapp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

public final class RotatingLogFile {
  private final Path file;
  private final long limit;

  public RotatingLogFile(Path file, long limit) {
    this.file = file;
    this.limit = limit;
  }

  public void append(String line) throws IOException {
    byte[] bytes = line.getBytes(StandardCharsets.UTF_8);
    if (bytes.length > limit)
      throw new IOException("Diagnostic log entry exceeds file size limit");
    Files.createDirectories(file.getParent());
    if (Files.exists(file) && Files.size(file) + bytes.length > limit)
      Files.move(file, file.resolveSibling(file.getFileName() + ".1"), StandardCopyOption.REPLACE_EXISTING);
    Files.write(file, bytes, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
  }
}
