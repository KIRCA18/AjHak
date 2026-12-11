package mk.ajhak.zdravje.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Binds the {@code ai:} block of application.yml.
 *
 * <p><b>Base URLs</b>: {@code base-url} is the OpenAI-style API root <i>including</i> {@code /v1}
 * (e.g. {@code https://host:8000/v1}). A trailing slash or an accidentally pasted endpoint suffix
 * ({@code /chat/completions}, {@code /embeddings}, ...) is trimmed; nothing else is guessed: requests go to
 * {@code base-url + "/chat/completions"} etc. If your server answers 404, add {@code /v1} to the URL.
 *
 * @param fallbackChain comma-separated in yml/env ({@code AI_FALLBACK_CHAIN=qwen,claude,scripted})
 */
@ConfigurationProperties("ai")
public record AiProperties(
        @DefaultValue("25") int timeoutSeconds,
        Map<String, ProviderProps> providers,
        Map<String, String> routes,
        List<String> fallbackChain,
        ProviderProps embeddings,
        ProviderProps stt,
        ProviderProps tts,
        Map<String, ProviderProps> ocr) {

    public AiProperties {
        if (timeoutSeconds <= 0) timeoutSeconds = 25;
        providers = providers == null ? Map.of() : new LinkedHashMap<>(providers);
        routes = routes == null ? Map.of() : new LinkedHashMap<>(routes);
        List<String> chain = new ArrayList<>();
        if (fallbackChain != null) for (String s : fallbackChain) {
            if (s == null) continue;
            for (String part : s.split(",")) if (!part.isBlank()) chain.add(part.trim());
        }
        fallbackChain = List.copyOf(chain);
        embeddings = embeddings == null ? ProviderProps.EMPTY : embeddings;
        stt = stt == null ? ProviderProps.EMPTY : stt;
        tts = tts == null ? ProviderProps.EMPTY : tts;
        ocr = ocr == null ? Map.of() : new LinkedHashMap<>(ocr);
    }

    /**
     * One endpoint. Not every field applies to every kind:
     * extraBody (JSON merged into chat requests) / effort (Claude output_config.effort) for LLMs,
     * language for STT, voice for TTS, queryInstruction for embeddings.
     */
    public record ProviderProps(String type, String baseUrl, String apiKey, String model, String extraBody,
                                String effort, String language, String voice, String queryInstruction) {
        public static final ProviderProps EMPTY = new ProviderProps(null, null, null, null, null, null, null, null, null);

        public static ProviderProps of(String type, String baseUrl, String apiKey, String model) {
            return new ProviderProps(type, baseUrl, apiKey, model, null, null, null, null, null);
        }

        public String typeOr(String def) { return blank(type) ? def : type.trim(); }
        public boolean hasBaseUrl() { return !blank(baseUrl); }
        public boolean hasApiKey() { return !blank(apiKey); }
        public String modelOrEmpty() { return blank(model) ? "" : model.trim(); }
        public String effortOr(String def) { return blank(effort) ? def : effort.trim().toLowerCase(); }
        public String languageOr(String def) { return blank(language) ? def : language.trim(); }
        public String voiceOr(String def) { return blank(voice) ? def : voice.trim(); }

        static boolean blank(String s) { return s == null || s.isBlank(); }
    }
}
