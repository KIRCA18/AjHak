package mk.ajhak.zdravje.journal;

import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.telemetry.SkopjeTime;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class JournalRulesTest {
    static final Instant NOW = SkopjeTime.parse("2026-12-11T08:00:00+01:00");

    static JournalEntry.Measurements m(Integer sys, Integer dia, Integer pulse, Double kg, Double glu) {
        return new JournalEntry.Measurements(sys, dia, pulse, kg, glu);
    }

    static JournalEntry weightAt(String ts, double kg) {
        return new JournalEntry("w", ts, "measurement", "Тежина", "text", List.of(), m(null, null, null, kg, null));
    }

    @Test
    void normalMeasurementsRaiseNothing() {
        assertTrue(JournalAlertRules.evaluate(NOW, m(134, 82, 71, 89.6, 8.6), List.of(weightAt("2026-12-09T07:35:00+01:00", 89.3))).isEmpty());
        assertTrue(JournalAlertRules.evaluate(NOW, null, List.of()).isEmpty());
    }

    @Test
    void highBloodPressure() {
        Optional<JournalAlertRules.Outcome> o = JournalAlertRules.evaluate(NOW, m(185, 95, 80, null, null), List.of());
        assertTrue(o.isPresent());
        assertEquals("high", o.get().priority());
        assertTrue(o.get().title().contains("притисок"));
        assertTrue(JournalAlertRules.evaluate(NOW, m(150, 112, null, null, null), List.of()).isPresent(), "diastolic ≥ 110");
        assertTrue(JournalAlertRules.evaluate(NOW, m(179, 100, null, null, null), List.of()).isEmpty());
    }

    @Test
    void weightJumpWithinThreeDays() {
        List<JournalEntry> recent = List.of(
                weightAt("2026-12-07T07:30:00+01:00", 86.0),  // older than 3 days → ignored
                weightAt("2026-12-08T09:00:00+01:00", 88.1),
                weightAt("2026-12-10T07:30:00+01:00", 89.0));
        Optional<JournalAlertRules.Outcome> o = JournalAlertRules.evaluate(NOW, m(null, null, null, 90.1, null), recent);
        assertTrue(o.isPresent());
        assertEquals("high", o.get().priority());
        assertTrue(o.get().summaryMarkdown("x").contains("+2,0 kg"));
        assertTrue(JournalAlertRules.evaluate(NOW, m(null, null, null, 89.9, null), recent).isEmpty(), "+1.8 kg is below the rule");
    }

    @Test
    void journalGlucoseRules() {
        assertTrue(JournalAlertRules.glucoseEmergency(m(null, null, null, null, 2.7)));
        assertTrue(JournalAlertRules.glucoseEmergency(m(null, null, null, null, 21.0)));
        assertFalse(JournalAlertRules.glucoseEmergency(m(null, null, null, null, 3.5)));
        assertEquals("high", JournalAlertRules.evaluate(NOW, m(null, null, null, null, 3.5), List.of()).orElseThrow().priority());
        assertEquals("info", JournalAlertRules.evaluate(NOW, m(null, null, null, null, 14.6), List.of()).orElseThrow().priority());
        assertTrue(JournalAlertRules.evaluate(NOW, m(null, null, 130, null, null), List.of()).isPresent(), "pulse > 120");
    }

    @Test
    void inputValidation() {
        assertEquals("symptom", JournalService.normalizeKind(" Symptom "));
        assertEquals("note", JournalService.normalizeKind(null));
        assertThrows(ResponseStatusException.class, () -> JournalService.normalizeKind("diary"));
        assertThrows(ResponseStatusException.class, () -> JournalService.validate(m(400, 80, null, null, null)));
        JournalService.validate(m(120, 80, 70, 88.0, 7.0));
    }

    @Test
    void seedParsingAndShiftToToday() {
        String json = """
                [ {"id":"j-001","ts":"2026-12-01T07:30:00+01:00","kind":"measurement","text":"Тежина 88,2 kg",
                   "source":"text","attachments":[],"measurements":{"systolic":128,"diastolic":78,"pulse":66,"weightKg":88.2,"glucoseMmol":null}},
                  {"id":"j-026","ts":"2026-12-11T08:10:00+01:00","kind":"meal","text":"Појадок"} ]""";
        List<JournalEntry> parsed = JournalSeedLoader.parse(JsonMapper.builder().build().readTree(json));
        assertEquals(2, parsed.size());
        assertEquals(88.2, parsed.get(0).measurements().weightKg());
        assertNull(parsed.get(1).measurements().weightKg());
        assertSame(parsed, JournalSeedLoader.shiftToToday(parsed, LocalDate.parse("2026-12-11")));
        List<JournalEntry> shifted = JournalSeedLoader.shiftToToday(parsed, LocalDate.parse("2026-12-13"));
        assertEquals("2026-12-03T07:30:00+01:00", shifted.get(0).ts());
        assertEquals("2026-12-13T08:10:00+01:00", shifted.get(1).ts());
    }

    @Test
    void uploadSniffing() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0, 0, 0, 13};
        byte[] jpg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1};
        byte[] webm = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3, 1, 0, 0, 0, 0, 0, 0, 0x1F};
        byte[] wav = "RIFF\0\0\0\0WAVEfmt ".getBytes(StandardCharsets.ISO_8859_1);
        assertEquals("png", UploadStore.imageExt(png, "image/png"));
        assertEquals("jpg", UploadStore.imageExt(jpg, "image/jpeg"));
        assertNull(UploadStore.imageExt(png, "text/html"), "declared type must be an image");
        assertNull(UploadStore.imageExt("<html><body>hi".getBytes(StandardCharsets.UTF_8), "image/png"), "content must be an image");
        assertEquals("webm", UploadStore.audioExt(webm, "audio/webm;codecs=opus"));
        assertEquals("wav", UploadStore.audioExt(wav, "audio/wav"));
        assertNull(UploadStore.audioExt(png, "audio/webm"));
    }
}
