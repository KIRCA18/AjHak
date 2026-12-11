package mk.ajhak.zdravje.ai.config;

import mk.ajhak.zdravje.ai.LlmProvider;
import mk.ajhak.zdravje.ai.admin.AiAdminService;
import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import mk.ajhak.zdravje.ai.eval.ModelEvalService;
import mk.ajhak.zdravje.ai.llm.AnthropicProvider;
import mk.ajhak.zdravje.ai.llm.DefaultModelRouter;
import mk.ajhak.zdravje.ai.llm.OpenAiCompatibleProvider;
import mk.ajhak.zdravje.ai.llm.ScriptedFallback;
import mk.ajhak.zdravje.ai.media.OpenAiEmbeddingService;
import mk.ajhak.zdravje.ai.media.OpenAiSpeechToTextService;
import mk.ajhak.zdravje.ai.media.OpenAiTextToSpeechService;
import mk.ajhak.zdravje.ai.media.RoutedOcrService;
import mk.ajhak.zdravje.chat.ChatEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Wires the model layer from {@code ai.*} (see application.yml). */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AiProperties.class)
public class AiConfiguration {
    private static final Logger log = LoggerFactory.getLogger(AiConfiguration.class);

    private final AiProperties props;
    private final Duration timeout;
    /** Shared client for all OpenAI-compatible calls; HTTP/1.1 is the safest choice for vLLM/uvicorn SSE. */
    private final HttpClient http;

    public AiConfiguration(AiProperties props) {
        this.props = props;
        this.timeout = Duration.ofSeconds(props.timeoutSeconds());
        this.http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Bean
    public ScriptedFallback scriptedFallback() {
        return ScriptedFallback.fromClasspath();
    }

    @Bean
    public DefaultModelRouter modelRouter(JsonMapper json, ScriptedFallback scripted) {
        List<LlmProvider> providers = new ArrayList<>();
        for (Map.Entry<String, ProviderProps> e : props.providers().entrySet()) {
            String name = e.getKey();
            ProviderProps p = e.getValue() == null ? ProviderProps.EMPTY : e.getValue();
            String type = p.typeOr("openai-compatible").toLowerCase();
            switch (type) {
                case "anthropic", "claude" -> providers.add(new AnthropicProvider(name, p, timeout));
                case "openai-compatible", "openai", "openai-compatible-vision", "vllm", "ollama" ->
                        providers.add(new OpenAiCompatibleProvider(name, p, http, json, timeout));
                default -> log.warn("ai.providers.{}: unknown type '{}', ignored", name, type);
            }
        }
        DefaultModelRouter router = new DefaultModelRouter(providers, scripted, props.routes(), props.fallbackChain(), 20);
        StringBuilder sb = new StringBuilder();
        for (LlmProvider p : router.providers().values()) {
            sb.append(String.format("%n  %-14s %-18s %-40s %s", p.name(), p.type(), p.model(), p.configured() ? "configured" : "NOT configured"));
        }
        log.info("AI providers:{}\n  routes={} fallbackChain={}", sb, router.routes(), router.fallbackChain());
        return router;
    }

    @Bean
    public OpenAiEmbeddingService embeddingService(JsonMapper json) {
        return new OpenAiEmbeddingService(props.embeddings(), http, json, timeout);
    }

    @Bean
    public OpenAiSpeechToTextService speechToTextService(JsonMapper json) {
        return new OpenAiSpeechToTextService(props.stt(), http, json, timeout);
    }

    @Bean
    public OpenAiTextToSpeechService textToSpeechService(JsonMapper json) {
        return new OpenAiTextToSpeechService(props.tts(), http, json, timeout);
    }

    @Bean
    public RoutedOcrService ocrService(DefaultModelRouter router, JsonMapper json) {
        return new RoutedOcrService(router, props.ocr(), http, json, timeout);
    }

    @Bean
    public AiAdminService aiAdminService(DefaultModelRouter router, OpenAiEmbeddingService embeddings,
                                         OpenAiSpeechToTextService stt, OpenAiTextToSpeechService tts, RoutedOcrService ocr) {
        return new AiAdminService(router, embeddings, stt, tts, ocr);
    }

    @Bean
    public ModelEvalService modelEvalService(ObjectProvider<ChatEngine> chatEngine, DefaultModelRouter router) {
        return new ModelEvalService(chatEngine::getIfAvailable, router);
    }
}
