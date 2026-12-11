package mk.ajhak.zdravje.brief;

import mk.ajhak.zdravje.api.Brief;
import mk.ajhak.zdravje.api.GlucoseReading;
import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.telemetry.GlucoseThresholds;
import mk.ajhak.zdravje.telemetry.SkopjeTime;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deterministic brief statistics (pure functions, no Spring). */
public final class BriefStats {
    /** An episode ends only after this many consecutive readings back on the safe side (15 min) – avoids noise splits. */
    public static final int EPISODE_END_READINGS = 3;
    public static final double EVENING_HIGH = 12.0;
    private static final Pattern FLUID = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(?:l|л)\\b", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);

    private BriefStats() {}

    public static Brief.GlucoseStats glucose(List<GlucoseReading> readings) {
        if (readings == null || readings.isEmpty()) return new Brief.GlucoseStats(0, 0, 0, 0, 0, 0);
        double sum = 0, min = Double.MAX_VALUE, max = -Double.MAX_VALUE;
        int inRange = 0;
        for (GlucoseReading r : readings) {
            double v = r.mmol();
            sum += v;
            min = Math.min(min, v);
            max = Math.max(max, v);
            if (v >= GlucoseThresholds.TARGET_LOW && v <= GlucoseThresholds.TARGET_HIGH) inRange++;
        }
        double tir = Math.round(1000.0 * inRange / readings.size()) / 10.0;
        return new Brief.GlucoseStats(SkopjeTime.round1(sum / readings.size()), min, max, tir,
                episodes(readings, true, GlucoseThresholds.TARGET_LOW),
                episodes(readings, false, GlucoseThresholds.HIGH));
    }

    /**
     * Counts episodes: below {@code threshold} (low=true) or above it (low=false). An episode starts on the first
     * out-of-range reading and ends after {@link #EPISODE_END_READINGS} consecutive readings back in range.
     */
    public static int episodes(List<GlucoseReading> readings, boolean low, double threshold) {
        int count = 0, backInRange = 0;
        boolean inEpisode = false;
        for (GlucoseReading r : readings) {
            boolean out = low ? r.mmol() < threshold : r.mmol() > threshold;
            if (out) {
                if (!inEpisode) {
                    count++;
                    inEpisode = true;
                }
                backInRange = 0;
            } else if (inEpisode && ++backInRange >= EPISODE_END_READINGS) {
                inEpisode = false;
                backInRange = 0;
            }
        }
        return count;
    }

    /** Days whose evening (17:00–23:59) maximum exceeded {@link #EVENING_HIGH}. */
    public static int eveningHighDays(List<GlucoseReading> readings) {
        Set<LocalDate> days = new LinkedHashSet<>();
        for (GlucoseReading r : readings) {
            ZonedDateTime z = SkopjeTime.zoned(SkopjeTime.parse(r.ts()));
            if (z.getHour() >= 17 && r.mmol() > EVENING_HIGH) days.add(z.toLocalDate());
        }
        return days.size();
    }

    public static Brief.BpStats bp(List<JournalEntry> entries) {
        double s = 0, d = 0;
        int ns = 0, nd = 0;
        for (JournalEntry e : entries) {
            if (e.measurements() == null) continue;
            if (e.measurements().systolic() != null) { s += e.measurements().systolic(); ns++; }
            if (e.measurements().diastolic() != null) { d += e.measurements().diastolic(); nd++; }
        }
        return new Brief.BpStats(ns == 0 ? null : (double) Math.round(s / ns), nd == 0 ? null : (double) Math.round(d / nd));
    }

    /** @param entries chronological */
    public static Brief.WeightStats weight(List<JournalEntry> entries) {
        Double first = null, last = null;
        for (JournalEntry e : entries) {
            if (e.measurements() == null || e.measurements().weightKg() == null) continue;
            if (first == null) first = e.measurements().weightKg();
            last = e.measurements().weightKg();
        }
        Double delta = first == null ? null : SkopjeTime.round1(last - first);
        return new Brief.WeightStats(first, last, delta);
    }

    /** Distinct symptom texts (shortened to ~90 chars), chronological. */
    public static List<String> symptoms(List<JournalEntry> entries) {
        Set<String> out = new LinkedHashSet<>();
        for (JournalEntry e : entries) {
            if (!"symptom".equals(e.kind()) || e.text() == null) continue;
            String t = e.text().trim();
            if (t.length() > 90) {
                int cut = t.lastIndexOf(' ', 87);
                t = t.substring(0, cut > 40 ? cut : 87) + "…";
            }
            out.add(t);
            if (out.size() >= 8) break;
        }
        return List.copyOf(out);
    }

    /** Highest daily fluid amount mentioned in journal notes ("1,7 L течности"), or null. */
    public static Double maxFluidLiters(List<JournalEntry> entries) {
        Double max = null;
        for (JournalEntry e : entries) {
            String t = e.text() == null ? "" : e.text().toLowerCase();
            if (!t.contains("течност")) continue;
            Matcher m = FLUID.matcher(t);
            while (m.find()) {
                double v = Double.parseDouble(m.group(1).replace(',', '.'));
                if (v > 0.2 && v < 6 && (max == null || v > max)) max = v;
            }
        }
        return max;
    }

    /** true if a symptom mentions swelling (оток / отечени). */
    public static boolean swelling(List<JournalEntry> entries) {
        for (JournalEntry e : entries) {
            if (!"symptom".equals(e.kind()) || e.text() == null) continue;
            String t = e.text().toLowerCase();
            if (t.contains("отеч") || t.contains("оток") || t.contains("отекл")) return true;
        }
        return false;
    }
}
