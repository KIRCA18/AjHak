package mk.ajhak.zdravje.telemetry;

import mk.ajhak.zdravje.api.GlucoseReading;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * Pure (no Spring) CGM simulator anchored to REAL time.
 * <ul>
 *   <li>{@link #restart(Instant)} generates {@value #HISTORY_DAYS} days of 5-minute readings ending at {@code now}
 *       (rounded down to 5 min).</li>
 *   <li>{@link #tick(Instant)} produces a reading stamped with the real {@code now}; its value follows the daily
 *       curve for that time of day (plus any injected spike/hypo excursion). Every tick is returned (and published
 *       by the caller), but it is stored in the history buffer only if ≥ 5 min passed since the last stored reading,
 *       an excursion is active, or the reading is outside the safe range — so the history stays compact.</li>
 * </ul>
 * Noise is an AR(1) process scaled by elapsed time, so 5-second ticks don't jitter. Trend: see {@link #sample}. Deterministic: same seed + anchors + timestamps → identical readings.
 */
public final class CgmEngine {
    public static final int STEP_MIN = 5;
    public static final int HISTORY_DAYS = 7;
    public static final int RAMP_READINGS = 4;
    public static final int DECAY_READINGS = 12;
    static final Duration STORE_EVERY = Duration.ofMinutes(STEP_MIN);
    static final Duration TREND_WINDOW = Duration.ofMinutes(2L * STEP_MIN);
    static final Duration KEEP = Duration.ofDays(HISTORY_DAYS + 1);
    static final double NOISE_PHI_5MIN = 0.85;
    static final double NOISE_SD = 0.08 / Math.sqrt(1 - NOISE_PHI_5MIN * NOISE_PHI_5MIN); // stationary sd ≈ 0.15

    private record Sample(Instant ts, double raw, GlucoseReading reading) {}

    /** Demo excursion: ramp from {@code from} to {@code target} over 4 ticks, then decay back over 12 ticks. */
    private static final class Excursion {
        final double from;
        final double target;
        int step;
        double peakPattern = Double.NaN;
        Excursion(double from, double target) { this.from = from; this.target = target; }
    }

    private final GlucoseModel model;
    private final Deque<Sample> buffer = new ArrayDeque<>();
    private Random noiseRng;
    private double noise;
    private Instant noiseAt;
    private Sample last;          // most recent reading (stored or not)
    private Excursion excursion;

    public CgmEngine(GlucoseModel model) {
        this.model = model;
    }

    /** Regenerates the 7-day history ending at {@code now} (floored to 5 min) and clears any excursion. */
    public synchronized void restart(Instant now) {
        buffer.clear();
        excursion = null;
        last = null;
        noiseRng = new Random(model.seed());
        noise = 0;
        noiseAt = null;
        Instant end = floor5(now);
        int count = HISTORY_DAYS * 24 * (60 / STEP_MIN);
        Instant t = end.minus(Duration.ofMinutes((long) (count - 1) * STEP_MIN));
        for (int i = 0; i < count; i++) {
            Sample s = sample(t, natural(t), false);
            buffer.addLast(s);
            last = s;
            t = t.plus(STORE_EVERY);
        }
    }

    /** Live reading at real time {@code now}. */
    public synchronized GlucoseReading tick(Instant now) {
        if (last == null) restart(now);
        if (!now.isAfter(last.ts())) now = last.ts().plusSeconds(1);
        boolean inExcursion = excursion != null;
        double v = natural(now);
        if (inExcursion) v = applyExcursion(v);
        Sample s = sample(now, v, inExcursion);
        Sample lastStored = buffer.peekLast();
        boolean due = lastStored == null || !now.isBefore(lastStored.ts().plus(STORE_EVERY));
        boolean outOfRange = GlucoseThresholds.classify(s.reading().mmol()) != GlucoseThresholds.Level.NONE;
        if (due || inExcursion || outOfRange) {
            buffer.addLast(s);
            Instant cutoff = now.minus(KEEP);
            while (!buffer.isEmpty() && buffer.peekFirst().ts().isBefore(cutoff)) buffer.pollFirst();
        }
        last = s;
        return s.reading();
    }

    public synchronized void injectSpike(double target) {
        excursion = new Excursion(lastValue(), target);
    }

    public synchronized void injectHypo(double target) {
        excursion = new Excursion(lastValue(), target);
    }

    public synchronized boolean excursionActive() {
        return excursion != null;
    }

    /** Stored readings within the last {@code hours} before {@code now}, oldest first, plus the latest live reading. */
    public synchronized List<GlucoseReading> history(int hours, Instant now) {
        int h = Math.max(1, Math.min(HISTORY_DAYS * 24, hours));
        Instant from = now.minus(Duration.ofHours(h));
        List<GlucoseReading> out = new ArrayList<>();
        for (Sample s : buffer) if (s.ts().isAfter(from)) out.add(s.reading());
        Sample stored = buffer.peekLast();
        if (last != null && stored != null && last.ts().isAfter(stored.ts()) && last.ts().isAfter(from)) out.add(last.reading());
        return out;
    }

    /** Number of stored readings (for tests / logging). */
    public synchronized int storedCount() {
        return buffer.size();
    }

    public synchronized Optional<GlucoseReading> latest() {
        return last == null ? Optional.empty() : Optional.of(last.reading());
    }

    // ---------------------------------------------------------------------------------------------------------

    /** Daily curve + time-scaled AR(1) noise. */
    private double natural(Instant t) {
        double dtMin = noiseAt == null ? STEP_MIN : Math.max(0, Duration.between(noiseAt, t).toMillis() / 60000.0);
        double phi = Math.pow(NOISE_PHI_5MIN, dtMin / STEP_MIN);
        noise = phi * noise + noiseRng.nextGaussian() * NOISE_SD * Math.sqrt(Math.max(0, 1 - phi * phi));
        noiseAt = t;
        return model.patternAt(t) + noise;
    }

    private double applyExcursion(double natural) {
        Excursion e = excursion;
        e.step++;
        if (e.step <= RAMP_READINGS) {
            if (e.step == RAMP_READINGS) e.peakPattern = natural;
            return e.from + (e.target - e.from) * e.step / RAMP_READINGS;
        }
        int j = e.step - RAMP_READINGS;
        if (Double.isNaN(e.peakPattern)) e.peakPattern = natural;
        if (j >= DECAY_READINGS) {
            excursion = null;
            return natural;
        }
        double w = Math.pow(1.0 - (double) j / DECAY_READINGS, 1.3);
        return natural + (e.target - e.peakPattern) * w;
    }

    private double lastValue() {
        return last == null ? 7.0 : last.reading().mmol();
    }

    /**
     * Builds a reading. Trend = slope from a reference reading to this one, using real time deltas:
     * during an excursion the reading two ticks back (last 3 readings, 5-second deltas – the jump is real);
     * otherwise the newest reading at least {@link #TREND_WINDOW} old, which on the 5-minute grid is exactly
     * "the last 3 readings" and keeps 5-second ticks from producing jittery arrows.
     */
    private Sample sample(Instant ts, double raw, boolean excursionTick) {
        double clamped = Math.max(1.8, Math.min(27.0, raw));
        double v = SkopjeTime.round1(clamped);
        Sample ref = null;
        if (excursionTick && last != null) {
            ref = last;
            Iterator<Sample> it = buffer.descendingIterator();
            while (it.hasNext()) {
                Sample s = it.next();
                if (s.ts().isBefore(last.ts())) { ref = s; break; }
            }
        } else {
            Instant cutoff = ts.minus(TREND_WINDOW);
            if (last != null && !last.ts().isAfter(cutoff)) ref = last;
            else {
                Iterator<Sample> it = buffer.descendingIterator();
                while (it.hasNext()) {
                    Sample s = it.next();
                    if (!s.ts().isAfter(cutoff)) { ref = s; break; }
                }
            }
        }
        String trend = "flat";
        if (ref != null) {
            double minutes = Duration.between(ref.ts(), ts).toMillis() / 60000.0;
            if (minutes > 0) trend = Trend.fromSlope((clamped - ref.raw()) / minutes);
        }
        return new Sample(ts, clamped, new GlucoseReading(SkopjeTime.format(ts), v, trend));
    }

    static Instant floor5(Instant t) {
        Instant m = t.truncatedTo(ChronoUnit.MINUTES);
        long epochMin = m.getEpochSecond() / 60;
        return Instant.ofEpochSecond((epochMin - Math.floorMod(epochMin, STEP_MIN)) * 60);
    }
}
