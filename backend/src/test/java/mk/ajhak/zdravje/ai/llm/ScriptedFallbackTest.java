package mk.ajhak.zdravje.ai.llm;

import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.Route;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScriptedFallbackTest {
    static final String JSON = """
            [
              // comments are tolerated
              {"id":"lab-explain","route":"chat","match":["Наод","крв","резултат"],"text":"Лабораториски [D6]","usedFactIds":["F1","F2"]},
              {"id":"lab-baseline","route":"baseline","match":["наод","крв"],"text":"Генерички","usedFactIds":[]},
              {"id":"ibuprofen","route":"chat","match":["ибупрофен"],"text":"Ибупрофен [D2]","usedFactIds":["F9"]},
            ]
            """;

    private final ScriptedFallback sf = new ScriptedFallback(() -> JSON);

    private static LlmRequest q(String s) { return LlmRequest.of(null, s, 10); }

    @Test
    void matchesTwoTokensOnRoute() {
        assertEquals("lab-explain", sf.find(Route.CHAT, q("Што покажува наодот од крв?")).orElseThrow().id());
        assertEquals("lab-baseline", sf.find(Route.BASELINE, q("Што покажува наодот од крв?")).orElseThrow().id());
    }

    @Test
    void oneOfManyTokensIsNotEnough() {
        assertTrue(sf.find(Route.CHAT, q("Имам нов наод")).isEmpty());
        assertEquals(ScriptedFallback.GENERIC, sf.answer(Route.CHAT, q("Имам нов наод")));
    }

    @Test
    void singleTokenEntryMatches() {
        assertEquals("ibuprofen", sf.find(Route.CHAT, q("Смеам ли ИБУПРОФЕН за глава?")).orElseThrow().id());
    }

    @Test
    void fallbackKeyWinsAndUsedFactIdsLookup() {
        var r = q("ништо").withFallbackKey("ibuprofen");
        assertEquals("Ибупрофен [D2]", sf.answer(Route.INSIGHT, r));
        assertEquals(List.of("F1", "F2"), sf.usedFactIds("Лабораториски [D6]"));
    }

    @Test
    void missingOrBrokenFileGivesGeneric() {
        assertEquals(ScriptedFallback.GENERIC, new ScriptedFallback(() -> null).answer(Route.CHAT, q("наод крв")));
        assertEquals(ScriptedFallback.GENERIC, new ScriptedFallback(() -> "{not json").answer(Route.CHAT, q("наод крв")));
        assertEquals(ScriptedFallback.GENERIC, new ScriptedFallback(() -> { throw new RuntimeException("x"); }).answer(Route.CHAT, q("наод крв")));
    }
}
