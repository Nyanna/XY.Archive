package xy.hrvapp.xiaomi;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.zip.CRC32;

final class ActivityFile {
  static final int ID_LENGTH = 7;
  private static final int CRC_LENGTH = 4;
  static final int MAX_FILE_BYTES = 16 * 1024 * 1024;

  record Id(String hex, Instant timestamp, ZoneOffset offset, int flags) {

    static Id parse(byte[] bytes, int start) throws IOException {
      var input = ByteBuffer.wrap(bytes, start, ID_LENGTH).order(ByteOrder.LITTLE_ENDIAN);
      Instant timestamp = Instant.ofEpochSecond(Integer.toUnsignedLong(input.getInt()));
      int offsetQuarters = input.get();
      int version = Byte.toUnsignedInt(input.get());
      int flags = Byte.toUnsignedInt(input.get());
      if (timestamp.equals(Instant.EPOCH) && version == 0)
        return null;
      if (Math.abs(offsetQuarters) > 72)
        throw new IOException("Invalid activity file time zone");
      return new Id(toHex(bytes, start), timestamp, ZoneOffset.ofTotalSeconds(offsetQuarters * 900), flags);
    }

    byte[] bytes() {
      byte[] result = new byte[ID_LENGTH];
      for (int i = 0; i < result.length; i++) {
        result[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
      }
      return result;
    }

    LocalDate date() {
      return timestamp.atOffset(offset).toLocalDate();
    }

    boolean isHeartRateOrSleep() {
      if ((flags & 0x80) != 0)
        return false;
      int detail = flags & 3;
      return switch(flags >>> 2) {
        case 0, 3, 6 ->
          detail == 0;
        case 8 ->
          detail == 0 || detail == 1;
        default ->
          false;
      };
    }
  }
  private final ByteArrayOutputStream received = new ByteArrayOutputStream();
  private int totalChunks;
  private int nextChunk = 1;

  byte[] add(byte[] chunk) throws IOException {
    if (chunk.length <= 4)
      throw new IOException("Truncated activity chunk");
    var header = ByteBuffer.wrap(chunk).order(ByteOrder.LITTLE_ENDIAN);
    int total = Short.toUnsignedInt(header.getShort());
    int number = Short.toUnsignedInt(header.getShort());
    if (total == 0 || number != nextChunk || number > total || (totalChunks != 0 && total != totalChunks))
      throw new IOException("Unexpected activity chunk sequence");
    totalChunks = total;
    nextChunk++;
    if (chunk.length - 4 > MAX_FILE_BYTES - received.size())
      throw new IOException("Activity file is too large");
    received.write(chunk, 4, chunk.length - 4);
    if (number < total)
      return null;
    return received.toByteArray();
  }

  boolean hasHeader() {
    return received.size() >= ID_LENGTH;
  }

  Id header() {
    try {
      return Id.parse(received.toByteArray(), 0);
    } catch (IOException ignored) {
      return null;
    }
  }

  private static String toHex(byte[] bytes, int start) {
    char[] result = new char[ID_LENGTH * 2];
    for (int i = 0; i < ID_LENGTH; i++) {
      int value = bytes[start + i] & 255;
      result[i * 2] = Character.forDigit(value >>> 4, 16);
      result[i * 2 + 1] = Character.forDigit(value & 15, 16);
    }
    return new String(result);
  }

  static Id verify(byte[] file) throws IOException {
    if (file.length < 13)
      throw new IOException("Truncated activity file");
    int dataLength = file.length - CRC_LENGTH;
    var crc = new CRC32();
    crc.update(file, 0, dataLength);
    int expected = ByteBuffer.wrap(file, dataLength, CRC_LENGTH).order(ByteOrder.LITTLE_ENDIAN).getInt();
    if ((int) crc.getValue() != expected)
      throw new IOException("Activity file CRC32 mismatch");
    Id id = Id.parse(file, 0);
    if (id == null)
      throw new IOException("Missing activity file ID");
    return id;
  }
}
