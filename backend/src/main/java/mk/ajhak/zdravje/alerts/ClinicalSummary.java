package mk.ajhak.zdravje.alerts;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.GlucoseReading;
import mk.ajhak.zdravje.api.Lab;
import mk.ajhak.zdravje.api.PatientProfile;

/** Composes the concise Markdown clinical summary a GP sees on an emergency alert. Pure function, no I/O. */
public final class ClinicalSummary {

    private ClinicalSummary() {}

    public static String trendLabel(String trend) {
        if (trend == null) return "непознат";
        return switch (trend) {
            case "rising_fast" -> "брзо расте ↑↑";
            case "rising" -> "расте ↑";
            case "flat" -> "стабилен →";
            case "falling" -> "опаѓа ↓";
            case "falling_fast" -> "брзо опаѓа ↓↓";
            default -> trend;
        };
    }

    public static String sourceLabel(String triggeredBy) {
        if (triggeredBy == null) return "систем";
        return switch (triggeredBy) {
            case "chat" -> "разговор со асистентот";
            case "journal" -> "дневник на пациентот";
            case "telemetry" -> "сензор за глукоза (CGM)";
            case "simulator" -> "демо симулатор";
            default -> triggeredBy;
        };
    }

    public static String emergency(PatientProfile p, String title, String severity, String triggeredBy,
                                   String matchedText, GlucoseReading glucose, String createdAt) {
        StringBuilder sb = new StringBuilder();
        sb.append("### ").append("urgent".equals(severity) ? "Итно (urgent)" : "Итна состојба").append(": ").append(title).append("\n\n");
        if (p != null) {
            sb.append("F".equalsIgnoreCase(p.sex()) ? "**Пациентка:** " : "**Пациент:** ").append(p.fullName());
            if (p.age() > 0) sb.append(", ").append(p.age()).append(" г.");
            if (p.sex() != null) sb.append(" (").append("M".equalsIgnoreCase(p.sex()) ? "М" : "Ж").append(")");
            if (p.city() != null) sb.append(", ").append(p.city());
            sb.append("  \n");
        }
        sb.append("**Време:** ").append(AlertTimes.human(createdAt)).append("  \n");
        sb.append("**Извор:** ").append(sourceLabel(triggeredBy));
        if (matchedText != null && !matchedText.isBlank()) sb.append(" — „").append(matchedText.strip()).append("“");
        sb.append("  \n");
        sb.append("**Последна глукоза (CGM):** ");
        if (glucose != null) {
            sb.append(String.format(java.util.Locale.ROOT, "%.1f", glucose.mmol())).append(" mmol/L, тренд ")
              .append(trendLabel(glucose.trend())).append(" (").append(AlertTimes.human(glucose.ts())).append(")");
        } else {
            sb.append("нема податок");
        }
        sb.append("\n\n");

        if (p != null && p.facts() != null) {
            List<Fact> facts = p.facts();
            line(sb, "Дијагнози", facts.stream().filter(f -> "diagnosis".equals(f.kind()))
                    .map(f -> (f.code() != null ? f.code() + " " : "") + f.label()).toList());
            line(sb, "Операции", facts.stream().filter(f -> "surgery".equals(f.kind())).map(Fact::label).toList());
            line(sb, "Алергии", facts.stream().filter(f -> "allergy".equals(f.kind())).map(Fact::label).toList());
            line(sb, "Тековна терапија", facts.stream().filter(f -> "therapy".equals(f.kind()))
                    .map(ClinicalSummary::therapy).toList());
            line(sb, "Ограничувања", facts.stream().filter(f -> "limit".equals(f.kind())).map(Fact::label).toList());
        }
        if (p != null && p.labs() != null && !p.labs().isEmpty()) {
            line(sb, "Отстапени наоди (последни)", latestAbnormal(p.labs()));
        }
        sb.append("\nПациентот е упатен веднаш да повика **194** (Брза помош) или **112**.");
        return sb.toString();
    }

    private static String therapy(Fact f) {
        List<String> parts = new ArrayList<>();
        parts.add(f.label());
        if (f.dose() != null && !f.dose().isBlank()) parts.add(f.dose());
        if (f.schedule() != null && !f.schedule().isBlank()) parts.add(f.schedule());
        return String.join(", ", parts);
    }

    /** Latest value per lab code, only flagged low/high, max 6. */
    static List<String> latestAbnormal(List<Lab> labs) {
        Map<String, Lab> latest = new LinkedHashMap<>();
        for (Lab l : labs) {
            Lab cur = latest.get(l.code());
            if (cur == null || (l.date() != null && cur.date() != null && l.date().compareTo(cur.date()) > 0)) latest.put(l.code(), l);
        }
        return latest.values().stream()
                .filter(l -> !"normal".equals(l.flag()))
                .limit(6)
                .map(l -> l.code() + " " + fmt(l.value()) + " " + (l.unit() == null ? "" : l.unit())
                        + ("high".equals(l.flag()) ? " ↑" : "low".equals(l.flag()) ? " ↓" : "") + " (" + l.date() + ")")
                .collect(Collectors.toList());
    }

    private static String fmt(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static void line(StringBuilder sb, String label, List<String> items) {
        if (items.isEmpty()) return;
        sb.append("**").append(label).append(":** ").append(String.join("; ", items)).append("  \n");
    }
}
