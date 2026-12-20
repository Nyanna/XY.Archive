package xy.hrvapp.coospo;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.Arrays;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

public final class CoospoRawArchiveTest {
  @Rule
  public final TemporaryFolder folder = new TemporaryFolder();

  @Test
  public void archivesUnchangedPayloadsAndTimestampsAcrossRestarts() throws IOException {
    File path = new File(folder.getRoot(), CoospoRawArchive.RELATIVE_PATH);
    byte[] noContact = { 4, 0 };
    byte[] raw = { 16, (byte) 200, 1, 2, (byte) 255 };
    try (CoospoRawArchive archive = new CoospoRawArchive(path)) {
      archive.append(1700000000000L, noContact);
      archive.sync();
      try (DataInputStream data = readRecords(path)) {
        assertFrame(data, 1700000000000L, noContact);
        assertEquals(-1, data.read());
      }
    }
    try (CoospoRawArchive archive = new CoospoRawArchive(path)) {
      archive.append(1700000001234L, raw);
    }
    try (DataInputStream data = readRecords(path)) {
      assertFrame(data, 1700000000000L, noContact);
      assertFrame(data, 1700000001234L, raw);
      assertEquals(-1, data.read());
    }
  }

  @Test
  public void repairsTornTailAndPreservesEarlierFrames() throws IOException {
    File path = folder.newFile();
    byte[] first = new byte[CoospoRawArchive.MAX_PAYLOAD_BYTES];
    Arrays.fill(first, (byte) 0xff);
    byte[] second = new byte[CoospoRawArchive.MAX_PAYLOAD_BYTES];
    byte[] third = { 0, 75 };
    try (CoospoRawArchive archive = new CoospoRawArchive(path)) {
      archive.append(1L, first);
      archive.append(2L, second);
    }
    try (RandomAccessFile file = new RandomAccessFile(path, "rw")) {
      file.setLength(file.length() - 1);
    }
    try (CoospoRawArchive archive = new CoospoRawArchive(path)) {
      archive.append(3L, third);
    }
    try (DataInputStream data = readRecords(path)) {
      assertFrame(data, 1L, first);
      assertFrame(data, 3L, third);
      assertEquals(-1, data.read());
    }
  }

  @Test
  public void repairsAnIncompleteFirstFrame() throws IOException {
    File path = folder.newFile();
    byte[] raw = { 0, 65 };
    try (CoospoRawArchive archive = new CoospoRawArchive(path)) {
      archive.append(1L, raw);
    }
    try (RandomAccessFile file = new RandomAccessFile(path, "rw")) {
      file.setLength(file.length() - 1);
    }
    try (CoospoRawArchive archive = new CoospoRawArchive(path)) {
      archive.append(2L, raw);
    }
    try (DataInputStream data = readRecords(path)) {
      assertFrame(data, 2L, raw);
      assertEquals(-1, data.read());
    }
  }

  private static DataInputStream readRecords(File path) throws IOException {
    DataInputStream data = new DataInputStream(new FileInputStream(path));
    assertEquals(0x48525631, data.readInt());
    return data;
  }

  private static void assertFrame(DataInputStream data, long timestamp, byte[] payload) throws IOException {
    assertEquals(0x48395a31, data.readInt());
    assertEquals(timestamp, data.readLong());
    assertEquals(payload.length, data.readUnsignedShort());
    byte[] actual = new byte[payload.length];
    data.readFully(actual);
    assertArrayEquals(payload, actual);
    assertEquals(payload.length, data.readUnsignedShort());
    assertEquals(0x48395a45, data.readInt());
  }
}
