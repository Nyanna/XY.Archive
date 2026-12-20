package xy.hrvapp.coospo;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public final class HeartRateMeasurementTest {
  @Test
  public void decodesUnsignedPulseWithoutRr() {
    HeartRateMeasurement sample = HeartRateMeasurement.decode(1234L, new byte[] { 0, (byte) 180 });
    assertNotNull(sample);
    assertEquals(1234L, sample.timestampMillis());
    assertEquals(180, sample.beatsPerMinute());
    assertTrue(sample.rrIntervalsMillis().isEmpty());
  }

  @Test
  public void keepsAllRrIntervalsInOrderAfterOptionalEnergy() {
    byte[] payload = { 0x1f, 0x01, 0x02, 0x34, 0x12, 0x00, 0x04, 0x01, 0x03, (byte) 0xff, (byte) 0xff };
    HeartRateMeasurement sample = HeartRateMeasurement.decode(42L, payload);
    assertNotNull(sample);
    assertEquals(513, sample.beatsPerMinute());
    assertEquals(Arrays.asList(1000, 750, 63999), sample.rrIntervalsMillis());
  }

  @Test
  public void rejectsNoContactZeroPulseAndMalformedPacketsForDisplay() {
    assertNull(HeartRateMeasurement.decode(0L, new byte[] { 0x04, 64 }));
    assertNull(HeartRateMeasurement.decode(0L, new byte[] { 0, 0 }));
    assertNull(HeartRateMeasurement.decode(0L, new byte[] { 1, 64 }));
    assertNull(HeartRateMeasurement.decode(0L, new byte[] { 8, 64, 0 }));
    assertNull(HeartRateMeasurement.decode(0L, new byte[] { 0x10, 64 }));
    assertNull(HeartRateMeasurement.decode(0L, new byte[] { 0x10, 64, 0, 4, 0 }));
    assertNull(HeartRateMeasurement.decode(0L, new byte[] {}));
    assertNull(HeartRateMeasurement.decode(0L, null));
  }
}
