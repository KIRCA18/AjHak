package mk.ajhak.zdravje.ai.media;

import mk.ajhak.zdravje.ai.SpeechToTextService;
import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import mk.ajhak.zdravje.ai.support.CallStats;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** OpenAI-compatible {@code POST {base}/audio/transcriptions} (multipart: file, model, language, response_format=json). */
public class OpenAiSpeechToTextService implements SpeechToTextService {
    private final ProviderProps props;
    private final HttpClient http;
    private final JsonMapper json;
    private final Duration timeout;
    private final CallStats stats = new CallStats();

    public OpenAiSpeechToTextService(ProviderProps props, HttpClient http, JsonMapper json, Duration timeout) {
        this.props = props;
        this.http = http;
        this.json = json;
        this.timeout = timeout;
    }

    @Override public boolean available() { return props.hasBaseUrl(); }
    @Override public String providerName() { return "stt:" + props.modelOrEmpty(); }
    public String type() { return props.typeOr("openai-compatible"); }
    public String model() { return props.modelOrEmpty(); }
    public CallStats stats() { return stats; }

    @Override
    public String transcribe(byte[] audio, String filename, String contentType) throws Exception {
        if (!available()) throw new IllegalStateException("STT not configured (ai.stt.base-url)");
        long t0 = System.currentTimeMillis();
        try {
            MediaHttp.Multipart mp = new MediaHttp.Multipart()
                    .file("file", filename, contentType, audio)
                    .field("model", props.modelOrEmpty())
                    .field("language", props.languageOr("mk"))
                    .field("response_format", "json");
            HttpRequest req = MediaHttp.request(props, "/audio/transcriptions", timeout.multipliedBy(2))
                    .header("Content-Type", mp.contentType())
                    .POST(HttpRequest.BodyPublishers.ofByteArray(mp.build()))
                    .build();
            String body = new String(MediaHttp.send(http, req, props.modelOrEmpty(), timeout.multipliedBy(2)).body(), StandardCharsets.UTF_8).strip();
            String text = body.startsWith("{") ? json.readTree(body).path("text").asString("") : body;
            stats.success(System.currentTimeMillis() - t0);
            return text.strip();
        } catch (Exception e) {
            stats.failure(System.currentTimeMillis() - t0, e);
            throw e;
        }
    }
}
