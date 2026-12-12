package mk.ajhak.zdravje.doctor;

import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.api.PatientQuestion;
import mk.ajhak.zdravje.api.WeeklyActivity;
import mk.ajhak.zdravje.telemetry.GlucoseThresholds;
import mk.ajhak.zdravje.telemetry.SkopjeTime;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Deterministic weekly summary of what a patient asked and entered (no LLM): counts, topics, vitals and
 * plain-language highlights for the doctor, plus the list status (alert / watch / stable).
 */
public final class WeeklyRules {
    public static final int BP_SYS_HIGH = 140;
    public static final int BP_DIA_HIGH = 90;
    public static final double WEIGHT_JUMP_KG = 2.0;
    static final int QUOTE_MAX = 80;

    static final Map<String, String> TOPIC_LABELS = Map.of(
            "drug", "Лекови",
            "record", "Наоди и терапија",
            "symptom", "Симптоми",
            "lifestyle", "Исхрана и навики",
            "general", "Општо");

    private WeeklyRules() {}

    public static String topicLabel(String topic) {
        return TOPIC_LABELS.getOrDefault(topic == null ? "general" : topic, "Општо");
    }

    /** @param questions and entries in any order; both are returned newest first */
    public static WeeklyActivity build(String patientId, Instant from, Instant to,
                                       List<PatientQuestion> questions, List<JournalEntry> entries) {
        List<PatientQuestion> qs = new ArrayList<>(questions);
        qs.sort(Comparator.comparing((PatientQuestion q) -> SkopjeTime.parse(q.ts())).reversed());
        List<JournalEntry> es = new ArrayList<>(entries);
        es.sort(Comparator.comparing((JournalEntry e) -> SkopjeTime.parse(e.ts())).reversed());

        int symptoms = 0, measurements = 0, meals = 0, notes = 0, photos = 0, voice = 0;
        for (JournalEntry e : es) {
            switch (e.kind() == null ? "" : e.kind()) {
                case "symptom" -> symptoms++;
                case "measurement" -> measurements++;
                case "meal" -> meals++;
                default -> notes++;
            }
            if ("photo".equals(e.source())) photos++;
            if ("voice".equals(e.source())) voice++;
        }
        int emergencies = (int) qs.stream().filter(PatientQuestion::emergency).count();
        WeeklyActivity.Counts counts = new WeeklyActivity.Counts(qs.size(), es.size(), symptoms, measurements, meals,
                notes, photos, voice, emergencies);

        Map<String, Integer> byTopic = new LinkedHashMap<>();
        for (PatientQuestion q : qs) byTopic.merge(q.topic() == null ? "general" : q.topic(), 1, Integer::sum);
        List<WeeklyActivity.Topic> topics = byTopic.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .map(t -> new WeeklyActivity.Topic(t.getKey(), topicLabel(t.getKey()), t.getValue()))
                .toList();

        WeeklyActivity.Vitals vitals = vitals(es);
        return new WeeklyActivity(patientId, SkopjeTime.format(from), SkopjeTime.format(to), counts, topics,
                highlights(counts, vitals, qs, es), vitals, List.copyOf(qs), List.copyOf(es));
    }

    static WeeklyActivity.Vitals vitals(List<JournalEntry> newestFirst) {
        double sysSum = 0, diaSum = 0, gluSum = 0;
        int bpN = 0, gluN = 0, readings = 0;
        Integer maxSys = null, maxDia = null;
        Double maxGlu = null, minGlu = null, wFirst = null, wLast = null;
        for (int i = newestFirst.size() - 1; i >= 0; i--) {           // oldest first
            JournalEntry.Measurements m = newestFirst.get(i).measurements();
            if (m == null) continue;
            boolean any = false;
            if (m.systolic() != null && m.diastolic() != null) {
                sysSum += m.systolic();
                diaSum += m.diastolic();
                bpN++;
                any = true;
                if (maxSys == null || m.systolic() > maxSys) { maxSys = m.systolic(); maxDia = m.diastolic(); }
            }
            if (m.glucoseMmol() != null) {
                gluSum += m.glucoseMmol();
                gluN++;
                any = true;
                if (maxGlu == null || m.glucoseMmol() > maxGlu) maxGlu = m.glucoseMmol();
                if (minGlu == null || m.glucoseMmol() < minGlu) minGlu = m.glucoseMmol();
            }
            if (m.weightKg() != null) {
                if (wFirst == null) wFirst = m.weightKg();
                wLast = m.weightKg();
                any = true;
            }
            if (m.pulse() != null) any = true;
            if (any) readings++;
        }
        return new WeeklyActivity.Vitals(
                bpN == 0 ? null : (double) Math.round(sysSum / bpN), bpN == 0 ? null : (double) Math.round(diaSum / bpN),
                maxSys, maxDia, gluN == 0 ? null : SkopjeTime.round1(gluSum / gluN), maxGlu, minGlu, wFirst, wLast,
                readings);
    }

