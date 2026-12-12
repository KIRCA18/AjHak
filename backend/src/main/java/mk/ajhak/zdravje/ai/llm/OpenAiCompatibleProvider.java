package mk.ajhak.zdravje.ai.llm;

import mk.ajhak.zdravje.ai.LlmMessage;
import mk.ajhak.zdravje.ai.LlmProvider;
import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import mk.ajhak.zdravje.ai.support.Endpoints;
import mk.ajhak.zdravje.ai.support.HttpStatusException;
import mk.ajhak.zdravje.ai.support.IdleWatchdog;
import mk.ajhak.zdravje.ai.support.ModelGate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Any OpenAI-compatible chat endpoint (vLLM, SGLang, Ollama, OpenRouter, OpenAI, ...):
 * {@code POST {base-url}/chat/completions}. base-url should include {@code /v1}.
 *
 * <p>Always streams internally (also for {@link #complete}), so the timeout is "connect + time to first byte,
 * then max {@code timeout} of silence between chunks"; long answers that keep flowing are never cut off.
 */
public class OpenAiCompatibleProvider implements LlmProvider {
    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleProvider.class);

    private final String name;
    private final ProviderProps props;
    private final HttpClient http;
    private final JsonMapper json;
    private final Duration timeout;
    private final ObjectNode extraBody;

    public OpenAiCompatibleProvider(String name, ProviderProps props, HttpClient http, JsonMapper json, Duration timeout) {
        this.name = name;
        this.props = props;
        this.http = http;
        this.json = json;
        this.timeout = timeout;
        this.extraBody = parseExtraBody(json, props.extraBody(), name);
    }

    @Override public String name() { return name; }
    @Override public String type() { return props.typeOr("openai-compatible"); }
    @Override public String model() { return props.modelOrEmpty(); }
    /** A base URL is enough: local vLLM servers often need no key. */
    @Override public boolean configured() { return props.hasBaseUrl(); }

    @Override
    public String complete(LlmRequest request) throws Exception {
        return stream(request, t -> { });
    }

    @Override
    public String stream(LlmRequest request, Consumer<String> onToken) throws Exception {
        ensureConfigured();
        ObjectNode body = buildBody(request);
        String text;
        try {
            text = post(body, onToken);
        } catch (HttpStatusException e) {
            if (e.status() == 400 && body.has("response_format")) {
                log.info("[{}] server rejected response_format=json_object, retrying without it", name);
                body.remove("response_format");
                text = post(body, onToken);
            } else {
                throw e;
            }
        }
        return request.jsonOutput() ? JsonText.clean(text) : text;
    }

    /** Vision request: one user message with an image (data URI) and an instruction. Used for OCR. */
    public String completeVision(byte[] image, String mediaType, String instruction, int maxTokens) throws Exception {
        ensureConfigured();
        ObjectNode body = json.createObjectNode();
        body.put("model", model());
        ArrayNode messages = body.putArray("messages");
        ObjectNode user = messages.addObject();
        user.put("role", "user");
        ArrayNode content = user.putArray("content");
        ObjectNode img = content.addObject();
        img.put("type", "image_url");
        img.putObject("image_url").put("url", "data:" + mediaType + ";base64," + Base64.getEncoder().encodeToString(image));
        ObjectNode txt = content.addObject();
        txt.put("type", "text");
        txt.put("text", instruction);
        body.put("max_tokens", maxTokens);
        body.put("stream", true);
        mergeExtra(body);
        return post(body, t -> { });
    }

    ObjectNode buildBody(LlmRequest request) {
        ObjectNode body = json.createObjectNode();
        body.put("model", model());
        ArrayNode messages = body.putArray("messages");
        if (request.system() != null && !request.system().isBlank()) {
            messages.addObject().put("role", "system").put("content", request.system());
        }
        for (LlmMessage m : request.messages()) {
            messages.addObject().put("role", m.role()).put("content", m.content() == null ? "" : m.content());
        }
        if (request.maxTokens() > 0) body.put("max_tokens", request.maxTokens());
        body.put("stream", true);
        if (request.jsonOutput()) body.putObject("response_format").put("type", "json_object");
        mergeExtra(body);
        return body;
    }

    private void mergeExtra(ObjectNode body) {
        if (extraBody == null) return;
        for (Map.Entry<String, JsonNode> e : extraBody.properties()) {
            JsonNode existing = body.get(e.getKey());
            if (existing instanceof ObjectNode eo && e.getValue() instanceof ObjectNode vo) {
                eo.setAll(vo.deepCopy());
            } else {
                body.set(e.getKey(), e.getValue().deepCopy());
            }
        }
    }

    private String post(ObjectNode body, Consumer<String> onToken) throws Exception {
        return ModelGate.run(ModelGate.key(props.baseUrl(), model()), timeout.multipliedBy(2), () -> send(body, onToken));
    }

    private String send(ObjectNode body, Consumer<String> onToken) throws Exception {
        HttpRequest.Builder rb = HttpRequest.newBuilder(Endpoints.resolve(props.baseUrl(), "/chat/completions"))
                .timeout(timeout) // until response headers arrive
                .header("Content-Type", "application/json")
                .header("Accept", "text/event-stream, application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body), StandardCharsets.UTF_8));
        if (props.hasApiKey()) rb.header("Authorization", "Bearer " + props.apiKey().trim());

        HttpResponse<InputStream> resp = http.send(rb.build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream in = resp.body()) {
            if (resp.statusCode() / 100 != 2) {
                throw new HttpStatusException(resp.statusCode(), readLimited(in, 2000));
            }
            String ct = resp.headers().firstValue("Content-Type").orElse("").toLowerCase();
            if (ct.contains("application/json")) { // server ignored stream=true
                String raw = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                String text = ThinkTagFilter.strip(extractMessageContent(raw));
                if (text.isBlank()) throw new IllegalStateException("empty response");
                onToken.accept(text);
                return text;
            }
            return readStream(in, onToken);
        }
    }

    private String readStream(InputStream in, Consumer<String> onToken) throws IOException {
        ThinkTagFilter filter = new ThinkTagFilter();
        StringBuilder all = new StringBuilder();
        try (IdleWatchdog.Watch watch = IdleWatchdog.watch(in, timeout);
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            boolean done = false;
            try {
                while (!done && (line = reader.readLine()) != null) {
                    watch.touch();
                    SseParser.Event ev = SseParser.parse(json, line);
                    switch (ev.kind()) {
                        case DONE -> done = true;
                        case DELTA -> emit(filter.feed(ev.text()), all, onToken);
                        case IGNORE -> { }
                    }
                }
            } catch (IOException e) {
                if (watch.fired()) throw new IOException("stream idle for more than " + timeout.toSeconds() + "s", e);
                throw e;
            }
            if (watch.fired()) throw new IOException("stream idle for more than " + timeout.toSeconds() + "s");
        }
        emit(filter.finish(), all, onToken);
        String text = all.toString().strip();
        if (text.isEmpty()) throw new IllegalStateException("empty response");
        return text;
    }

    private static void emit(String piece, StringBuilder all, Consumer<String> onToken) {
        if (piece == null || piece.isEmpty()) return;
        all.append(piece);
        onToken.accept(piece);
    }

    private String extractMessageContent(String raw) {
        JsonNode node = json.readTree(raw);
        JsonNode err = node.get("error");
        if (err != null && !err.isNull()) throw new IllegalStateException("model error: " + err);
        return node.path("choices").path(0).path("message").path("content").asString("");
    }

    private void ensureConfigured() {
        if (!configured()) throw new IllegalStateException("provider '" + name + "' has no base-url");
    }

    static String readLimited(InputStream in, int max) {
        try {
            byte[] b = in.readNBytes(max);
            return new String(b, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private static ObjectNode parseExtraBody(JsonMapper json, String extra, String name) {
        if (extra == null || extra.isBlank()) return null;
        try {
            JsonNode n = json.readTree(extra);
            if (n instanceof ObjectNode o) return o;
            log.warn("[{}] extra-body is not a JSON object, ignored", name);
        } catch (Exception e) {
            log.warn("[{}] extra-body is not valid JSON, ignored: {}", name, e.getMessage());
        }
        return null;
    }
}
