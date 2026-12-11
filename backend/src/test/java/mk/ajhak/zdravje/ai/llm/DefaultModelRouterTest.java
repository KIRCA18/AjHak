package mk.ajhak.zdravje.ai.llm;

import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.LlmResult;
import mk.ajhak.zdravje.ai.Route;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DefaultModelRouterTest {
    static final String FALLBACKS = """
            [ {"id":"lab-explain","route":"chat","match":["наод","крв"],"text":"Скриптиран одговор [D6].","usedFactIds":["F1"]} ]
            """;

    private DefaultModelRouter router(List<FakeProvider> providers, String chatRoute, List<String> chain) {
        return new DefaultModelRouter(providers, new ScriptedFallback(() -> FALLBACKS),
                Map.of("chat", chatRoute), chain, 0);
    }

    private static LlmRequest req(String text) { return LlmRequest.of("sys", text, 100); }

    @Test
    void routedProviderAnswersWithoutFallback() {
        var qwen = FakeProvider.ok("qwen", "Здраво");
        var r = router(List.of(qwen, FakeProvider.ok("claude", "Hi")), "qwen", List.of("qwen", "claude"));
        LlmResult res = r.complete(Route.CHAT, req("здраво"));
        assertEquals("Здраво", res.text());
        assertEquals("qwen", res.provider());
        assertFalse(res.fallback());
    }

    @Test
    void chainOrderSkipsUnconfiguredAndDedups() {
        var r = router(List.of(FakeProvider.failing("qwen"), FakeProvider.unconfigured("gemma"), FakeProvider.ok("claude", "c")),
                "qwen", List.of("qwen", "gemma", "claude", "scripted"));
        assertEquals(List.of("qwen", "claude", "scripted"), r.resolveChain(Route.CHAT));
    }

    @Test
    void failingProviderFallsThroughToNext() {
        var gemma = FakeProvider.unconfigured("gemma");
        var r = router(List.of(FakeProvider.failing("qwen"), gemma, FakeProvider.ok("claude", "Claude одговор")),
                "qwen", List.of("gemma", "claude"));
        LlmResult res = r.complete(Route.CHAT, req("x"));
        assertEquals("claude", res.provider());
        assertTrue(res.fallback());
        assertEquals(0, gemma.calls.get());
        assertNotNull(r.stats("qwen").lastError());
        assertNull(r.stats("claude").lastError());
    }

    @Test
    void allFailingEndsInScriptedMatchOrGeneric() {
        var r = router(List.of(FakeProvider.failing("qwen")), "qwen", List.of("qwen"));
        LlmResult hit = r.complete(Route.CHAT, req("Што значи мојот наод од крв?"));
        assertEquals("scripted", hit.provider());
        assertEquals("Скриптиран одговор [D6].", hit.text());
        assertTrue(hit.fallback());

        LlmResult miss = r.complete(Route.CHAT, req("нешто сосема друго"));
        assertEquals("none", miss.provider());
        assertEquals(ScriptedFallback.GENERIC, miss.text());
    }

    @Test
    void forceProviderUsesOnlyThatProviderAndReportsErrors() {
        var claude = FakeProvider.ok("claude", "c");
        var r = router(List.of(FakeProvider.failing("qwen"), claude), "claude", List.of("claude"));
        LlmResult res = r.complete(Route.CHAT, req("x").withForceProvider("qwen"));
        assertTrue(res.text().startsWith("[грешка]"), res.text());
        assertEquals("qwen", res.provider());
        assertEquals(0, claude.calls.get());

        assertTrue(r.complete(Route.CHAT, req("x").withForceProvider("nope")).text().startsWith("[грешка]"));
        LlmResult unconf = router(List.of(FakeProvider.unconfigured("gemma")), "gemma", List.of())
                .complete(Route.CHAT, req("x").withForceProvider("gemma"));
        assertTrue(unconf.text().startsWith("[грешка]"));
        assertEquals("c", r.complete(Route.CHAT, req("x").withForceProvider("claude")).text());
    }

    @Test
    void streamFailureBeforeFirstTokenFallsThrough() {
        var r = router(List.of(FakeProvider.failing("qwen"), new FakeProvider("claude", true, List.of("A", "B"), -1)),
                "qwen", List.of("claude"));
        List<String> got = new ArrayList<>();
        LlmResult res = r.stream(Route.CHAT, req("x"), got::add);
        assertEquals(List.of("A", "B"), got);
        assertEquals("AB", res.text());
        assertEquals("claude", res.provider());
        assertTrue(res.fallback());
    }

    @Test
    void midStreamFailureKeepsEmittedTokensWithoutDuplication() {
        var qwen = new FakeProvider("qwen", true, List.of("Пр", "ва ", "реч"), 2); // fails after 2 tokens
        var claude = FakeProvider.ok("claude", "SHOULD NOT APPEAR");
        var r = router(List.of(qwen, claude), "qwen", List.of("claude"));
        List<String> got = new ArrayList<>();
        LlmResult res = r.stream(Route.CHAT, req("x"), got::add);
        assertEquals(List.of("Пр", "ва "), got);
        assertEquals("Пр", res.text().substring(0, 2));
        assertEquals("qwen", res.provider());
        assertEquals(0, claude.calls.get());
    }

    @Test
    void scriptedStreamIsChunkedAndComplete() {
        var r = router(List.of(), "qwen", List.of());
        List<String> got = new ArrayList<>();
        LlmResult res = r.stream(Route.CHAT, req("наод крв"), got::add);
        assertTrue(got.size() > 1);
        assertEquals(res.text(), String.join("", got));
    }

    @Test
    void routesAreMutableAtRuntime() {
        var r = router(List.of(FakeProvider.ok("qwen", "q"), FakeProvider.ok("claude", "c")), "qwen", List.of("qwen"));
        r.setRoute(Route.CHAT, "claude");
        assertEquals("claude", r.providerFor(Route.CHAT));
        assertEquals("c", r.complete(Route.CHAT, req("x")).text());
        assertEquals("qwen", r.providerFor(Route.BRIEF)); // unset route → first chain entry
        assertEquals("claude-model", r.modelFor(Route.CHAT));
        r.setRoute(Route.OCR, "vezilka-ocr");
        assertEquals("", r.modelFor(Route.OCR));
    }

    @Test
    void chunksConcatenateToInput() {
        String s = "Ова е подолг текст со повеќе зборови за симулирано стримување.";
        assertEquals(s, String.join("", DefaultModelRouter.chunks(s, 12)));
    }
}
