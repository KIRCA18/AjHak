package mk.ajhak.zdravje.telemetry;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static mk.ajhak.zdravje.telemetry.GlucoseThresholds.Level.*;
import static org.junit.jupiter.api.Assertions.*;

class GlucoseThresholdsTest {

    @Test
    void classification() {
        assertEquals(EMERGENCY_LOW, GlucoseThresholds.classify(2.8));
        assertEquals(LOW, GlucoseThresholds.classify(3.0));
        assertEquals(LOW, GlucoseThresholds.classify(3.4));
        assertEquals(LOW, GlucoseThresholds.classify(3.8));
        assertEquals(NONE, GlucoseThresholds.classify(3.9));
        assertEquals(NONE, GlucoseThresholds.classify(10.0));
        assertEquals(NONE, GlucoseThresholds.classify(13.9));
        assertEquals(HIGH, GlucoseThresholds.classify(14.0));
        assertEquals(HIGH, GlucoseThresholds.classify(15.8));
        assertEquals(HIGH, GlucoseThresholds.classify(20.0));
        assertEquals(EMERGENCY_HIGH, GlucoseThresholds.classify(20.1));
        assertEquals("glucose_extreme", EMERGENCY_LOW.kind());
        assertEquals("glucose_high", HIGH.kind());
        assertEquals("glucose_low", LOW.kind());
    }

    static final class MutableClock extends Clock {
        Instant now = Instant.parse("2026-12-11T10:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void cooldownPerKindForTenMinutes() {
        MutableClock clock = new MutableClock();
        GlucoseThresholds.Cooldown c = new GlucoseThresholds.Cooldown(clock, Duration.ofMinutes(10));
        assertTrue(c.tryAcquire("glucose_high"));
        assertFalse(c.tryAcquire("glucose_high"));
        assertTrue(c.tryAcquire("glucose_low"), "kinds are independent");
        clock.now = clock.now.plus(Duration.ofMinutes(9));
        assertFalse(c.tryAcquire("glucose_high"));
        clock.now = clock.now.plus(Duration.ofMinutes(1));
        assertTrue(c.tryAcquire("glucose_high"));
        c.clear("glucose_high");
        assertTrue(c.tryAcquire("glucose_high"), "demo injection clears the cooldown");
        c.reset();
        assertTrue(c.tryAcquire("glucose_low"), "demo reset clears all");
    }

    @Test
    void trendFromSlope() {
        assertEquals("flat", Trend.of(new double[] {7.0, 7.1, 7.2}, 5));
        assertEquals("rising", Trend.of(new double[] {7.0, 7.4, 7.7}, 5));      // 0.07/min
        assertEquals("rising_fast", Trend.of(new double[] {8.0, 10.0, 12.0}, 5));
        assertEquals("falling", Trend.of(new double[] {7.7, 7.3, 7.0}, 5));
        assertEquals("falling_fast", Trend.of(new double[] {7.0, 5.5, 4.0}, 5));
        assertEquals("flat", Trend.of(new double[] {7.0}, 5));
        assertEquals("flat", Trend.of(new double[] {20.0, 7.0, 7.1, 7.2}, 5), "uses only the last 3");
        assertEquals("брзо расте", Trend.label("rising_fast"));
    }
}
