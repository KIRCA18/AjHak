package mk.ajhak.zdravje.ai.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AiPropertiesBindingTest {
    @Test
    void bindsProvidersRoutesAndCommaSeparatedChain() {
        var src = new MapConfigurationPropertySource(Map.of(
                "ai.timeout-seconds", "12",
                "ai.providers.qwen.type", "openai-compatible",
                "ai.providers.qwen.base-url", "http://h:8000/v1",
                "ai.providers.qwen.extra-body", "{\"a\":1}",
                "ai.providers.openai-compat.model", "m",
                "ai.routes.chat", "claude",
                "ai.fallback-chain", "qwen, gemma,claude,scripted",
                "ai.embeddings.query-instruction", "Instruct: x\nQuery: ",
                "ai.ocr.vezilka-ocr.type", "openai-compatible-vision"));
        AiProperties p = new Binder(src).bind("ai", AiProperties.class).get();
        assertEquals(12, p.timeoutSeconds());
        assertEquals("http://h:8000/v1", p.providers().get("qwen").baseUrl());
        assertEquals("{\"a\":1}", p.providers().get("qwen").extraBody());
        assertEquals("m", p.providers().get("openai-compat").model());
        assertEquals("claude", p.routes().get("chat"));
        assertEquals(List.of("qwen", "gemma", "claude", "scripted"), p.fallbackChain());
        assertEquals("openai-compatible-vision", p.ocr().get("vezilka-ocr").type());
        assertFalse(p.stt().hasBaseUrl());
    }
}
