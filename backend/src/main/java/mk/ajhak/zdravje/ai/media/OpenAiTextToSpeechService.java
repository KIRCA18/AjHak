package mk.ajhak.zdravje.ai.media;

import mk.ajhak.zdravje.ai.TextToSpeechService;
import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import mk.ajhak.zdravje.ai.support.CallStats;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** OpenAI-compatible {@code POST {base}/audio/speech} {model, input, voice, response_format:"wav"}. */
public class OpenAiTextToSpeechService implements TextToSpeechService {
    private final ProviderProps props;
    private final HttpClient http;
    private final JsonMapper json;
    private final Duration timeout;
    private final CallStats stats = new CallStats();

    public OpenAiTextToSpeechService(ProviderProps props, HttpClient http, JsonMapper json, Duration timeout) {
        this.props = props;
        this.http = http;
        this.json = json;
        this.timeout = timeout;
    }

    @Override public boolean available() { return props.hasBaseUrl(); }
    @Override public String providerName() { return "tts:" + props.modelOrEmpty(); }
    public String type() { return props.typeOr("openai-compatible"); }
    public String model() { return props.modelOrEmpty(); }
    public CallStats stats() { return stats; }

    @Override
    public Audio synthesize(String text) throws Exception {
        if (!available()) throw new IllegalStateException("TTS not configured (ai.tts.base-url)");
        long t0 = System.currentTimeMillis();
        try {
            ObjectNode body = json.createObjectNode();
            body.put("model", props.modelOrEmpty());
            body.put("input", text);
            body.put("voice", props.voiceOr("default"));
            body.put("response_format", "wav");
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
            stats.success(System.currentTimeMillis() - t0);
            return new Audio(bytes, ct);
        } catch (Exception e) {
            stats.failure(System.currentTimeMillis() - t0, e);
            throw e;
        }
    }
}
