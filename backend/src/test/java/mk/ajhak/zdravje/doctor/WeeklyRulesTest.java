package mk.ajhak.zdravje.doctor;

import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.api.PatientQuestion;
import mk.ajhak.zdravje.api.WeeklyActivity;
import mk.ajhak.zdravje.telemetry.SkopjeTime;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class WeeklyRulesTest {
    static final Instant NOW = SkopjeTime.parse("2026-12-12T12:00:00+01:00");
    static final Instant FROM = NOW.minus(Duration.ofDays(7));

    static JournalEntry entry(String ts, String kind, String text, Integer sys, Integer dia, Double kg, Double glu) {
        return new JournalEntry(ts, ts, kind, text, "text", List.of(), new JournalEntry.Measurements(sys, dia, null, kg, glu));
    }

    static PatientQuestion q(String ts, String topic, String text, boolean emergency) {
        return new PatientQuestion(ts, ts, topic, text, emergency);
    }

    @Test
    void emptyWeekIsStable() {
        WeeklyActivity w = WeeklyRules.build("p", FROM, NOW, List.of(), List.of());
        assertEquals("stable", WeeklyRules.status(w, 0));
        assertEquals("Нема активност 7 дена", WeeklyRules.statusReason(w, 0));
        assertEquals(List.of("Нема прашања ни записи во овој период."), w.highlights());
    }

    @Test
    void highPressureSymptomsAndDrugQuestions() {
        WeeklyActivity w = WeeklyRules.build("p", FROM, NOW,
                List.of(q("2026-12-10T10:00:00+01:00", "drug", "Смеам ли Бруфен?", false),
                        q("2026-12-11T10:00:00+01:00", "record", "Што значи HbA1c?", false)),
                List.of(entry("2026-12-08T08:00:00+01:00", "measurement", "м", 138, 86, 88.0, null),
                        entry("2026-12-11T08:00:00+01:00", "measurement", "м", 152, 94, 90.1, 14.8),
                        entry("2026-12-11T20:00:00+01:00", "symptom", "Отекуваат нозете", null, null, null, null)));
        assertEquals("watch", WeeklyRules.status(w, 0));
        assertEquals(2, w.counts().questions());
        assertEquals(3, w.counts().entries());
        assertEquals("Отекуваат нозете", w.entries().get(0).text(), "newest first");
        assertEquals("record", w.questions().get(0).topic(), "newest first");
        String all = String.join("\n", w.highlights());
        assertTrue(all.contains("1 од 2 мерења над 140/90, највисок 152/94"), all);
        assertTrue(all.contains("„Отекуваат нозете“"), all);
        assertTrue(all.contains("до 14,8 mmol/L"), all);
        assertTrue(all.contains("+") || all.contains("2,1 kg"), all);
        assertTrue(all.contains("Прашања за лекови: 1"), all);
        assertEquals(145.0, w.vitals().avgSystolic());
    }

    @Test
    void emergenciesAndOpenAlertsAreAlert() {
        WeeklyActivity w = WeeklyRules.build("p", FROM, NOW,
                List.of(q("2026-12-12T09:00:00+01:00", "symptom", "Ме стега во градите", true)), List.of());
        assertEquals("alert", WeeklyRules.status(w, 0));
        assertTrue(w.highlights().get(0).startsWith("Итни симптоми"));
        WeeklyActivity calm = WeeklyRules.build("p", FROM, NOW,
                List.of(q("2026-12-12T09:00:00+01:00", "general", "Здраво", false)), List.of());
        assertEquals("stable", WeeklyRules.status(calm, 0));
        assertEquals("alert", WeeklyRules.status(calm, 2));
        assertEquals("2 отворени известувања", WeeklyRules.statusReason(calm, 2));
    }
}
