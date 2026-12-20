package xy.hrvapp.upload;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Map;
import java.util.TreeMap;

import okhttp3.MediaType;
import okhttp3.RequestBody;
import okio.BufferedSink;

final class HiveUpload {
  private static final MediaType PARQUET = MediaType.get("application/vnd.apache.parquet");
  private static final int BUFFER_SIZE = 64 * 1024;
  private static final String HEX = "0123456789abcdef";

  static int sync(Path root, B2Client b2, B2Client.Guard guard) throws IOException {
    if (!Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS))
      return 0;
    Map<String, Path> files = new TreeMap<>();
    Files.walkFileTree(root, new SimpleFileVisitor<>() {
      @Override
      public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
        guard.check();
        return FileVisitResult.CONTINUE;
      }

      @Override
      public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
        guard.check();
        if (attrs.isRegularFile() && file.getFileName().toString().endsWith(".parquet"))
          files.put(root.relativize(file).toString(), file);
        return FileVisitResult.CONTINUE;
      }

      @Override
      public FileVisitResult visitFileFailed(Path file, IOException error) throws IOException {
        if (error instanceof NoSuchFileException)
          return FileVisitResult.CONTINUE;
        throw error;
      }
    });
    if (files.isEmpty())
      return 0;
    String prefix = b2.prefix();
    Map<String, Path> objects = new TreeMap<>();
    files.forEach((name, file) -> objects.put(prefix + name, file));
    Map<String, Long> sizes = b2.listSizes(objects.keySet());
    int uploaded = 0;
    for (var entry : objects.entrySet()) {
      guard.check();
      FileChannel snapshot;
      try {
        snapshot = FileChannel.open(entry.getValue(), StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS);
      } catch (NoSuchFileException ignored) {
        continue;
      }
      try (snapshot) {
        long length = snapshot.size();
        if (length == sizes.getOrDefault(entry.getKey(), -1L))
          continue;
        b2.upload(entry.getKey(), sha1(snapshot, guard), body(snapshot, length, guard));
        uploaded++;
      }
    }
    return uploaded;
  }

  private static String sha1(FileChannel file, B2Client.Guard guard) throws IOException {
    MessageDigest digest;
    try {
      digest = MessageDigest.getInstance("SHA-1");
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-1 unavailable", e);
    }
    transfer(file, guard, digest::update);
    StringBuilder hash = new StringBuilder(40);
    for (byte value : digest.digest())
      hash.append(HEX.charAt((value & 0xff) >>> 4)).append(HEX.charAt(value & 15));
    return hash.toString();
  }

  private static RequestBody body(FileChannel file, long length, B2Client.Guard guard) {
    return new RequestBody() {
      @Override public MediaType contentType() { return PARQUET; }
      @Override public long contentLength() { return length; }
      @Override public boolean isOneShot() { return true; }

      @Override
      public void writeTo(BufferedSink sink) throws IOException {
        file.position(0);
        transfer(file, guard, sink::write);
      }
    };
  }

  private static void transfer(FileChannel file, B2Client.Guard guard, Chunk sink) throws IOException {
    byte[] bytes = new byte[BUFFER_SIZE];
    ByteBuffer buffer = ByteBuffer.wrap(bytes);
    while (true) {
      guard.check();
      int count = file.read(buffer);
      if (count < 0)
        return;
      sink.write(bytes, 0, count);
      buffer.clear();
    }
  }

  @FunctionalInterface private interface Chunk {
    void write(byte[] bytes, int offset, int count) throws IOException;
  }
}
