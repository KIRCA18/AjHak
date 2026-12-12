package mk.ajhak.zdravje.ai.media;

import mk.ajhak.zdravje.ai.TextToSpeechService;
import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import mk.ajhak.zdravje.ai.support.CallStats;
import mk.ajhak.zdravje.ai.support.HttpStatusException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** OpenAI-compatible {@code POST {base}/audio/speech} {model, input, voice, response_format:"wav"}; voice "" = the model's own. */
public class OpenAiTextToSpeechService implements TextToSpeechService {
    private static final Logger log = LoggerFactory.getLogger(OpenAiTextToSpeechService.class);
    private final ProviderProps props;
    private final HttpClient http;
    private final JsonMapper json;
    private final Duration timeout;
    private final CallStats stats = new CallStats();
    private final ObjectNode extraBody;

    public OpenAiTextToSpeechService(ProviderProps props, HttpClient http, JsonMapper json, Duration timeout) {
        this.props = props;
        this.http = http;
        this.json = json;
        this.timeout = timeout;
        this.extraBody = parseExtraBody(json, props.extraBody());
    }

    @Override public boolean available() { return props.hasBaseUrl(); }
    @Override public String providerName() { return "tts:" + props.modelOrEmpty(); }
    public String type() { return props.typeOr("openai-compatible"); }
    public String model() { return props.modelOrEmpty(); }
    public CallStats stats() { return stats; }

    /**
     * Reads {@code text} aloud. The text is first rewritten into speakable Macedonian ({@link MacedonianSpeechText}).
     * {@code extra-body} (OmniVoice: {@code instructions}, a voice description) keeps one speaker across requests.
     * An empty voice lets OmniVoice pick its own; it rejects names it does not know ("synthesis failed"), so when the
     * server refuses the configured request it is retried once as a plain one: empty voice, no extra body.
     */
    @Override
    public Audio synthesize(String text) throws Exception {
        if (!available()) throw new IllegalStateException("TTS not configured (ai.tts.base-url)");
        String spoken = MacedonianSpeechText.normalize(text);
        if (spoken.isEmpty()) throw new IllegalArgumentException("Nothing to read aloud");
        long t0 = System.currentTimeMillis();
        try {
            String voice = props.voiceOr("");
            Audio audio;
            try {
                audio = call(body(spoken, voice, true));
            } catch (HttpStatusException e) {
                if (voice.isEmpty() && extraBody == null) throw e;
                log.warn("TTS refused voice '{}' / extra-body ({}), retrying with the model's own voice", voice, e.getMessage());
                audio = call(body(spoken, "", false));
            }
            stats.success(System.currentTimeMillis() - t0);
            return audio;
        } catch (Exception e) {
            stats.failure(System.currentTimeMillis() - t0, e);
            throw e;
        }
    }

    ObjectNode body(String input, String voice, boolean withExtra) {
        ObjectNode body = json.createObjectNode();
        if (withExtra && extraBody != null) body.setAll(extraBody.deepCopy());
        body.put("model", props.modelOrEmpty());
        body.put("input", input);
        body.put("voice", voice);
        body.put("response_format", "wav");
        return body;
    }

    private Audio call(ObjectNode body) throws Exception {
        HttpRequest req = MediaHttp.request(props, "/audio/speech", timeout.multipliedBy(2))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body), StandardCharsets.UTF_8))
                .build();
        HttpResponse<byte[]> resp = MediaHttp.send(http, req, props.modelOrEmpty(), timeout.multipliedBy(2));
        String ct = resp.headers().firstValue("Content-Type").orElse("audio/wav");
        byte[] bytes = resp.body();
        if (bytes == null || bytes.length < 64 || ct.toLowerCase().contains("json") || ct.toLowerCase().startsWith("text/")) {
            throw new IllegalStateException("TTS returned no audio (" + ct + ")");
        }
        if (!ct.toLowerCase().startsWith("audio/")) ct = "audio/wav";
        return new Audio(bytes, ct);
    }

    private static ObjectNode parseExtraBody(JsonMapper json, String extra) {
        if (extra == null || extra.isBlank()) return null;
        try {
            if (json.readTree(extra) instanceof ObjectNode o) {
                ObjectNode kept = json.createObjectNode();   // a blank field (VEZILKA_TTS_INSTRUCTIONS=) means "not set"
                o.properties().forEach(e -> {
                    JsonNode v = e.getValue();
                    if (!v.isNull() && !(v.isString() && v.asString().isBlank())) kept.set(e.getKey(), v);
                });
                return kept.isEmpty() ? null : kept;
            }
            log.warn("ai.tts.extra-body is not a JSON object, ignored");
        } catch (Exception e) {
            log.warn("ai.tts.extra-body is not valid JSON, ignored: {}", e.getMessage());
        }
        return null;
    }
}
