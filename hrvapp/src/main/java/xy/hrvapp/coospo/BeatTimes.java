package xy.hrvapp.coospo;

import java.util.List;

final class BeatTimes {
  private static final long DEFAULT_GAP_MS = 60_000;

  private BeatTimes() {
  }

  static long[] reconstruct(long timestamp, List<Integer> intervals, Long previousGap, Long nextGap) {
    int count = intervals.size();
    long[] beats = new long[count];
    if (count < 2) {
      if (count == 1)
        beats[0] = timestamp;
      return beats;
    }
    long total = 0;
    for (int i = 0; i < count; i++) {
      total += intervals.get(i);
      beats[i] = total;
    }
    double center = (double) total / count;
    double back = center - beats[0];
    double forward = beats[count - 1] - center;
    long before = previousGap != null ? previousGap : nextGap != null ? nextGap : DEFAULT_GAP_MS;
    long after = nextGap != null ? nextGap : previousGap != null ? previousGap : DEFAULT_GAP_MS;
    double scale = 1;
    if (back > 0)
      scale = Math.min(scale, before / 2.0 / back);
    if (forward > 0)
      scale = Math.min(scale, after / 2.0 / forward);
    for (int i = 0; i < count; i++) {
      long beat = (long) Math.rint(timestamp + scale * (beats[i] - center));
      beats[i] = i == 0 ? beat : Math.max(beat, beats[i - 1] + 1);
    }
    return beats;
  }
}
