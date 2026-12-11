package mk.ajhak.zdravje.telemetry;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Deterministic, noise-free daily glucose pattern for a T2DM patient on metformin:
 * overnight ~6.7–7.2, dawn rise to ~7.6, post-meal peaks ~9.5–11.5 after breakfast/lunch/dinner.
 * Per-day parameters come from {@code seed + epochDay}, so any date always has the same curve.
 * <p>
 * Journal "anchors" (meal times and glucose measurements from journal-seed.json) bend the curve so CGM and
 * journal tell the same story: a fasting measurement sets that day's base level, a post-meal measurement
 * sets that meal's amplitude (e.g. 13.6 mmol/L two hours after a pasta dinner).
 */
public final class GlucoseModel {

    /** Glucose measured at a time (from the journal). */
    public record Anchor(Instant ts, double mmol) {}

    /** A meal time noted in the journal. */
    public record MealHint(Instant ts) {}

    record MealPlan(Instant start, double amp, double tpMin) {
        double at(Instant t) {
            double m = Duration.between(start, t).toSeconds() / 60.0;
            if (m <= 0 || m > 420) return 0;
            double x = m / tpMin;
            return amp * x * Math.exp(1 - x);
        }
    }

    record DayPlan(double baseOffset, List<MealPlan> meals) {}

    private final long seed;
    private final List<Anchor> anchors;
    private final List<MealHint> mealHints;
    private final Map<LocalDate, DayPlan> cache = new HashMap<>();

    public GlucoseModel(long seed, List<Anchor> anchors, List<MealHint> mealHints) {
        this.seed = seed;
        this.anchors = anchors == null ? List.of() : List.copyOf(anchors);
        this.mealHints = mealHints == null ? List.of() : List.copyOf(mealHints);
    }

    public long seed() { return seed; }

    /** Noise-free value at {@code t}. */
    public synchronized double patternAt(Instant t) {
        ZonedDateTime z = SkopjeTime.zoned(t);
        LocalDate d = z.toLocalDate();
        DayPlan today = plan(d);
        DayPlan yesterday = plan(d.minusDays(1));
        double v = base(z) + today.baseOffset();
        for (MealPlan m : today.meals()) v += m.at(t);
        for (MealPlan m : yesterday.meals()) v += m.at(t);
        return v;
    }

    /** Overnight dip around 03:00, dawn rise around 06:30. Without the per-day offset. */
    static double base(ZonedDateTime z) {
        double h = z.getHour() + z.getMinute() / 60.0;
        double dawn = 0.6 * Math.exp(-Math.pow(h - 6.5, 2) / (2 * 1.5 * 1.5));
        double nightDip = -0.3 * Math.exp(-Math.pow(h - 3.0, 2) / 2.0);
        return 7.0 + dawn + nightDip;
    }

    private DayPlan plan(LocalDate d) {
        DayPlan p = cache.get(d);
        if (p == null) {
            p = buildPlan(d);
            cache.put(d, p);
        }
        return p;
    }

    private DayPlan buildPlan(LocalDate d) {
        Random r = new Random(seed * 31 + d.toEpochDay());
        double baseOffset = -0.3 + r.nextDouble() * 0.6;
        Instant breakfast = at(d, LocalTime.of(7, 45), jitter(r, 20));
        Instant lunch = at(d, LocalTime.of(13, 30), jitter(r, 30));
        Instant dinner = at(d, LocalTime.of(19, 30), jitter(r, 30));
        double ampB = 2.4 + r.nextDouble() * 1.0;
        double ampL = 2.0 + r.nextDouble() * 1.4;
        double ampD = 2.4 + r.nextDouble() * 1.4;

        // journal meal times override the defaults
        for (MealHint h : mealHints) {
            ZonedDateTime z = SkopjeTime.zoned(h.ts());
            if (!z.toLocalDate().equals(d)) continue;
            double hour = z.getHour() + z.getMinute() / 60.0;
            if (hour >= 5 && hour < 10.5) breakfast = h.ts();
            else if (hour >= 11 && hour < 16) lunch = h.ts();
            else if (hour >= 17 && hour < 22.5) dinner = h.ts();
        }

        List<Anchor> dayAnchors = new ArrayList<>();
        for (Anchor a : anchors) if (SkopjeTime.zoned(a.ts()).toLocalDate().equals(d)) dayAnchors.add(a);

        // fasting anchors (before 10:30) push breakfast after the measurement
        for (Anchor a : dayAnchors) {
            ZonedDateTime z = SkopjeTime.zoned(a.ts());
            if (z.getHour() + z.getMinute() / 60.0 < 10.5 && !breakfast.isAfter(a.ts())) {
                breakfast = a.ts().plus(Duration.ofMinutes(15));
            }
        }

        List<MealPlan> meals = new ArrayList<>(List.of(
                new MealPlan(breakfast, ampB, 50),
                new MealPlan(lunch, ampL, 55),
                new MealPlan(dinner, ampD, 60)));
        DayPlan provisional = new DayPlan(baseOffset, meals);

        for (Anchor a : dayAnchors) {
            ZonedDateTime z = SkopjeTime.zoned(a.ts());
            // which meal (started ≤ 5 h before) is the anchor measuring?
            int idx = -1;
            for (int i = 0; i < meals.size(); i++) {
                long mins = Duration.between(meals.get(i).start(), a.ts()).toMinutes();
                if (mins > 0 && mins <= 300) idx = i;
            }
            if (idx < 0) {
                // fasting / between meals: shift the day's base so the curve passes through the anchor
                double without = valueWith(z, provisional, d);
                baseOffset = clamp(baseOffset + (a.mmol() - without), -1.5, 1.5);
                provisional = new DayPlan(baseOffset, meals);
            } else {
                MealPlan m = meals.get(idx);
                double tp = 75; // heavier, carb-rich meal → slower, longer peak
                MealPlan unit = new MealPlan(m.start(), 1.0, tp);
                double shape = unit.at(a.ts());
                if (shape < 0.15) continue;
                List<MealPlan> others = new ArrayList<>(meals);
                others.set(idx, new MealPlan(m.start(), 0, tp));
                double without = valueWith(z, new DayPlan(baseOffset, others), d);
                double amp = clamp((a.mmol() - without) / shape, 1.0, 9.0);
                meals.set(idx, new MealPlan(m.start(), amp, tp));
                provisional = new DayPlan(baseOffset, meals);
            }
        }
        return new DayPlan(baseOffset, List.copyOf(meals));
    }

    private double valueWith(ZonedDateTime z, DayPlan dayPlan, LocalDate d) {
        double v = base(z) + dayPlan.baseOffset();
        for (MealPlan m : dayPlan.meals()) v += m.at(z.toInstant());
        for (MealPlan m : plan(d.minusDays(1)).meals()) v += m.at(z.toInstant());
        return v;
    }

    private static Instant at(LocalDate d, LocalTime t, int jitterMin) {
        return d.atTime(t).plusMinutes(jitterMin).atZone(SkopjeTime.ZONE).toInstant();
    }

    private static int jitter(Random r, int max) {
        return r.nextInt(2 * max + 1) - max;
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
