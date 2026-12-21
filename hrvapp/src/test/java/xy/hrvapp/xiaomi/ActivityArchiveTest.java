package xy.hrvapp.xiaomi;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.SocketTimeoutException;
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
import static org.junit.Assert.assertTrue;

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
    assertEquals(List.of("today", "fetch", "past", "fetch"), source.operations);
    assertArrayEquals(file(recent, 20), Files.readAllBytes(path(root, recent)));
    assertArrayEquals(file(existingOld, 10), Files.readAllBytes(path(root, existingOld)));
    assertArrayEquals(file(missingOld, 20), Files.readAllBytes(path(root, missingOld)));
    assertFalse(Files.exists(path(root, workout)));
  }

  @Test
  public void acknowledgesOnlyFilesStrictlyOlderThan21DaysAndOnlyOnce() throws IOException {
    Path root = temporary.getRoot().toPath();
    Instant cutoff = NOW.minus(Duration.ofDays(21));
    var expired = id(cutoff.minusSeconds(1), 0x21);
    var archived = id(cutoff.minusSeconds(2), 0);
    var boundary = id(cutoff, 0x0c);
    var younger = id(cutoff.plusSeconds(1), 0x80);
    write(root, archived, file(archived, 10));
    var source = new FakeSource(ids(expired, boundary, younger), ids(expired, archived, boundary));
    assertEquals(new ActivityArchive.Result(3, 2, 1), new ActivityArchive(root).fetch(source, NOW));
    assertEquals(List.of(expired, boundary), source.requests);
    assertEquals(List.of(expired, archived), source.acknowledgements);
    assertEquals(List.of("today", "fetch", "ack", "fetch", "past", "ack"), source.operations);
    assertArrayEquals(file(archived, 10), Files.readAllBytes(path(root, archived)));
    assertArrayEquals(file(expired, 20), Files.readAllBytes(path(root, expired)));
  }

  @Test
  public void archivesExpiredSportsFilesSeparatelyBeforeAcknowledgingThem() throws IOException {
    Path root = temporary.getRoot().toPath();
    var workout = id(NOW.minus(Duration.ofDays(22)), 0x80);
    var source = new FakeSource(new byte[0], ids(workout));
    assertEquals(new ActivityArchive.Result(1, 1, 0), new ActivityArchive(root).fetch(source, NOW));
    assertEquals(List.of(workout), source.acknowledgements);
    assertFalse(Files.exists(path(root, workout)));
    assertArrayEquals(file(workout, 20), Files.readAllBytes(path(root.resolve("other-activity"), workout)));
  }

  @Test
  public void acknowledgesTheArchivedResponseIdNotTheRequestedId() throws IOException {
    Path root = temporary.getRoot().toPath();
    var requested = id(NOW.minus(Duration.ofDays(23)), 0x21);
    var received = id(NOW.minus(Duration.ofDays(22)), 0);
    var source = new FakeSource(ids(requested), ids(received));
    source.response = file(received, 20);
    new ActivityArchive(root).fetch(source, NOW);
    assertEquals(List.of(received), source.acknowledgements);
    assertFalse(Files.exists(path(root, requested)));
    assertArrayEquals(source.response, Files.readAllBytes(path(root, received)));
  }

  @Test
  public void doesNotAcknowledgeAnExpiredFileWithAnInvalidLocalCopyUntilItIsReplaced() throws IOException {
    Path root = temporary.getRoot().toPath();
    var expired = id(NOW.minus(Duration.ofDays(22)), 0x21);
    var different = id(expired.timestamp(), 0);
    write(root, expired, file(different, 10));
    var archive = new ActivityArchive(root);
    var corrupted = new FakeSource(new byte[0], ids(expired));
    corrupted.response = file(expired, 20);
    corrupted.response[8] ^= 1;
    assertEquals(XiaomiFetchException.Phase.FILE_INTEGRITY, assertThrows(XiaomiFetchException.class, () -> archive.fetch(corrupted, NOW)).phase());
    assertTrue(corrupted.acknowledgements.isEmpty());
    assertArrayEquals(file(different, 10), Files.readAllBytes(path(root, expired)));
    var valid = new FakeSource(new byte[0], ids(expired));
    archive.fetch(valid, NOW);
    assertEquals(List.of(expired), valid.requests);
    assertEquals(List.of(expired), valid.acknowledgements);
    assertArrayEquals(file(expired, 20), Files.readAllBytes(path(root, expired)));
  }

  @Test
  public void keepsTheLocalArchiveWhenAnAcknowledgementFailsAndRetriesOnTheNextSync() throws IOException {
    Path root = temporary.getRoot().toPath();
    var expired = id(NOW.minus(Duration.ofDays(22)), 0);
    var archive = new ActivityArchive(root);
    var source = new FakeSource(new byte[0], ids(expired));
    source.failAcknowledgement = true;
    var failure = assertThrows(XiaomiFetchException.class, () -> archive.fetch(source, NOW));
    assertEquals(XiaomiFetchException.Phase.FILE_ACKNOWLEDGEMENT, failure.phase());
    assertEquals(1, failure.filesSaved());
    assertArrayEquals(file(expired, 20), Files.readAllBytes(path(root, expired)));
    var next = new FakeSource(new byte[0], ids(expired));
    assertEquals(new ActivityArchive.Result(1, 0, 1), archive.fetch(next, NOW));
    assertEquals(List.of(), next.requests);
    assertEquals(List.of(expired), next.acknowledgements);
  }

  @Test
  public void doesNotAcknowledgeAnExpiredFileWhenLocalStorageFails() throws IOException {
    Path blocked = Files.createFile(temporary.getRoot().toPath().resolve("not-a-directory"));
    var expired = id(NOW.minus(Duration.ofDays(22)), 0);
    var source = new FakeSource(new byte[0], ids(expired));
    var failure = assertThrows(XiaomiFetchException.class, () -> new ActivityArchive(blocked).fetch(source, NOW));
    assertEquals(XiaomiFetchException.Phase.FILE_STORAGE, failure.phase());
    assertTrue(source.acknowledgements.isEmpty());
  }

  @Test
  public void tracesOffersBeforeFilteringAndExplainsArchivedSkips() throws IOException {
    Path root = temporary.getRoot().toPath();
    var unsupportedSleep = id(NOW, 0x22);
    var archivedSleep = id(NOW.minus(Duration.ofDays(3)), 0x21);
    write(root, archivedSleep, file(archivedSleep, 10));
    var source = new FakeSource(ids(unsupportedSleep), ids(archivedSleep));
    var trace = new ArrayList<String>();
    assertEquals(new ActivityArchive.Result(1, 0, 1), new ActivityArchive(root).fetch(source, NOW, trace::add));
    assertEquals(List.of(), source.requests);
    assertEquals(List.of("Activity offers list=today count=1", "Activity offer list=today offer=1 id=" + unsupportedSleep.hex() + " date=2026-03-26 category=activity type=8/2 supported=false", "Activity offers list=past count=1", "Activity offer list=past offer=1 id=" + archivedSleep.hex() + " date=2026-03-23 category=activity type=8/1 supported=true", "Activity request skipped date=2026-03-23 category=activity type=8/1 reason=archived", "Activity files listed count=1"), trace);
  }

  @Test
  public void selectsOneSupportedSleepOfferForTheProbeDate() throws IOException {
    var todayDaily = id(NOW, 0);
    var todayUnsupportedSleep = id(NOW, 0x22);
    var todaySleep = id(NOW, 0x21);
    var oldSleep = id(NOW.minus(Duration.ofDays(1)), 0x21);
    var source = new FakeSource(ids(todayDaily, todayUnsupportedSleep, todaySleep), ids(oldSleep, todaySleep));
    assertEquals(todaySleep, ActivityArchive.findSleep(source, todayDaily.date(), ignored -> {
    }));
    assertEquals(List.of(), source.requests);
    assertEquals(List.of("today"), source.operations);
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
    var failure = assertThrows(XiaomiFetchException.class, () -> archive.fetch(source, NOW));
    assertEquals(XiaomiFetchException.Phase.FILE_INTEGRITY, failure.phase());
    assertEquals(0, failure.filesSaved());
    assertFalse(failure.timedOut());
    assertArrayEquals(old, Files.readAllBytes(path(root, id)));
    source.response = file(id(NOW, 0x80), 20);
    assertEquals(new ActivityArchive.Result(1, 0, 1), archive.fetch(source, NOW));
    assertArrayEquals(old, Files.readAllBytes(path(root, id)));
    try (var files = Files.list(path(root, id).getParent())) {
      assertEquals(1L, files.count());
    }
  }

  @Test
  public void tracesAnOutOfOrderOfferEvenWhenItsResponseIsSaved() throws IOException {
    var first = id(NOW, 0);
    var second = id(NOW, 0x21);
    var source = new FakeSource(ids(first, second), new byte[0]);
    source.response = file(second, 20);
    var trace = new ArrayList<String>();
    var archive = new ActivityArchive(temporary.getRoot().toPath());
    assertEquals(new ActivityArchive.Result(2, 1, 1), archive.fetch(source, NOW, trace::add));
    assertEquals(List.of(first), source.requests);
    assertEquals(List.of("Activity transfer request list=today seq=1 offer=1 id=" + first.hex() + " date=2026-03-26 category=activity type=0/0", "Activity transfer response list=today seq=1 offer=2 id=" + second.hex() + " date=2026-03-26 category=activity type=8/1 id-match=false outcome=saved"), trace.stream().filter(line -> line.startsWith("Activity transfer ")).collect(java.util.stream.Collectors.toList()));
  }

  @Test
  public void storesReturnedFileByItsHeaderAndSkipsDuplicateResponses() throws IOException {
    Path root = temporary.getRoot().toPath();
    var requested = id(NOW, 0);
    var otherRequest = id(NOW.minusSeconds(1), 0);
    var returned = id(NOW.minus(Duration.ofDays(3)), 0);
    var source = new FakeSource(ids(requested), ids(otherRequest));
    source.response = file(returned, 20);
    var archive = new ActivityArchive(root);
    assertEquals(new ActivityArchive.Result(2, 1, 1), archive.fetch(source, NOW));
    assertArrayEquals(source.response, Files.readAllBytes(path(root, returned)));
    assertFalse(Files.exists(path(root, requested)));
    assertFalse(Files.exists(path(root, otherRequest)));
    assertEquals(new ActivityArchive.Result(2, 0, 2), archive.fetch(source, NOW));
  }

  @Test
  public void resumesOpenIdsOnANewConnectionWithoutRetryingTheTimedOutId() throws IOException {
    Path root = temporary.getRoot().toPath();
    var wanted = id(NOW, 0x21);
    var timedOut = id(NOW.minusSeconds(1), 0x21);
    var returned = id(NOW.minusSeconds(2), 0);
    var later = id(NOW.minusSeconds(3), 0);
    byte[] offers = ids(wanted, timedOut, returned, later);
    var first = new FakeSource(offers, new byte[0]);
    first.response = file(returned, 10);
    first.failOnRequest = 2;
    var archive = new ActivityArchive(root);
    var progress = new ActivityArchive.Progress();
    assertTrue(assertThrows(XiaomiFetchException.class, () -> archive.fetch(first, NOW, progress, ignored -> {
    })).timedOut());
    assertEquals(List.of(wanted, timedOut), first.requests);
    assertFalse(Files.exists(path(root, wanted)));
    assertArrayEquals(file(returned, 10), Files.readAllBytes(path(root, returned)));
    var reconnected = new FakeSource(offers, new byte[0]);
    assertEquals(new ActivityArchive.Result(4, 3, 1), archive.fetch(reconnected, NOW, progress, ignored -> {
    }));
    assertEquals(List.of(wanted, later), reconnected.requests);
    assertFalse(Files.exists(path(root, timedOut)));
    var nextRun = new FakeSource(ids(timedOut), new byte[0]);
    assertEquals(new ActivityArchive.Result(1, 1, 0), archive.fetch(nextRun, NOW));
    assertEquals(List.of(timedOut), nextRun.requests);
  }

  @Test
  public void repairsSwappedNamesAndReopensTheUnfulfilledId() throws IOException {
    Path root = temporary.getRoot().toPath();
    var first = id(NOW.minus(Duration.ofDays(3)), 0);
    var second = id(NOW.minus(Duration.ofDays(3)), 0x21);
    var stale = id(NOW.minus(Duration.ofDays(4)), 0x21);
    write(root, first, file(second, 20));
    write(root, second, file(first, 10));
    var canonical = id(NOW.minus(Duration.ofDays(5)), 0);
    write(root, canonical, file(canonical, 40));
    write(root, stale, file(canonical, 30));
    ActivityArchiveRepair.run(root, ignored -> {
    });
    assertArrayEquals(file(first, 10), Files.readAllBytes(path(root, first)));
    assertArrayEquals(file(second, 20), Files.readAllBytes(path(root, second)));
    assertFalse(Files.exists(path(root, stale)));
    try (var conflicts = Files.list(root.resolve(".repair"))) {
      var remaining = conflicts.iterator();
      assertArrayEquals(file(canonical, 30), Files.readAllBytes(remaining.next()));
      assertArrayEquals(file(canonical, 40), Files.readAllBytes(path(root, canonical)));
      assertFalse(remaining.hasNext());
    }
    var source = new FakeSource(new byte[0], ids(first, second, stale));
    assertEquals(new ActivityArchive.Result(3, 1, 2), new ActivityArchive(root).fetch(source, NOW));
    assertEquals(List.of(stale), source.requests);
  }

  @Test
  public void reportsTransferTimeoutAfterSavingAnEarlierFile() throws IOException {
    Path root = temporary.getRoot().toPath();
    var first = id(NOW, 0);
    var second = id(NOW.minusSeconds(1), 0);
    var source = new FakeSource(ids(first, second), new byte[0]);
    source.failOnRequest = 2;
    var failure = assertThrows(XiaomiFetchException.class, () -> new ActivityArchive(root).fetch(source, NOW));
    assertEquals(XiaomiFetchException.Phase.FILE_TRANSFER, failure.phase());
    assertEquals(1, failure.filesSaved());
    assertTrue(failure.timedOut());
    assertArrayEquals(file(first, 20), Files.readAllBytes(path(root, first)));
    assertFalse(Files.exists(path(root, second)));
  }

  @Test
  public void distinguishesListAndStorageFailures() throws IOException {
    Path root = temporary.getRoot().toPath();
    var badList = new FakeSource(new byte[1], new byte[0]);
    assertEquals(XiaomiFetchException.Phase.FILE_LIST, assertThrows(XiaomiFetchException.class, () -> new ActivityArchive(root).fetch(badList, NOW)).phase());
    Path blocked = Files.createFile(root.resolve("not-a-directory"));
    var source = new FakeSource(ids(id(NOW, 0)), new byte[0]);
    assertEquals(XiaomiFetchException.Phase.FILE_STORAGE, assertThrows(XiaomiFetchException.class, () -> new ActivityArchive(blocked).fetch(source, NOW)).phase());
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
    assertThrows(IOException.class, () -> assembler.add(first));
    assertArrayEquals(file, assembler.add(second));
  }

  @Test
  public void dateUsesOffsetInFileId() throws IOException {
    byte[] encoded = id(Instant.parse("2026-03-26T23:59:59Z"), 0).bytes();
    encoded[4] = 4;
    assertEquals("2026-03-27", ActivityFile.Id.parse(encoded, 0).date().toString());
  }

  private static byte[] chunk(int total, int number, byte[] bytes, int offset, int length) {
    return ByteBuffer.allocate(4 + length).order(ByteOrder.LITTLE_ENDIAN).putShort((short) total).putShort((short) number).put(bytes, offset, length).array();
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
    byte[] bytes = ByteBuffer.allocate(7).order(ByteOrder.LITTLE_ENDIAN).putInt((int) timestamp.getEpochSecond()).put((byte) 0).put((byte) 2).put((byte) flags).array();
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
    private final List<String> operations = new ArrayList<>();
    byte[] response;
    int failOnRequest;
    private final List<ActivityFile.Id> acknowledgements = new ArrayList<>();
    boolean failAcknowledgement;

    FakeSource(byte[] today, byte[] past) {
      this.today = today;
      this.past = past;
    }

    @Override
    public byte[] listToday() {
      operations.add("today");
      return today;
    }

    @Override
    public byte[] listPast() {
      operations.add("past");
      return past;
    }

    @Override
    public byte[] fetch(ActivityFile.Id id) throws IOException {
      operations.add("fetch");
      requests.add(id);
      if (requests.size() == failOnRequest)
        throw new SocketTimeoutException("Test transfer timed out");
      return response == null ? file(id, 20) : response;
    }

    @Override
    public void acknowledge(ActivityFile.Id id) throws IOException {
      operations.add("ack");
      if (failAcknowledgement)
        throw new IOException("Test acknowledgement failed");
      acknowledgements.add(id);
    }
  }
}