    static List<String> highlights(WeeklyActivity.Counts c, WeeklyActivity.Vitals v,
                                   List<PatientQuestion> qs, List<JournalEntry> es) {
        List<String> out = new ArrayList<>();
        if (c.emergencies() > 0) {
            out.add("Итни симптоми во разговорот: " + c.emergencies() + (c.emergencies() == 1 ? " пат" : " пати")
                    + ", активиран е протоколот за итни состојби.");
        }
        List<String> symptoms = es.stream().filter(e -> "symptom".equals(e.kind())).limit(3)
                .map(e -> quote(e.text())).toList();
        if (!symptoms.isEmpty()) out.add("Пријавени симптоми: " + String.join(", ", symptoms) + ".");
        if (bpHigh(v)) {
            long high = es.stream().map(JournalEntry::measurements)
                    .filter(m -> m != null && m.systolic() != null && m.diastolic() != null
                            && (m.systolic() >= BP_SYS_HIGH || m.diastolic() >= BP_DIA_HIGH)).count();
            out.add("Покачен притисок: " + high + " од " + bpCount(es) + " мерења над " + BP_SYS_HIGH + "/" + BP_DIA_HIGH
                    + ", највисок " + v.maxSystolic() + "/" + v.maxDiastolic() + " mmHg.");
        }
        if (v.maxGlucose() != null && v.maxGlucose() > GlucoseThresholds.HIGH) {
            out.add("Висок шеќер во дневникот: до " + SkopjeTime.mk(v.maxGlucose()) + " mmol/L.");
        }
        if (v.minGlucose() != null && v.minGlucose() < GlucoseThresholds.TARGET_LOW) {
            out.add("Низок шеќер во дневникот: до " + SkopjeTime.mk(v.minGlucose()) + " mmol/L.");
        }
        if (weightJump(v)) {
            out.add("Тежината се зголеми за " + SkopjeTime.mk(v.weightLast() - v.weightFirst()) + " kg ("
                    + SkopjeTime.mk(v.weightFirst()) + " → " + SkopjeTime.mk(v.weightLast()) + " kg).");
        }
        List<PatientQuestion> drug = qs.stream().filter(q -> "drug".equals(q.topic())).toList();
        if (!drug.isEmpty()) {
            out.add("Прашања за лекови: " + drug.size() + " (видете го резимето на разговорите).");
        }
        if (c.questions() == 0 && c.entries() == 0) out.add("Нема прашања ни записи во овој период.");
        else if (out.isEmpty()) out.add("Без отстапувања во внесеното во овој период.");
        return out;
    }

    /** alert | watch | stable */
    public static String status(WeeklyActivity w, int openAlerts) {
        if (openAlerts > 0 || w.counts().emergencies() > 0) return "alert";
        if (!concerns(w).isEmpty()) return "watch";
        return "stable";
    }

    public static String statusReason(WeeklyActivity w, int openAlerts) {
        if (openAlerts > 0) return openAlerts == 1 ? "1 отворено известување" : openAlerts + " отворени известувања";
        if (w.counts().emergencies() > 0) return "Итни симптоми оваа недела";
        List<String> c = concerns(w);
        if (!c.isEmpty()) return String.join(", ", c);
        return w.counts().questions() + w.counts().entries() == 0 ? "Нема активност 7 дена" : "Без отстапувања";
    }

    static List<String> concerns(WeeklyActivity w) {
        List<String> out = new ArrayList<>();
        WeeklyActivity.Vitals v = w.vitals();
        if (bpHigh(v)) out.add("Покачен притисок");
        if (v.maxGlucose() != null && v.maxGlucose() > GlucoseThresholds.HIGH) out.add("Висок шеќер");
        if (v.minGlucose() != null && v.minGlucose() < GlucoseThresholds.TARGET_LOW) out.add("Низок шеќер");
        if (weightJump(v)) out.add("Пораст на тежина");
        if (w.counts().symptoms() > 0) out.add("Нови симптоми");
        return out;
    }

    private static boolean bpHigh(WeeklyActivity.Vitals v) {
        return v.maxSystolic() != null && (v.maxSystolic() >= BP_SYS_HIGH || v.maxDiastolic() >= BP_DIA_HIGH);
    }

    private static boolean weightJump(WeeklyActivity.Vitals v) {
        return v.weightFirst() != null && v.weightLast() != null && v.weightLast() - v.weightFirst() >= WEIGHT_JUMP_KG - 1e-9;
    }

    private static long bpCount(List<JournalEntry> es) {
        return es.stream().map(JournalEntry::measurements)
                .filter(m -> m != null && m.systolic() != null && m.diastolic() != null).count();
    }

    static String quote(String text) {
        String t = text == null ? "" : text.strip().replaceAll("\\s+", " ");
        if (t.length() > QUOTE_MAX) t = t.substring(0, QUOTE_MAX - 1).strip() + "…";
        return "„" + t + "“";
    }
}
