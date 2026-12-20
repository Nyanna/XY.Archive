package xy.hrvapp.xiaomi;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.CRC32;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

public final class ActivityArchiveTest {
    private static final Instant NOW = Instant.parse("2026-03-26T01:00:00Z");

    @Rule
    public final TemporaryFolder temporary = new TemporaryFolder();

    @Test
    public void fetchesMissingOldFileAndRefreshesAtExactly36Hours() throws IOException {
        Path root = temporary.getRoot().toPath();
        var archive = new ActivityArchive(root);
        var recent = id(NOW.minus(Duration.ofHours(36)), 0);
        var existingOld = id(recent.timestamp().minusSeconds(1), 0x20);
        var missingOld = id(NOW.minus(Duration.ofDays(3)), 0x0c);
        var workout = id(NOW, 0x80);
        write(root, existingOld, file(existingOld, 10));
        write(root, recent, file(recent, 10));
        var source = new FakeSource(ids(recent, workout), ids(recent, existingOld, missingOld));

        assertEquals(new ActivityArchive.Result(3, 2, 1), archive.fetch(source, NOW));
        assertEquals(List.of(recent, missingOld), source.requests);
        assertArrayEquals(file(recent, 20), Files.readAllBytes(path(root, recent)));
        assertArrayEquals(file(existingOld, 10), Files.readAllBytes(path(root, existingOld)));
        assertArrayEquals(file(missingOld, 20), Files.readAllBytes(path(root, missingOld)));
        assertFalse(Files.exists(path(root, workout)));
    }

    @Test
    public void failedDownloadNeverReplacesPreviousFile() throws IOException {
        Path root = temporary.getRoot().toPath();
        var id = id(NOW, 0);
        byte[] old = file(id, 10);
        write(root, id, old);
        var archive = new ActivityArchive(root);
        var source = new FakeSource(ids(id), new byte[0]);
        source.response = file(id, 20);
        source.response[8] ^= 1;
        assertThrows(IOException.class, () -> archive.fetch(source, NOW));
        assertArrayEquals(old, Files.readAllBytes(path(root, id)));
        source.response = file(id(NOW, 0x20), 20);
        assertThrows(IOException.class, () -> archive.fetch(source, NOW));
        assertArrayEquals(old, Files.readAllBytes(path(root, id)));
        try (var files = Files.list(path(root, id).getParent())) {
            assertEquals(1L, files.count());
        }
    }

    @Test
    public void assemblesStrictlyOrderedChunks() throws IOException {
        var id = id(NOW, 0);
        byte[] file = file(id, 80);
        byte[] first = chunk(2, 1, file, 0, 6);
        byte[] second = chunk(2, 2, file, 6, file.length - 6);
        assertThrows(IOException.class, () -> new ActivityFile().add(second));
        var assembler = new ActivityFile();
        assertNull(assembler.add(first));
        assertArrayEquals(file, assembler.add(second));
    }

    @Test
    public void dateUsesOffsetInFileId() throws IOException {
        byte[] encoded = id(Instant.parse("2026-03-26T23:59:59Z"), 0).bytes();
        encoded[4] = 4;
        assertEquals("2026-03-27", ActivityFile.Id.parse(encoded, 0).date().toString());
    }

    private static byte[] chunk(int total, int number, byte[] bytes, int offset, int length) {
        return ByteBuffer.allocate(4 + length).order(ByteOrder.LITTLE_ENDIAN)
                .putShort((short) total).putShort((short) number).put(bytes, offset, length).array();
    }

    private static Path path(Path root, ActivityFile.Id id) {
        return root.resolve(id.date().toString()).resolve(id.hex() + ".bin");
    }

    private static void write(Path root, ActivityFile.Id id, byte[] data) throws IOException {
        Files.createDirectories(path(root, id).getParent());
        Files.write(path(root, id), data);
    }

    private static byte[] file(ActivityFile.Id id, int value) {
        ByteBuffer data = ByteBuffer.allocate(13).order(ByteOrder.LITTLE_ENDIAN);
        data.put(id.bytes()).put((byte) 0).put((byte) value);
        var crc = new CRC32();
        crc.update(data.array(), 0, data.position());
        return data.putInt((int) crc.getValue()).array();
    }

    private static ActivityFile.Id id(Instant timestamp, int flags) throws IOException {
        byte[] bytes = ByteBuffer.allocate(7).order(ByteOrder.LITTLE_ENDIAN)
                .putInt((int) timestamp.getEpochSecond()).put((byte) 0).put((byte) 2).put((byte) flags).array();
        return ActivityFile.Id.parse(bytes, 0);
    }

    private static byte[] ids(ActivityFile.Id... ids) {
        var list = new ByteArrayOutputStream();
        for (var id : ids) {
            byte[] bytes = id.bytes();
            list.write(bytes, 0, bytes.length);
        }
        return list.toByteArray();
    }

    private static final class FakeSource implements ActivityArchive.Source {
        private final byte[] today;
        private final byte[] past;
        private final List<ActivityFile.Id> requests = new ArrayList<>();
        byte[] response;

        FakeSource(byte[] today, byte[] past) {
            this.today = today;
            this.past = past;
        }

        @Override
        public byte[] listToday() {
            return today;
        }

        @Override
        public byte[] listPast() {
            return past;
        }

        @Override
        public byte[] fetch(ActivityFile.Id id) {
            requests.add(id);
            return response == null ? file(id, 20) : response;
        }
    }
}
