package xy.hrvapp;

import org.junit.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public final class CollectionWorkTest {
    @Test
    public void scheduledAttemptJoinsRunningManualTransfer() throws Exception {
        var work = new CollectionWork();
        var release = new CountDownLatch(1);
        try {
            var manual = work.startManual(() -> waitForRelease(release));
            assertNotNull(manual.owner());
            var scheduled = work.startScheduled(CollectionWorkTest::unexpectedTransfer);
            assertNull(scheduled.owner());
            assertSame(manual.result(), scheduled.result());
            release.countDown();
            assertEquals("first", scheduled.result().get(5, TimeUnit.SECONDS));
            assertEquals("next", work.startScheduled(() -> "next").result().get(5, TimeUnit.SECONDS));
        } finally {
            release.countDown();
        }
    }

    @Test
    public void manualAttemptDoesNotQueueDuringScheduledTransfer() throws Exception {
        var work = new CollectionWork();
        var release = new CountDownLatch(1);
        try {
            var scheduled = work.startScheduled(() -> waitForRelease(release));
            assertNotNull(scheduled.owner());
            assertNull(work.startManual(CollectionWorkTest::unexpectedTransfer));
            release.countDown();
            assertEquals("first", scheduled.result().get(5, TimeUnit.SECONDS));
            assertEquals("next", work.startManual(() -> "next").result().get(5, TimeUnit.SECONDS));
        } finally {
            release.countDown();
        }
    }

    private static String waitForRelease(CountDownLatch release) {
        try {
            assertTrue(release.await(10, TimeUnit.SECONDS));
            return "first";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    private static String unexpectedTransfer() {
        fail("A transfer was already active");
        return null;
    }
}
