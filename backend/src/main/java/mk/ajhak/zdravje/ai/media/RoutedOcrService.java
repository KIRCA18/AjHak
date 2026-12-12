package mk.ajhak.zdravje.ai.media;

import mk.ajhak.zdravje.ai.LlmProvider;
import mk.ajhak.zdravje.ai.OcrService;
import mk.ajhak.zdravje.ai.Route;
import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import mk.ajhak.zdravje.ai.llm.AnthropicProvider;
import mk.ajhak.zdravje.ai.llm.DefaultModelRouter;
import mk.ajhak.zdravje.ai.llm.OpenAiCompatibleProvider;
import mk.ajhak.zdravje.ai.support.CallStats;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * OCR target is resolved at call time from route {@code ocr} (switchable via PUT /api/admin/routes):
 * an {@code ai.ocr.<name>} entry ({@code openai-compatible-vision}, or {@code ocr-endpoint} for a Mistral-OCR-shaped
 * {@code /ocr} endpoint such as paddleocr-v8), or any LLM provider (anthropic → image block, openai-compatible →
 * image_url message). If the routed target fails, the other configured {@code ai.ocr} entries are tried in order.
 */
public class RoutedOcrService implements OcrService {
    public static final String INSTRUCTION =
            "Extract all text from this medical document as Markdown, preserving tables. Do not translate.";
    public static final String DEVICE_INSTRUCTION =
            "Read the measuring device in this photo. Copy only the large digits shown on its screen, not the small "
            + "scale marks beside it. Answer with plain lines only, like SYS: n, DIA: n, PULSE: n, or "
            + "GLUCOSE: n mmol/L. If there is no measuring device, transcribe the visible text, or answer NONE.";
    static final int MAX_TOKENS = 4096;
    private static final Logger log = LoggerFactory.getLogger(RoutedOcrService.class);

    private final DefaultModelRouter router;
    private final Map<String, ProviderProps> ocrProps;
    private final Map<String, OpenAiCompatibleProvider> ocrClients = new LinkedHashMap<>();
    private final Map<String, OcrEndpointClient> ocrEndpoints = new LinkedHashMap<>();
    private final Map<String, CallStats> stats = new ConcurrentHashMap<>();

    public RoutedOcrService(DefaultModelRouter router, Map<String, ProviderProps> ocrProps,
                            HttpClient http, JsonMapper json, Duration timeout) {
        this.router = router;
        this.ocrProps = Map.copyOf(ocrProps);
        // OCR of a full page can be slow: allow 3x the chat idle timeout
        ocrProps.forEach((name, p) -> {
            if (OcrEndpointClient.TYPE.equals(p.typeOr(""))) ocrEndpoints.put(name, new OcrEndpointClient(p, http, json, timeout.multipliedBy(3)));
            else ocrClients.put(name, new OpenAiCompatibleProvider(name, p, http, json, timeout.multipliedBy(3)));
        });
    }

    @Override
    public boolean available() {
        return targetConfigured(providerName()) || ocrProps.keySet().stream().anyMatch(this::entryConfigured);
    }

    private boolean targetConfigured(String target) {
        if (ocrProps.containsKey(target)) return entryConfigured(target);
        return router.provider(target).map(p -> isVisionCapable(p) && p.configured()).orElse(false);
    }

    @Override
    public String providerName() {
        return router.providerFor(Route.OCR);
    }

    public Map<String, ProviderProps> ocrEntries() { return ocrProps; }
    public boolean entryConfigured(String name) {
        OcrEndpointClient e = ocrEndpoints.get(name);
        if (e != null) return e.configured();
        OpenAiCompatibleProvider p = ocrClients.get(name);
        return p != null && p.configured();
    }
    public CallStats stats(String name) { return stats.computeIfAbsent(name, n -> new CallStats()); }

    @Override
    public String extract(byte[] image, String filename, String contentType) throws Exception {
        String target = providerName();
        String mediaType = mediaType(filename, contentType);
        Exception first;
        try {
            return extractWith(target, image, mediaType);
        } catch (Exception e) {
            first = e;
        }
        for (String name : ocrProps.keySet()) {
            if (name.equals(target) || !entryConfigured(name)) continue;
            log.warn("OCR by {} failed ({}), trying {}", target, CallStats.describe(first), name);
            try {
                return extractWith(name, image, mediaType);
            } catch (Exception e) {
                first.addSuppressed(e);
            }
        }
        throw first;
    }

