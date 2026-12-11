package mk.ajhak.zdravje.ai.llm;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Parses OpenAI-style chat-completions SSE lines. */
public final class SseParser {
    public enum Kind { IGNORE, DELTA, DONE }

    public record Event(Kind kind, String text) {
        static final Event IGNORE = new Event(Kind.IGNORE, null);
        static final Event DONE = new Event(Kind.DONE, null);
    }

    private SseParser() {}

    /**
     * @return DELTA with {@code choices[0].delta.content}, DONE for {@code [DONE]}, IGNORE for comments,
     *         other fields, empty deltas and {@code reasoning_content}-only chunks.
     * @throws IllegalStateException if the server streams an {@code error} object
     */
    public static Event parse(JsonMapper json, String line) {
        if (line == null) return Event.IGNORE;
        String l = line.strip();
        if (l.isEmpty() || l.startsWith(":") || !l.startsWith("data:")) return Event.IGNORE;
        String data = l.substring(5).strip();
        if (data.isEmpty()) return Event.IGNORE;
        if ("[DONE]".equals(data)) return Event.DONE;
        JsonNode node;
        try {
            node = json.readTree(data);
        } catch (Exception e) {
            return Event.IGNORE; // tolerate garbage keep-alives
        }
        JsonNode err = node.get("error");
        if (err != null && !err.isNull()) {
            String msg = err.isObject() ? err.path("message").asString(err.toString()) : err.asString();
            throw new IllegalStateException("stream error: " + msg);
        }
        JsonNode choice = node.path("choices").path(0);
        JsonNode content = choice.path("delta").path("content");
        if (content.isMissingNode() || content.isNull()) content = choice.path("message").path("content");
        if (content.isString() && !content.asString().isEmpty()) return new Event(Kind.DELTA, content.asString());
        return Event.IGNORE;
    }
}
