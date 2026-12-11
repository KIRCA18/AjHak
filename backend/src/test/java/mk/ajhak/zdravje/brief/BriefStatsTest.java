package mk.ajhak.zdravje.brief;

import mk.ajhak.zdravje.api.Brief;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.GlucoseReading;
import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.api.Lab;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BriefStatsTest {

    /** Readings 5 min apart starting 2026-12-10 00:00 (+01:00). */
    static List<GlucoseReading> series(double... values) {
        List<GlucoseReading> out = new ArrayList<>();
        LocalDateTime t = LocalDateTime.parse("2026-12-10T00:00:00");
        for (double v : values) {
            out.add(new GlucoseReading(t.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) + "+01:00", v, "flat"));
            t = t.plusMinutes(5);
        }
        return out;
    }

    static JournalEntry entry(String ts, String kind, String text, Integer sys, Integer dia, Double kg) {
        return new JournalEntry("x", ts, kind, text, "text", List.of(), new JournalEntry.Measurements(sys, dia, null, kg, null));
    }

    @Test
    void symptomSentencesJoinWithoutDoublePunctuation() {
        assertEquals("Замор; Отечени глуждови.", BriefService.joinSentences(List.of("Замор.", " Отечени глуждови. ")));
        assertEquals("", BriefService.joinSentences(List.of()));
    }

    @Test
    void glucoseStatsAndTimeInRange() {
        // 10 readings: 2 below 3.9, 6 in range, 2 above 10 (one of them > 13.9)
        Brief.GlucoseStats g = BriefStats.glucose(series(3.5, 3.7, 5.0, 6.0, 7.0, 8.0, 9.0, 10.0, 12.0, 14.5));
        assertEquals(60.0, g.timeInRangePct(), 1e-9);
        assertEquals(3.5, g.min());
        assertEquals(14.5, g.max());
        assertEquals(7.9, g.avg(), 1e-9);
        assertEquals(1, g.hypoEvents());
        assertEquals(1, g.hyperEvents());
    }

    @Test
    void episodeCountingWithHysteresis() {
        // brief dip back into range (2 readings) does not split an episode; 3 in-range readings end it
        List<GlucoseReading> s = series(7, 3.6, 3.8, 4.0, 4.1, 3.7, 4.2, 4.5, 5.0, 3.5, 3.4, 6.0);
        assertEquals(2, BriefStats.episodes(s, true, 3.9));
        assertEquals(0, BriefStats.episodes(s, false, 13.9));
        assertEquals(2, BriefStats.episodes(series(14.2, 14.0, 13.0, 12.0, 11.0, 14.1), false, 13.9));
        assertEquals(0, BriefStats.glucose(List.of()).hypoEvents());
    }

    @Test
    void eveningHighs() {
        List<GlucoseReading> s = new ArrayList<>();
        s.add(new GlucoseReading("2026-12-04T21:00:00+01:00", 13.4, "flat"));
        s.add(new GlucoseReading("2026-12-04T21:05:00+01:00", 13.6, "flat"));
        s.add(new GlucoseReading("2026-12-08T21:30:00+01:00", 14.2, "flat"));
        s.add(new GlucoseReading("2026-12-09T09:00:00+01:00", 12.5, "flat")); // morning, not counted
        assertEquals(2, BriefStats.eveningHighDays(s));
    }

    @Test
    void bpWeightSymptomsFluid() {
        List<JournalEntry> e = List.of(
                entry("2026-12-01T07:30:00+01:00", "measurement", "Тежина 88,2", 128, 78, 88.2),
                entry("2026-12-05T07:30:00+01:00", "measurement", "Тежина 88,7", 132, 82, 88.7),
                entry("2026-12-09T21:30:00+01:00", "symptom", "Навечер малку отечени глуждови, чорапите оставаат трага.", null, null, null),
                entry("2026-12-09T21:40:00+01:00", "symptom", "Навечер малку отечени глуждови, чорапите оставаат трага.", null, null, null),
                entry("2026-12-10T20:30:00+01:00", "note", "Денес вкупно околу 1,7 L течности (со чорбата и чајот).", null, null, null),
                entry("2026-12-11T07:40:00+01:00", "measurement", "Тежина 89,6", 134, 82, 89.6));
        Brief.BpStats bp = BriefStats.bp(e);
        assertEquals(131.0, bp.avgSystolic());
        assertEquals(81.0, bp.avgDiastolic());
        Brief.WeightStats w = BriefStats.weight(e);
        assertEquals(88.2, w.first());
        assertEquals(89.6, w.last());
        assertEquals(1.4, w.deltaKg(), 1e-9);
        assertEquals(1, BriefStats.symptoms(e).size(), "distinct");
        assertTrue(BriefStats.swelling(e));
        assertEquals(1.7, BriefStats.maxFluidLiters(e), 1e-9);
        assertNull(BriefStats.bp(List.of()).avgSystolic());
        assertNull(BriefStats.weight(List.of()).deltaKg());
    }

    @Test
    void questionsArePhrasedAsQuestions() {
        Brief.Stats stats = new Brief.Stats(new Brief.GlucoseStats(8.4, 5.9, 14.2, 82.0, 0, 1),
                new Brief.BpStats(131.0, 81.0), new Brief.WeightStats(88.2, 89.6, 1.4));
        List<Fact> facts = List.of(
                new Fact("F8", "therapy", "Глукофаж (метформин)", "", null, null, "D3", List.of(), List.of(), "metformin", null, "1000 mg", null),
                new Fact("F11", "therapy", "Фуросемид", "", null, null, "D8", List.of(), List.of(), "furosemide", null, "40 mg", null));
        List<Lab> labs = List.of(
                new Lab("K", "Калиум", 5.1, "mmol/L", "3.5–5.1", "normal", "2026-11-20", "D6"),
                new Lab("K", "Калиум", 4.7, "mmol/L", "3.5–5.1", "normal", "2026-05-28", "D5"),
                new Lab("HbA1c", "HbA1c", 7.4, "%", "", "high", "2026-05-28", "D5"),
                new Lab("HbA1c", "HbA1c", 8.1, "%", "", "high", "2026-11-20", "D6"));
        BriefQuestions.Output out = BriefQuestions.build(new BriefQuestions.Input(stats, 2, true, 1.7, 1.5, facts, labs));
        List<String> q = out.questions();
        assertTrue(q.size() >= 4 && q.size() <= BriefQuestions.MAX, q.toString());
        q.forEach(s -> assertTrue(s.endsWith("?"), s));
        assertTrue(q.stream().anyMatch(s -> s.contains("Глукофаж") && s.contains("2 вечери")));
        assertTrue(q.stream().anyMatch(s -> s.contains("1,4 kg") && s.contains("Фуросемид") && s.contains("глуждови")));
        assertTrue(q.stream().anyMatch(s -> s.contains("1,7 L")));
        assertTrue(q.stream().anyMatch(s -> s.contains("Калиумот ми е 5,1")));
        assertTrue(out.docIds().containsAll(List.of("D3", "D8", "D6")));
    }

    @Test
    void templateNarrativeCitesSources() {
        Brief.Stats stats = new Brief.Stats(new Brief.GlucoseStats(8.4, 5.9, 14.2, 82.0, 0, 1),
                new Brief.BpStats(131.0, 81.0), new Brief.WeightStats(88.2, 89.6, 1.4));
        String t = BriefService.template("previsit", 14, stats, 2, List.of("Отечени глуждови"), 1.5, 1.7,
                List.of(new Lab("K", "Калиум", 5.1, "mmol/L", "", "normal", "2026-11-20", "D6")));
        assertTrue(t.contains("[D3]") && t.contains("[D8]") && t.contains("[D6]"));
        assertTrue(t.contains("+1,4 kg") && t.contains("82,0%") && t.contains("131/81"));
    }
}
