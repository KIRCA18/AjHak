package mk.ajhak.zdravje.ai.media;

import mk.ajhak.zdravje.ai.EmbeddingService;
import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import mk.ajhak.zdravje.ai.support.CallStats;
import mk.ajhak.zdravje.ai.support.Endpoints;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** OpenAI-compatible {@code POST {base}/embeddings}, batches of ≤32; queries get the Qwen3-Embedding instruction prefix. */
public class OpenAiEmbeddingService implements EmbeddingService {
    static final int BATCH = 32;

    private final ProviderProps props;
    private final HttpClient http;
    private final JsonMapper json;
    private final Duration timeout;
    private final String queryInstruction;
    private final CallStats stats = new CallStats();

    public OpenAiEmbeddingService(ProviderProps props, HttpClient http, JsonMapper json, Duration timeout) {
        this.props = props;
        this.http = http;
        this.json = json;
        this.timeout = timeout;
        // single-quoted YAML keeps "\n" literally: turn it into a real newline
        String qi = props.queryInstruction();
        this.queryInstruction = qi == null ? "" : qi.replace("\\n", "\n");
    }

    @Override public boolean available() { return props.hasBaseUrl(); }

    @Override public String modelId() { return Endpoints.host(props.baseUrl()) + ":" + props.modelOrEmpty(); }

    public String type() { return props.typeOr("openai-compatible"); }
    public String model() { return props.modelOrEmpty(); }
    public CallStats stats() { return stats; }

    @Override
    public List<float[]> embed(List<String> texts, boolean isQuery) {
        if (texts == null || texts.isEmpty()) return List.of();
        if (!available()) throw new IllegalStateException("embeddings not configured (ai.embeddings.base-url)");
        long t0 = System.currentTimeMillis();
        try {
            List<float[]> out = new ArrayList<>(texts.size());
            for (int i = 0; i < texts.size(); i += BATCH) {
                out.addAll(embedBatch(texts.subList(i, Math.min(texts.size(), i + BATCH)), isQuery));
            }
            stats.success(System.currentTimeMillis() - t0);
            return out;
        } catch (RuntimeException e) {
            stats.failure(System.currentTimeMillis() - t0, e);
            throw e;
        } catch (Exception e) {
            stats.failure(System.currentTimeMillis() - t0, e);
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new IllegalStateException("embedding request failed: " + CallStats.describe(e), e);
        }
    }

    private List<float[]> embedBatch(List<String> batch, boolean isQuery) throws Exception {
        ObjectNode body = json.createObjectNode();
        body.put("model", props.modelOrEmpty());
        ArrayNode input = body.putArray("input");
        for (String t : batch) input.add(isQuery ? queryInstruction + (t == null ? "" : t) : (t == null ? "" : t));
        HttpRequest req = MediaHttp.request(props, "/embeddings", timeout.multipliedBy(2))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body), StandardCharsets.UTF_8))
                .build();
        JsonNode root = json.readTree(MediaHttp.send(http, req, props.modelOrEmpty(), timeout.multipliedBy(2)).body());
        JsonNode data = root.path("data");
        if (!data.isArray() || data.size() != batch.size()) {
            throw new IllegalStateException("unexpected embeddings response (" + data.size() + " vectors for " + batch.size() + " inputs)");
        }
        float[][] vectors = new float[batch.size()][];
        int pos = 0;
        for (JsonNode d : data) {
            int idx = d.has("index") ? d.get("index").asInt() : pos;
            JsonNode emb = d.path("embedding");
            float[] v = new float[emb.size()];
            for (int j = 0; j < v.length; j++) v[j] = (float) emb.get(j).asDouble();
            vectors[idx] = v;
            pos++;
        }
        return List.of(vectors);
    }
}
