package xy.hrvapp;

import org.junit.Test;

import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class HourlyCollectionTest {
    private static final long TWO_HOURS = TimeUnit.HOURS.toMillis(2);

    @Test
    public void detectsDelayedFirstAttemptOnlyAfterThreshold() {
        var snapshot = new HourlyCollection.Snapshot(100, 0, 0, null);
        assertFalse(snapshot.awaitingResult());
        assertFalse(snapshot.delayed(100 + TWO_HOURS - 1));
        assertTrue(snapshot.delayed(100 + TWO_HOURS));
    }

    @Test
    public void distinguishesNewAttemptFromLastResult() {
        var started = new HourlyCollection.Snapshot(100, 300, 200, "previous result");
        var completed = new HourlyCollection.Snapshot(100, 300, 400, "new result");
        assertTrue(started.awaitingResult());
        assertFalse(completed.awaitingResult());
        assertFalse(completed.delayed(300 + TWO_HOURS));
        assertTrue(completed.delayed(400 + TWO_HOURS));
    }

    @Test
    public void countsFromRescheduleRatherThanAnOldAttempt() {
        var snapshot = new HourlyCollection.Snapshot(300, 200, 150, "old result");
        assertFalse(snapshot.awaitingResult());
        assertFalse(snapshot.delayed(200 + TWO_HOURS));
        assertTrue(snapshot.delayed(300 + TWO_HOURS));
    }
}
