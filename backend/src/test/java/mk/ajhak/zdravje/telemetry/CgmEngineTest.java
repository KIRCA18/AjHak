package mk.ajhak.zdravje.telemetry;

import mk.ajhak.zdravje.api.GlucoseReading;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CgmEngineTest {

    static Instant skopje(String local) {
        return LocalDateTime.parse(local).atZone(SkopjeTime.ZONE).toInstant();
    }

    static CgmEngine engine(List<GlucoseModel.Anchor> anchors, List<GlucoseModel.MealHint> meals) {
        return new CgmEngine(new GlucoseModel(CgmSimulator.SEED, anchors, meals));
    }

    static CgmEngine engine() {
        return engine(List.of(), List.of());
    }

    /** Ticks every 5 s starting 5 s after {@code start}; returns all readings. */
    static List<GlucoseReading> tickEvery5s(CgmEngine e, Instant start, int n) {
        List<GlucoseReading> out = new ArrayList<>();
        for (int i = 1; i <= n; i++) out.add(e.tick(start.plusSeconds(5L * i)));
        return out;
    }

    @Test
    void historyIsSevenDaysOfFiveMinuteReadingsEndingAtStartup() {
        CgmEngine e = engine();
        Instant now = skopje("2026-12-11T12:03:41");
        e.restart(now);
        List<GlucoseReading> all = e.history(168, now);
        assertEquals(7 * 24 * 12, all.size());
        assertEquals("2026-12-11T12:00:00+01:00", all.get(all.size() - 1).ts());
        assertEquals(e.latest().orElseThrow(), all.get(all.size() - 1));
        assertEquals(24 * 12, e.history(24, now).size());
        Instant a = SkopjeTime.parse(all.get(0).ts()), b = SkopjeTime.parse(all.get(1).ts());
        assertEquals(300, b.getEpochSecond() - a.getEpochSecond());
    }

    @Test
    void deterministicForSameSeedAndTimestamps() {
        Instant now = skopje("2026-12-11T09:00:00");
        CgmEngine a = engine();
        CgmEngine b = engine();
        a.restart(now);
        b.restart(now);
        List<GlucoseReading> initial = a.history(168, now);
        assertEquals(initial, b.history(168, now));
        assertEquals(tickEvery5s(a, now, 20), tickEvery5s(b, now, 20));
        // restart regenerates exactly the same history (and drops live readings)
        a.restart(now);
        assertEquals(initial, a.history(168, now));
        assertEquals(initial.get(initial.size() - 1), a.latest().orElseThrow());
    }

    @Test
    void realisticT2dmProfile() {
        CgmEngine e = engine();
        Instant now = skopje("2026-12-11T23:55:00");
        e.restart(now);
        double min = 99, max = 0;
        for (GlucoseReading r : e.history(168, now)) {
            min = Math.min(min, r.mmol());
            max = Math.max(max, r.mmol());
            ZonedDateTime z = SkopjeTime.zoned(SkopjeTime.parse(r.ts()));
            if (z.getHour() >= 1 && z.getHour() < 4) assertTrue(r.mmol() > 5.8 && r.mmol() < 8.2, "overnight " + r);
        }
        assertTrue(min > 5.5, "min " + min);
        assertTrue(max > 9.0 && max < 13.0, "max " + max);
    }

    @Test
    void liveTicksUseRealTimeAndKeepHistoryCompact() {
        CgmEngine e = engine();
        Instant start = skopje("2026-12-11T10:00:00");
        e.restart(start);
        int stored = e.storedCount();
        // 10 minutes of 5-second ticks = 120 readings, all stamped with real time
        List<GlucoseReading> live = tickEvery5s(e, start, 120);
        assertEquals("2026-12-11T10:00:05+01:00", live.get(0).ts());
        assertEquals("2026-12-11T10:10:00+01:00", live.get(119).ts());
        assertEquals(live.get(119), e.latest().orElseThrow());
        // only one stored reading per 5 minutes (10:05 and 10:10)
        assertEquals(stored + 2, e.storedCount());
        // no jitter: consecutive 5-s values differ by at most 0.1 and the trend is not "fast"
        for (int i = 1; i < live.size(); i++) {
            assertTrue(Math.abs(live.get(i).mmol() - live.get(i - 1).mmol()) <= 0.1 + 1e-9, live.get(i).toString());
            assertFalse(live.get(i).trend().endsWith("_fast"), live.get(i).toString());
        }
        // value follows the daily curve for the real time of day (same as history would have at that time)
        CgmEngine ref = engine();
        ref.restart(skopje("2026-12-11T10:10:00"));
        assertEquals(ref.latest().orElseThrow().mmol(), live.get(119).mmol(), 0.5);
        // history(hours, now) ends with the latest live reading
        List<GlucoseReading> h = e.history(1, SkopjeTime.parse(live.get(119).ts()));
        assertEquals(live.get(119), h.get(h.size() - 1));
    }

    @Test
    void spikeRampsToTargetInFourTicksThenDecaysOverTwelve() {
        CgmEngine e = engine();
        Instant start = skopje("2026-12-11T03:00:00");
        e.restart(start);
        int stored = e.storedCount();
        e.injectSpike(15.8);
        List<GlucoseReading> r = tickEvery5s(e, start, CgmEngine.RAMP_READINGS + CgmEngine.DECAY_READINGS + 2);
        GlucoseReading peak = r.get(CgmEngine.RAMP_READINGS - 1);
        assertEquals(15.8, peak.mmol(), 1e-9);
        assertEquals("rising_fast", peak.trend());
        assertEquals("2026-12-11T03:00:20+01:00", peak.ts(), "about 20 s after the click");
        double prev = peak.mmol();
        for (int i = CgmEngine.RAMP_READINGS; i < r.size(); i++) {
            assertTrue(r.get(i).mmol() <= prev + 0.1, "decays: " + r.get(i));
            prev = r.get(i).mmol();
        }
        assertEquals("falling_fast", r.get(CgmEngine.RAMP_READINGS + 2).trend());
        assertFalse(e.excursionActive());
        assertTrue(prev < 8.5, "back near the curve: " + prev);
        // every excursion tick is stored so the chart shows the spike
        assertTrue(e.storedCount() >= stored + CgmEngine.RAMP_READINGS + CgmEngine.DECAY_READINGS);
    }

    @Test
    void hypoRampsDownToTarget() {
        CgmEngine e = engine();
        Instant start = skopje("2026-12-11T15:00:00");
        e.restart(start);
        e.injectHypo(3.6);
        GlucoseReading last = tickEvery5s(e, start, CgmEngine.RAMP_READINGS).get(CgmEngine.RAMP_READINGS - 1);
        assertEquals(3.6, last.mmol(), 1e-9);
        assertEquals("falling_fast", last.trend());
        assertEquals(GlucoseThresholds.Level.LOW, GlucoseThresholds.classify(last.mmol()));
    }

    @Test
    void outOfRangeReadingsAreStoredEvenBetweenFiveMinuteSlots() {
        CgmEngine e = engine();
        Instant start = skopje("2026-12-11T03:00:00");
        e.restart(start);
        e.injectSpike(15.8);
        tickEvery5s(e, start, CgmEngine.RAMP_READINGS);
        List<GlucoseReading> h = e.history(1, start.plusSeconds(20));
        assertEquals(15.8, h.get(h.size() - 1).mmol(), 1e-9);
        assertEquals("2026-12-11T03:00:20+01:00", h.get(h.size() - 1).ts());
    }

    @Test
    void journalAnchorsShapeTheCurve() {
        List<GlucoseModel.Anchor> anchors = List.of(
                new GlucoseModel.Anchor(skopje("2026-12-08T22:20:00"), 13.6),
                new GlucoseModel.Anchor(skopje("2026-12-11T07:40:00"), 8.6));
        List<GlucoseModel.MealHint> meals = List.of(
                new GlucoseModel.MealHint(skopje("2026-12-08T20:15:00")),
                new GlucoseModel.MealHint(skopje("2026-12-11T08:10:00")));
        GlucoseModel m = new GlucoseModel(CgmSimulator.SEED, anchors, meals);
        assertEquals(13.6, m.patternAt(skopje("2026-12-08T22:20:00")), 0.05);
        assertEquals(8.6, m.patternAt(skopje("2026-12-11T07:40:00")), 0.05);
        double peak = 0;
        for (int min = 0; min < 240; min += 5) peak = Math.max(peak, m.patternAt(skopje("2026-12-08T20:15:00").plusSeconds(min * 60L)));
        assertTrue(peak >= 13.6 && peak < 15.5, "evening peak " + peak);
        double other = 0;
        for (int min = 0; min < 24 * 60; min += 5) other = Math.max(other, m.patternAt(skopje("2026-12-06T00:00:00").plusSeconds(min * 60L)));
        assertTrue(other < 12.5, "normal day max " + other);
    }
}
