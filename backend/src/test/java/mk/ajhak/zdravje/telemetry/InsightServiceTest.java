package mk.ajhak.zdravje.telemetry;

import mk.ajhak.zdravje.ai.LlmResult;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.GlucoseReading;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class InsightServiceTest {
    static Fact fact(String id, String kind, String label, String code, String doc, String ingredient) {
        return new Fact(id, kind, label, "", code, null, doc, List.of(), List.of(), ingredient, null, null, null);
    }

    static final List<Fact> FACTS = List.of(
            fact("F1", "diagnosis", "Дијабетес мелитус тип 2", "E11", "D3", null),
            fact("F2", "diagnosis", "Хронична срцева слабост", "I50.2", "D2", null),
            fact("F3", "diagnosis", "Висок крвен притисок", "I10", "D1", null),
            fact("F8", "therapy", "Глукофаж (метформин)", null, "D3", "metformin"),
            fact("F14", "limit", "Диета со малку сол: до 2000 mg натриум дневно", null, "D8", null),
            fact("F15", "limit", "Ограничување на течности: до 1,5 L дневно", null, "D8", null),
            fact("F16", "device", "Сензор за глукоза (CGM)", null, "D3", null));

    @Test
    void usedFactIdsFromRecord() {
        assertEquals(List.of("F1", "F2", "F14", "F15", "F16"), InsightService.usedFactIds("glucose_high", FACTS));
        assertEquals(List.of("F1", "F8", "F15", "F16"), InsightService.usedFactIds("glucose_low", FACTS));
        assertEquals(List.of("F1", "F2", "F14", "F15", "F16"), InsightService.usedFactIds("glucose_high", List.of()));
    }

    @Test
    void highTemplateRespectsHeartFailureLimits() {
        GlucoseReading r = new GlucoseReading("2026-12-11T20:30:00+01:00", 15.8, "rising_fast");
        String t = InsightService.templateHigh(r, InsightService.DocTags.from(FACTS));
        assertTrue(t.contains("15,8 mmol/L"));
        assertTrue(t.contains("[D3]") && t.contains("[D8]"));
        assertTrue(t.contains("2000 mg") && t.contains("1,5 L"));
        assertTrue(t.contains("сирење") && t.contains("туршија"), "names salty foods to avoid");
        assertTrue(t.contains("прошетка") && t.contains("1–2 часа") && t.contains("матичниот лекар"));
        assertTrue(t.contains("без леб"), "evening meal suggestion");
        assertFalse(t.toLowerCase().contains("инсулин"));
    }

    @Test
    void lowTemplateIs15_15Rule() {
        GlucoseReading r = new GlucoseReading("2026-12-11T15:30:00+01:00", 3.4, "falling_fast");
        String t = InsightService.templateLow(r, InsightService.DocTags.from(List.of()));
        assertTrue(t.contains("3,4 mmol/L"));
        assertTrue(t.contains("15 g") && t.contains("15 минути") && t.contains("194") && t.contains("семејството"));
        assertTrue(t.contains("[D3]") && t.contains("[D8]"), "default tags without a record");
    }

    @Test
    void acceptsModelTextButNotNoneOrMismatchedScript() {
        GlucoseReading r = new GlucoseReading("2026-12-11T20:30:00+01:00", 15.8, "rising");
        assertTrue(InsightService.acceptable(new LlmResult("Шеќерот е висок", "qwen", "m", 1, false), r));
        assertFalse(InsightService.acceptable(new LlmResult("Услугата не е достапна", "none", "", 1, true), r));
        assertFalse(InsightService.acceptable(new LlmResult("  ", "qwen", "m", 1, false), r));
        assertTrue(InsightService.acceptable(new LlmResult("**Шеќерот е 15,8 mmol/L**", "scripted", "", 1, true), r));
        GlucoseReading other = new GlucoseReading(r.ts(), 16.4, "rising");
        assertFalse(InsightService.acceptable(new LlmResult("**Шеќерот е 15,8 mmol/L**", "scripted", "", 1, true), other));
    }
}
