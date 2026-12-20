package xy.hrvapp.xiaomi;

import java.io.IOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import xy.hrvapp.export.HourlyHive.Metric;

final class XiaomiSamples {

  record Sample(Metric metric, long time, long value, ByteBuffer intervals) {

    Sample(Metric metric, long time, long value) {
      this(metric, time, value, null);
    }
  }
  private final List<Sample> samples = new ArrayList<>();
  private final ByteBuffer input;

  private XiaomiSamples(byte[] file) {
    input = ByteBuffer.wrap(file, 8, file.length - 12).order(ByteOrder.LITTLE_ENDIAN);
  }

  static List<Sample> read(byte[] file, ActivityFile.Id id) throws IOException {
    int version = Byte.toUnsignedInt(file[5]);
    int subtype = id.flags() >>> 2;
    int detail = id.flags() & 3;
    var decoder = new XiaomiSamples(file);
    try {
      switch(subtype) {
        case 0 ->
          decoder.daily(version, id.timestamp().toEpochMilli());
        case 3 ->
          decoder.sleepStages(version);
        case 6 ->
          decoder.manual(version);
        case 8 ->
          decoder.sleepDetails(version, id.timestamp().toEpochMilli());
        default ->
          throw new IOException("Unsupported Xiaomi activity file type: " + subtype + "/" + detail);
      }
      return decoder.samples;
    } catch (BufferUnderflowException | IllegalArgumentException | ArithmeticException e) {
      throw new IOException("Malformed Xiaomi file type " + subtype + "/" + detail + " version " + version, e);
    }
  }

  private void daily(int version, long start) throws IOException {
    int groups = switch(version) {
      case 1, 2 ->
        7;
      case 3 ->
        9;
      case 4 ->
        11;
      default ->
        throw new IOException("Unsupported Xiaomi daily data version: " + version);
    };
    byte[] header = new byte[(groups + 1) / 2];
    input.get(header);
    int[] widths = { 2, 1, 1, 2, 1, 1, 2, 1, 1, 2, 2 };
    for (int minute = 0; input.hasRemaining(); minute++) {
      int initial = input.position();
      int pulse = 0;
      boolean extra = false;
      for (int group = 0; group < groups; group++) {
        if (group == 9 && extra) {
          u8();
          extra = false;
        }
        int flags = (header[group / 2] >>> ((group % 2 == 0) ? 4 : 0)) & 15;
        if ((flags & 8) == 0)
          continue;
        int value = widths[group] == 1 ? u8() : u16();
        if (group == 0 && (flags & 2) != 0)
          extra = (value & 0x4000) != 0;
        if (group == 4 && (flags & 4) != 0)
          pulse = value;
      }
      if (extra)
        u8();
      if (input.position() == initial || minute >= 2880)
        throw new IOException("Invalid Xiaomi daily sample count");
      pulse(start + minute * 60_000L, pulse);
    }
  }

  private void manual(int version) throws IOException {
    if (version == 1) {
      int header = u8();
      if ((header != 0xff && header != 0xe0) || input.remaining() % 6 != 0)
        throw new IOException("Invalid Xiaomi manual samples header");
      while (input.hasRemaining()) {
        long time = time();
        int type = u8();
        int value = u8();
        if (type == 1)
          pulse(time, value);
      }
    } else if (version == 2)
      while (input.hasRemaining()) {
        long time = time();
        int tag = u8();
        int width = tag >>> 4;
        if ((tag & 15) == 1 && (width == 1 || width == 2))
          pulse(time, width == 1 ? u8() : u16());
        else
          skip(width);
      }
    else
      throw new IOException("Unsupported Xiaomi manual samples version: " + version);
  }

  private void sleepStages(int version) throws IOException {
    if (version != 2)
      throw new IOException("Unsupported Xiaomi sleep stages version: " + version);
    skip(7);
    int total = u16();
    long start = time();
    long end = time();
    skip(3);
    int deep = u16();
    int light = u16();
    int rem = u16();
    int awake = u16();
    skip(1);
    if (start > 0 && end > 0) {
      add(Metric.SLEEP_TIMESTAMP, end, start);
      sleepDurations(end, total, deep, light, rem, awake);
    }
    while (input.hasRemaining()) {
      long timestamp = time();
      int stage = u8();
      if (timestamp > 0)
        add(Metric.SLEEP_STAGE, timestamp, stage);
    }
  }