    /**
     * Device screens need a vision model that can be told what to look for, so this uses route {@code device}
     * (an LLM provider). If that fails, the document OCR chain is used.
     */
    @Override
    public String readDevice(byte[] image, String filename, String contentType) throws Exception {
        String target = router.providerFor(Route.DEVICE);
        LlmProvider llm = router.provider(target).filter(p -> isVisionCapable(p) && p.configured()).orElse(null);
        if (llm != null) {
            long t0 = System.currentTimeMillis();
            try {
                String mediaType = mediaType(filename, contentType);
                String text = llm instanceof AnthropicProvider a
                        ? a.vision(image, mediaType, DEVICE_INSTRUCTION, MAX_TOKENS)
                        : ((OpenAiCompatibleProvider) llm).completeVision(image, mediaType, DEVICE_INSTRUCTION, MAX_TOKENS);
                stats(target).success(System.currentTimeMillis() - t0);
                log.info("Device photo read by {} ({} ms)", target, System.currentTimeMillis() - t0);
                return "NONE".equalsIgnoreCase(text.strip()) ? "" : text;
            } catch (Exception e) {
                stats(target).failure(System.currentTimeMillis() - t0, e);
                log.warn("Device photo reading by {} failed ({}), using OCR", target, CallStats.describe(e));
            }
        }
        return extract(image, filename, contentType);
    }

    private String extractWith(String target, byte[] image, String mediaType) throws Exception {
        long t0 = System.currentTimeMillis();
        try {
            String text;
            OcrEndpointClient endpoint = ocrEndpoints.get(target);
            if (endpoint != null) {
                text = endpoint.extract(image, mediaType);
            } else {
                OpenAiCompatibleProvider ocr = ocrClients.get(target);
                LlmProvider llm = ocr != null ? ocr : router.provider(target).orElse(null);
                if (llm == null) throw new IllegalStateException("OCR route points to unknown provider '" + target + "'");
                if (!llm.configured()) throw new IllegalStateException("OCR provider '" + target + "' is not configured");
                if (llm instanceof AnthropicProvider a) {
                    text = a.vision(image, mediaType, INSTRUCTION, MAX_TOKENS);
                } else if (llm instanceof OpenAiCompatibleProvider o) {
                    if ("application/pdf".equals(mediaType)) {
                        throw new UnsupportedOperationException("PDF OCR needs an image (or route ocr to an anthropic provider)");
                    }
                    text = o.completeVision(image, mediaType, INSTRUCTION, MAX_TOKENS);
                } else {
                    throw new IllegalStateException("provider '" + target + "' cannot do OCR");
                }
            }
            long ms = System.currentTimeMillis() - t0;
            stats(target).success(ms);
            log.info("OCR by {} ({} ms, {} chars)", target, ms, text.length());
            return text;
        } catch (Exception e) {
            stats(target).failure(System.currentTimeMillis() - t0, e);
            throw e;
        }
    }

    private static boolean isVisionCapable(LlmProvider p) {
        return p instanceof AnthropicProvider || p instanceof OpenAiCompatibleProvider;
    }

    static String mediaType(String filename, String contentType) {
        if (contentType != null && !contentType.isBlank() && !contentType.startsWith("application/octet-stream")) {
            String ct = contentType.toLowerCase(Locale.ROOT).split(";")[0].trim();
            if (ct.equals("image/jpg")) return "image/jpeg";
            return ct;
        }
        String f = filename == null ? "" : filename.toLowerCase(Locale.ROOT);
        if (f.endsWith(".jpg") || f.endsWith(".jpeg")) return "image/jpeg";
        if (f.endsWith(".webp")) return "image/webp";
        if (f.endsWith(".gif")) return "image/gif";
        if (f.endsWith(".pdf")) return "application/pdf";
        return "image/png";
    }
}
