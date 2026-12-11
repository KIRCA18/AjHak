package mk.ajhak.zdravje.ai.llm;

import com.sun.net.httpserver.HttpServer;
import mk.ajhak.zdravje.ai.LlmMessage;
import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

class OpenAiCompatibleProviderTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private final List<JsonNode> bodies = new CopyOnWriteArrayList<>();
    private final List<String> auth = new CopyOnWriteArrayList<>();
    private HttpServer server;

    private String start(boolean rejectResponseFormat) throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", ex -> {
            JsonNode body = json.readTree(ex.getRequestBody().readAllBytes());
            bodies.add(body);
            auth.add(ex.getRequestHeaders().getFirst("Authorization"));
            if (rejectResponseFormat && body.has("response_format")) {
                byte[] err = "{\"error\":{\"message\":\"response_format unsupported\"}}".getBytes(StandardCharsets.UTF_8);
                ex.sendResponseHeaders(400, err.length);
                ex.getResponseBody().write(err);
                ex.close();
                return;
            }
            String sse = """
                    data: {"choices":[{"delta":{"role":"assistant"}}]}

                    data: {"choices":[{"delta":{"reasoning_content":"hidden"}}]}

                    data: {"choices":[{"delta":{"content":"<thi"}}]}

                    data: {"choices":[{"delta":{"content":"nk>x</think>Здраво"}}]}

                    : ping

                    data: {"choices":[{"delta":{"content":", свету"}}]}

                    data: [DONE]

                    """;
            byte[] b = sse.getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "text/event-stream");
            ex.sendResponseHeaders(200, b.length);
            ex.getResponseBody().write(b);
            ex.close();
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/";
    }

    @AfterEach
    void stop() { if (server != null) server.stop(0); }

    private OpenAiCompatibleProvider provider(String base) {
        ProviderProps p = new ProviderProps("openai-compatible", base, "k123", "qwen-x",
                "{\"chat_template_kwargs\":{\"enable_thinking\":false}}", null, null, null, null);
        return new OpenAiCompatibleProvider("qwen", p, HttpClient.newHttpClient(), json, Duration.ofSeconds(5));
    }

    @Test
    void streamsStripsThinkAndSendsExpectedBody() throws Exception {
        var prov = provider(start(false));
        List<String> tokens = new ArrayList<>();
        var req = new LlmRequest("Систем", List.of(LlmMessage.user("Здраво?")), 50, false, null, null);
        String text = prov.stream(req, tokens::add);
        assertEquals("Здраво, свету", text);
        assertEquals("Здраво, свету", String.join("", tokens));
        JsonNode body = bodies.get(0);
        assertEquals("qwen-x", body.get("model").asString());
        assertEquals("system", body.get("messages").get(0).get("role").asString());
        assertTrue(body.get("stream").asBoolean());
        assertFalse(body.path("chat_template_kwargs").path("enable_thinking").asBoolean(true));
        assertEquals("Bearer k123", auth.get(0));
    }

    @Test
    void retriesWithoutResponseFormatOn400() throws Exception {
        var prov = provider(start(true));
        var req = new LlmRequest(null, List.of(LlmMessage.user("json")), 50, true, null, null);
        assertEquals("Здраво, свету", prov.complete(req));
        assertEquals(2, bodies.size());
        assertTrue(bodies.get(0).has("response_format"));
        assertFalse(bodies.get(1).has("response_format"));
    }

    @Test
    void unconfiguredWithoutBaseUrl() {
        assertFalse(provider("").configured());
    }
}
