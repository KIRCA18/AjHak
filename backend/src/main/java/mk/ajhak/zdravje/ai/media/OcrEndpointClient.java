package mk.ajhak.zdravje.ai.media;

import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

/**
 * Dedicated OCR endpoint in the Mistral OCR shape ({@code type: ocr-endpoint}), e.g. {@code paddleocr-v8} on the
 * Vezilka proxy: {@code POST {base}/ocr {model, document:{type:"image_url", image_url:"data:…;base64,…"}}}
 * → {@code pages[].markdown}. Remote URLs are not accepted by the proxy, so the file is always inlined.
 */
public class OcrEndpointClient {
    public static final String TYPE = "ocr-endpoint";

    private final ProviderProps props;
    private final HttpClient http;
    private final JsonMapper json;
    private final Duration timeout;

    public OcrEndpointClient(ProviderProps props, HttpClient http, JsonMapper json, Duration timeout) {
        this.props = props;
        this.http = http;
        this.json = json;
        this.timeout = timeout;
    }

    public boolean configured() { return props.hasBaseUrl(); }

    public String extract(byte[] data, String mediaType) throws Exception {
        if (!configured()) throw new IllegalStateException("OCR endpoint has no base-url");
        HttpRequest req = MediaHttp.request(props, "/ocr", timeout)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body(data, mediaType)), StandardCharsets.UTF_8))
                .build();
        return pagesText(json.readTree(MediaHttp.send(http, req, props.modelOrEmpty(), timeout).body()));
    }

    ObjectNode body(byte[] data, String mediaType) {
        ObjectNode body = json.createObjectNode();
        body.put("model", props.modelOrEmpty());
        ObjectNode doc = body.putObject("document");
        doc.put("type", "image_url");
        doc.put("image_url", "data:" + mediaType + ";base64," + Base64.getEncoder().encodeToString(data));
        return body;
    }

    static String pagesText(JsonNode root) {
        StringBuilder out = new StringBuilder();
        for (JsonNode page : root.path("pages")) {
            String md = page.path("markdown").asString("").strip();
            if (md.isEmpty()) continue;
            if (!out.isEmpty()) out.append("\n\n");
            out.append(md);
        }
        if (out.isEmpty()) throw new IllegalStateException("OCR returned no text");
        return out.toString();
    }
}