  private void sleepDetails(int version, long fileTime) throws IOException {
    if (version < 1 || version > 5)
      throw new IOException("Unsupported Xiaomi sleep details version: " + version);
    int header = u8() << 8;
    if (version == 5)
      header |= u8();
    int status = u8();
    long start = time();
    long end = time();
    int flag = 3;
    if (version >= 4 && hasFlag(header, flag++))
      u8();
    if (version == 5) {
      skip(9);
      time();
      time();
      flag += 5;
    }
    int step = 0;
    int count = 0;
    if (hasFlag(header, flag)) {
      step = u16();
      count = u16();
    }
    if (count > 0) {
      long first = version >= 2 ? time() : start;
      if (first == 0 || step == 0)
        throw new IOException("Invalid Xiaomi sleep pulse time base");
      for (int i = 0; i < count; i++) pulse(first + step * 1000L * i, u8());
    }
    if (end > 0) {
      if (start > 0)
        add(Metric.SLEEP_TIMESTAMP, end, start);
      add(Metric.SLEEP_IS_AWAKE, end, status);
    }
    readSleepPackets(fileTime, end);
  }

  private void sleepDurations(long time, int total, int deep, int light, int rem, int awake) throws IOException {
    add(Metric.SLEEP_TOTAL_DURATION, time, total);
    add(Metric.SLEEP_DEEP_SLEEP_DURATION, time, deep);
    add(Metric.SLEEP_LIGHT_SLEEP_DURATION, time, light);
    add(Metric.SLEEP_REM_SLEEP_DURATION, time, rem);
    add(Metric.SLEEP_AWAKE_DURATION, time, awake);
  }

  private int u16BigEndian() {
    return (u8() << 8) | u8();
  }

  private static boolean hasFlag(int header, int bit) {
    return (header & (0x8000 >>> bit)) != 0;
  }

  private void readSleepPackets(long fileTime, long summaryEnd) throws IOException {
    while (input.remaining() >= 17) {
      if (input.getInt() != 0xfffcfafb) {
        input.position(input.position() - 3);
        continue;
      }
      int headerLength = u8();
      long packetTime = input.getLong();
      u8();
      int type = u8();
      int sizeOrFlags = u16BigEndian();
      int size = switch(type) {
        case 0x02, 0x03, 0x09, 0x0c, 0x0d, 0x0e, 0x0f, 0x12 ->
          0;
        default ->
          sizeOrFlags;
      };
      if (headerLength < 17 || headerLength - 17 + size > input.remaining())
        throw new IOException("Invalid Xiaomi sleep packet size");
      skip(headerLength - 17);
      switch(type) {
        case 0x01 ->
          {
            byte[] intervals = new byte[size];
            input.get(intervals);
            // Partition by file time without reinterpreting the packet clock.
            add(new Sample(Metric.SLEEP_PULSE_INTERVAL_PACKET, fileTime, packetTime, ByteBuffer.wrap(intervals).asReadOnlyBuffer()));
          }
        case 0x10 ->
          {
            if (size < 11)
              throw new IOException("Invalid Xiaomi sleep summary payload");
            u8();
            int total = u16BigEndian();
            int awake = u16BigEndian();
            int light = u16BigEndian();
            int rem = u16BigEndian();
            int deep = u16BigEndian();
            long timestamp = summaryEnd > 0 ? summaryEnd : Math.multiplyExact(packetTime, 1000L);
            sleepDurations(timestamp, total, deep, light, rem, awake);
            summaryEnd = 0;
            skip(size - 11);
          }
        case 0x11 ->
          {
            if (size % 2 != 0)
              throw new IOException("Invalid Xiaomi sleep stage payload");
            long timestamp = Math.multiplyExact(packetTime, 1000L);
            for (int i = 0; i < size; i += 2) {
              int code = u16BigEndian();
              int stage = switch(code >>> 12) {
                case 0 ->
                  5;
                case 1 ->
                  3;
                case 2 ->
                  2;
                case 3 ->
                  4;
                case 4 ->
                  0;
                default ->
                  1;
              };
              add(Metric.SLEEP_STAGE, timestamp, stage);
              timestamp += (code & 0xfff) * 60_000L;
            }
          }
        default ->
          skip(size);
      }
    }
  }

  private void pulse(long time, int value) throws IOException {
    if (time > 0 && value > 0 && value < 255)
      add(Metric.HEART_RATE, time, value);
  }

  private void add(Metric metric, long time, long value) throws IOException {
    add(new Sample(metric, time, value));
  }

  private void add(Sample sample) throws IOException {
    if (samples.size() >= 200_000)
      throw new IOException("Too many Xiaomi export samples");
    samples.add(sample);
  }

  private int u8() {
    return Byte.toUnsignedInt(input.get());
  }

  private int u16() {
    return Short.toUnsignedInt(input.getShort());
  }

  private long time() {
    return Integer.toUnsignedLong(input.getInt()) * 1000L;
  }

  private void skip(int bytes) {
    input.position(input.position() + bytes);
  }
}
