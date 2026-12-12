package mk.ajhak.zdravje.ai.media;

import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class OcrEndpointClientTest {
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void requestInlinesTheFileAsADataUrl() {
        OcrEndpointClient c = new OcrEndpointClient(
                ProviderProps.of("ocr-endpoint", "https://proxy.test/v1", "k", "paddleocr-v8"), null, json, null);
        ObjectNode body = c.body("hi".getBytes(StandardCharsets.UTF_8), "image/png");
        assertEquals("paddleocr-v8", body.path("model").asString());
        assertEquals("image_url", body.path("document").path("type").asString());
        assertEquals("data:image/png;base64,aGk=", body.path("document").path("image_url").asString());
    }

    @Test
    void joinsPageMarkdownAndSkipsEmptyPages() {
        String text = OcrEndpointClient.pagesText(json.readTree(
                "{\"pages\":[{\"index\":0,\"markdown\":\"Пациентка: Гордана\\n\"},{\"index\":1,\"markdown\":\"  \"},{\"index\":2,\"markdown\":\"Калиум: 4,8\"}]}"));
        assertEquals("Пациентка: Гордана\n\nКалиум: 4,8", text);
    }

    @Test
    void noTextIsAnError() {
        assertThrows(IllegalStateException.class, () -> OcrEndpointClient.pagesText(json.readTree("{\"pages\":[]}")));
    }

    @Test
    void unconfiguredWithoutBaseUrl() {
        assertFalse(new OcrEndpointClient(ProviderProps.of("ocr-endpoint", "", "", "paddleocr-v8"), null, json, null).configured());
    }
}
