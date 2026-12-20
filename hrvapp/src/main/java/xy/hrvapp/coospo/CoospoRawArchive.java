package xy.hrvapp.coospo;

import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;

final class CoospoRawArchive implements Closeable {
  static final String RELATIVE_PATH = "coospo/h9z-40647.hrv";
  static final int MAX_PAYLOAD_BYTES = 512;
  private static final int FILE_MAGIC = 0x48525631;
  private static final int FRAME_MAGIC = 0x48395a31;
  private static final int END_MAGIC = 0x48395a45;
  private static final int FRAME_OVERHEAD = 20;
  private static final int MAX_FRAME_BYTES = MAX_PAYLOAD_BYTES + FRAME_OVERHEAD;
  private final FileOutputStream file;
  private final DataOutputStream output;
  private boolean dirty;

  CoospoRawArchive(File path) throws IOException {
    File parent = path.getParentFile();
    if (parent != null && !parent.isDirectory() && !parent.mkdirs())
      throw new IOException("Could not create Coospo archive directory");
    recoverTail(path);
    file = new FileOutputStream(path, true);
    output = new DataOutputStream(new BufferedOutputStream(file));
  }

  // HRV1 file header; big-endian frame marker, Unix ms, u16 length, unchanged payload, u16 length, end marker.
  void append(long timestampMillis, byte[] payload) throws IOException {
    if (payload.length > MAX_PAYLOAD_BYTES)
      throw new IOException("BLE measurement exceeds the maximum attribute length");
    output.writeInt(FRAME_MAGIC);
    output.writeLong(timestampMillis);
    output.writeShort(payload.length);
    output.write(payload);
    output.writeShort(payload.length);
    output.writeInt(END_MAGIC);
    dirty = true;
  }

  record Frame(long timestamp, byte[] payload) {
  }

  static void checkHeader(RandomAccessFile file) throws IOException {
    if (file.readInt() != FILE_MAGIC)
      throw new IOException("Unsupported Coospo archive format");
  }

  static Frame readFrame(RandomAccessFile file) throws IOException {
    if (file.readInt() != FRAME_MAGIC)
      throw new IOException("Invalid Coospo frame marker");
    long timestamp = file.readLong();
    int length = file.readUnsignedShort();
    if (length > MAX_PAYLOAD_BYTES)
      throw new IOException("Invalid Coospo frame length");
    byte[] payload = new byte[length];
    file.readFully(payload);
    if (file.readUnsignedShort() != length || file.readInt() != END_MAGIC)
      throw new IOException("Invalid Coospo frame trailer");
    return new Frame(timestamp, payload);
  }

  void sync() throws IOException {
    if (dirty) {
      output.flush();
      file.getFD().sync();
      dirty = false;
    }
  }

  @Override
  public void close() throws IOException {
    try (FileOutputStream ignored = file) {
      sync();
    }
  }

  void abort() throws IOException {
    file.close();
  }

  static void recoverTail(File path) throws IOException {
    try (RandomAccessFile file = new RandomAccessFile(path, "rw")) {
      long size = file.length();
      if (size < Integer.BYTES) {
        file.writeInt(FILE_MAGIC);
        file.getFD().sync();
        return;
      }
      if (file.readInt() != FILE_MAGIC)
        throw new IOException("Unsupported Coospo archive format");
      if (size == Integer.BYTES)
        return;
      int tailSize = (int) Math.min(size - Integer.BYTES, MAX_FRAME_BYTES * 2L);
      long tailOffset = size - tailSize;
      byte[] bytes = new byte[tailSize];
      file.seek(tailOffset);
      file.readFully(bytes);
      ByteBuffer tail = ByteBuffer.wrap(bytes);
      for (int end = tailSize; end >= FRAME_OVERHEAD; end--) {
        if (tail.getInt(end - 4) != END_MAGIC)
          continue;
        int length = tail.getShort(end - 6) & 0xffff;
        int start = end - FRAME_OVERHEAD - length;
        if (length <= MAX_PAYLOAD_BYTES && start >= 0 && tail.getInt(start) == FRAME_MAGIC && (tail.getShort(start + 12) & 0xffff) == length) {
          if (end != tailSize)
            file.setLength(tailOffset + end);
          return;
        }
      }
      if (size - Integer.BYTES >= MAX_FRAME_BYTES)
        throw new IOException("Could not recover the Coospo archive tail");
      file.setLength(Integer.BYTES);
    }
  }
}
