package xy.hrvapp.coospo;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public record HeartRateMeasurement(long timestampMillis, int beatsPerMinute, List<Integer> rrIntervalsMillis) {
  public HeartRateMeasurement {
    rrIntervalsMillis = Collections.unmodifiableList(new ArrayList<>(rrIntervalsMillis));
  }

  static HeartRateMeasurement decode(long timestampMillis, byte[] payload) {
    if (payload == null || payload.length == 0)
      return null;

    ByteBuffer data = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN);
    int flags = data.get() & 0xff;
    boolean widePulse = (flags & 0x01) != 0;
    boolean noContact = (flags & 0x06) == 0x04;
    boolean hasEnergy = (flags & 0x08) != 0;
    boolean hasRr = (flags & 0x10) != 0;
    int rrBytes = data.remaining() - (widePulse ? 2 : 1) - (hasEnergy ? 2 : 0);
    if (noContact || (hasRr ? rrBytes < 2 || rrBytes % 2 != 0 : rrBytes != 0))
      return null;

    int pulse = widePulse ? data.getShort() & 0xffff : data.get() & 0xff;
    if (pulse == 0)
      return null;
    if (hasEnergy)
      data.getShort();

    List<Integer> intervals = new ArrayList<>(rrBytes / 2);
    while (data.hasRemaining())
      intervals.add((data.getShort() & 0xffff) * 1000 / 1024);
    return new HeartRateMeasurement(timestampMillis, pulse, intervals);
  }
}
