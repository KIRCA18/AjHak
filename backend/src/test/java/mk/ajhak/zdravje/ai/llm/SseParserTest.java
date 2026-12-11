package mk.ajhak.zdravje.ai.llm;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;

class SseParserTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void parsesContentDelta() {
        var ev = SseParser.parse(json, "data: {\"choices\":[{\"delta\":{\"content\":\"Здраво\"}}]}");
        assertEquals(SseParser.Kind.DELTA, ev.kind());
        assertEquals("Здраво", ev.text());
    }

    @Test
    void ignoresReasoningRoleCommentsAndBlankLines() {
        assertEquals(SseParser.Kind.IGNORE, SseParser.parse(json, "data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"hmm\"}}]}").kind());
        assertEquals(SseParser.Kind.IGNORE, SseParser.parse(json, "data: {\"choices\":[{\"delta\":{\"role\":\"assistant\",\"content\":null}}]}").kind());
        assertEquals(SseParser.Kind.IGNORE, SseParser.parse(json, ": keep-alive").kind());
        assertEquals(SseParser.Kind.IGNORE, SseParser.parse(json, "").kind());
        assertEquals(SseParser.Kind.IGNORE, SseParser.parse(json, "event: message").kind());
        assertEquals(SseParser.Kind.IGNORE, SseParser.parse(json, "data: {\"choices\":[]}").kind());
    }

    @Test
    void detectsDone() {
        assertEquals(SseParser.Kind.DONE, SseParser.parse(json, "data: [DONE]").kind());
        assertEquals(SseParser.Kind.DONE, SseParser.parse(json, "data:[DONE]").kind());
    }

    @Test
    void streamedErrorThrows() {
        assertThrows(IllegalStateException.class,
                () -> SseParser.parse(json, "data: {\"error\":{\"message\":\"overloaded\"}}"));
    }

    @Test
    void jsonTextCleanStripsFences() {
        assertEquals("{\"a\":1}", JsonText.clean("```json\n{\"a\":1}\n```"));
        assertEquals("{\"a\":1}", JsonText.clean("Ето: {\"a\":1} готово"));
    }
}
