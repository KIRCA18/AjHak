package mk.ajhak.zdravje.journal;

import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.telemetry.GlucoseThresholds;
import mk.ajhak.zdravje.telemetry.SkopjeTime;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Deterministic rules for measurements typed into the journal (no LLM). Produces at most one doctor alert
 * (highest priority wins, all findings listed in the summary).
 */
public final class JournalAlertRules {
    public static final int SYSTOLIC_HIGH = 180;
    public static final int DIASTOLIC_HIGH = 110;
    public static final int SYSTOLIC_LOW = 90;
    public static final int PULSE_HIGH = 120;
    public static final int PULSE_LOW = 45;
    public static final double WEIGHT_JUMP_KG = 2.0;
    public static final Duration WEIGHT_WINDOW = Duration.ofDays(3);

    public record Finding(String priority, String title, String detail) {}

    public record Outcome(String priority, String title, List<Finding> findings) {
        public String summaryMarkdown(String entryText) {
            StringBuilder sb = new StringBuilder();
            for (Finding f : findings) sb.append("- **").append(f.title()).append(":** ").append(f.detail()).append('\n');
            sb.append("\n**Запис во дневникот:** ").append(entryText);
            return sb.toString();
        }
    }

    private JournalAlertRules() {}

    /** Journal glucose that is an emergency by the same rule as the CGM (&lt; 3.0 or &gt; 20.0). */
    public static boolean glucoseEmergency(JournalEntry.Measurements m) {
        if (m == null || m.glucoseMmol() == null) return false;
        GlucoseThresholds.Level l = GlucoseThresholds.classify(m.glucoseMmol());
        return l == GlucoseThresholds.Level.EMERGENCY_LOW || l == GlucoseThresholds.Level.EMERGENCY_HIGH;
    }

    /**
     * @param ts     time of the new entry
     * @param m      its measurements (may be null)
     * @param recent earlier entries (any order); only weights within 3 days before {@code ts} are used
     */
    public static Optional<Outcome> evaluate(Instant ts, JournalEntry.Measurements m, List<JournalEntry> recent) {
        if (m == null) return Optional.empty();
        List<Finding> out = new ArrayList<>();
        if (m.systolic() != null && m.systolic() >= SYSTOLIC_HIGH || m.diastolic() != null && m.diastolic() >= DIASTOLIC_HIGH) {
            out.add(new Finding("high", "Многу висок крвен притисок", bp(m) + " (праг ≥ 180/110)"));
        } else if (m.systolic() != null && m.systolic() < SYSTOLIC_LOW) {
            out.add(new Finding("high", "Низок крвен притисок", bp(m) + " (систолен под 90)"));
        }
        if (m.pulse() != null && (m.pulse() > PULSE_HIGH || m.pulse() < PULSE_LOW)) {
            out.add(new Finding("high", m.pulse() > PULSE_HIGH ? "Забрзан пулс" : "Бавен пулс", m.pulse() + " удари/мин"));
        }
        if (m.weightKg() != null) {
            Double min = null;
            for (JournalEntry e : recent) {
                if (e.measurements() == null || e.measurements().weightKg() == null) continue;
                Instant t = SkopjeTime.parse(e.ts());
                if (!t.isBefore(ts) || t.isBefore(ts.minus(WEIGHT_WINDOW))) continue;
                if (min == null || e.measurements().weightKg() < min) min = e.measurements().weightKg();
            }
            if (min != null && m.weightKg() - min >= WEIGHT_JUMP_KG - 1e-9) {
                out.add(new Finding("high", "Нагло зголемување на тежината",
                        "+" + SkopjeTime.mk(m.weightKg() - min) + " kg за 3 дена (" + SkopjeTime.mk(min) + " → "
                                + SkopjeTime.mk(m.weightKg()) + " kg) – можно задржување течност кај срцева слабост"));
            }
        }
        if (m.glucoseMmol() != null) {
            switch (GlucoseThresholds.classify(m.glucoseMmol())) {
                case LOW -> out.add(new Finding("high", "Низок шеќер", SkopjeTime.mk(m.glucoseMmol()) + " mmol/L (под 3,9)"));
                case HIGH -> out.add(new Finding("info", "Висок шеќер", SkopjeTime.mk(m.glucoseMmol()) + " mmol/L (над 13,9)"));
                default -> { }
            }
        }
        if (out.isEmpty()) return Optional.empty();
        String priority = out.stream().anyMatch(f -> "high".equals(f.priority())) ? "high" : "info";
        String title = out.size() == 1 ? out.get(0).title() : out.get(0).title() + " (+" + (out.size() - 1) + ")";
        return Optional.of(new Outcome(priority, "Дневник: " + title, out));
    }

    private static String bp(JournalEntry.Measurements m) {
        return (m.systolic() == null ? "?" : m.systolic()) + "/" + (m.diastolic() == null ? "?" : m.diastolic()) + " mmHg";
    }
}
