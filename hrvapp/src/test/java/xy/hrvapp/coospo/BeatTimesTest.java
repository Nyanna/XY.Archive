package xy.hrvapp.coospo;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.assertArrayEquals;

public final class BeatTimesTest {

  @Test
  public void constrainsBeatsUsingNeighboringPackets() {
    assertArrayEquals(new long[] { 9927, 10036, 10200 }, BeatTimes.reconstruct(10000, Arrays.asList(100, 400, 600), 200L, 400L));
  }

  @Test
  public void preservesAFrameWithOneBeat() {
    assertArrayEquals(new long[] { 3600000 }, BeatTimes.reconstruct(3600000, Collections.singletonList(750), null, 500L));
  }

  @Test
  public void recomputesThePreviousTailWhenItsNextGapBecomesKnown() {
    var rr = Arrays.asList(500, 300, 400);
    assertArrayEquals(new long[] { 3600100, 3600400, 3600800 }, BeatTimes.reconstruct(3600000, rr, 2000L, null));
    assertArrayEquals(new long[] { 3600012, 3600050, 3600100 }, BeatTimes.reconstruct(3600000, rr, 2000L, 200L));
  }
}
