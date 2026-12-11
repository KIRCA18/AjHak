package mk.ajhak.zdravje.ai.admin;

import mk.ajhak.zdravje.ai.LlmProvider;
import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.LlmResult;
import mk.ajhak.zdravje.ai.Route;
import mk.ajhak.zdravje.ai.TextToSpeechService;
import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import mk.ajhak.zdravje.ai.llm.DefaultModelRouter;
import mk.ajhak.zdravje.ai.media.OpenAiEmbeddingService;
import mk.ajhak.zdravje.ai.media.OpenAiSpeechToTextService;
import mk.ajhak.zdravje.ai.media.OpenAiTextToSpeechService;
import mk.ajhak.zdravje.ai.media.RoutedOcrService;
import mk.ajhak.zdravje.ai.support.CallStats;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Provider status, ping and runtime route switching for /api/admin. Never exposes keys. */
public class AiAdminService {
    public static final String EMBEDDINGS = "embeddings";
    public static final String STT = "stt";
    public static final String TTS = "tts";

    public record ProviderStatus(String name, String kind, String type, String model, boolean configured,
                                 Long lastLatencyMs, String lastError) {}
    public record PingResult(boolean ok, long latencyMs, String sample, String error) {}
    public record RoutesView(Map<String, String> routes, List<String> fallbackChain) {}

    private final DefaultModelRouter router;
    private final OpenAiEmbeddingService embeddings;
    private final OpenAiSpeechToTextService stt;
    private final OpenAiTextToSpeechService tts;
    private final RoutedOcrService ocr;

    public AiAdminService(DefaultModelRouter router, OpenAiEmbeddingService embeddings, OpenAiSpeechToTextService stt,
                          OpenAiTextToSpeechService tts, RoutedOcrService ocr) {
        this.router = router;
        this.embeddings = embeddings;
        this.stt = stt;
        this.tts = tts;
        this.ocr = ocr;
    }

    public List<ProviderStatus> providers() {
        List<ProviderStatus> out = new ArrayList<>();
        for (LlmProvider p : router.providers().values()) {
            CallStats s = router.stats(p.name());
            out.add(new ProviderStatus(p.name(), "llm", p.type(), p.model(), p.configured(), s.lastLatencyMs(), s.lastError()));
        }
        out.add(status(EMBEDDINGS, "embedding", embeddings.type(), embeddings.model(), embeddings.available(), embeddings.stats()));
        out.add(status(STT, "stt", stt.type(), stt.model(), stt.available(), stt.stats()));
        out.add(status(TTS, "tts", tts.type(), tts.model(), tts.available(), tts.stats()));
        for (Map.Entry<String, ProviderProps> e : ocr.ocrEntries().entrySet()) {
            ProviderProps p = e.getValue() == null ? ProviderProps.EMPTY : e.getValue();
            out.add(status(e.getKey(), "ocr", p.typeOr("openai-compatible-vision"), p.modelOrEmpty(),
                    ocr.entryConfigured(e.getKey()), ocr.stats(e.getKey())));
        }
        return out;
    }

    private static ProviderStatus status(String name, String kind, String type, String model, boolean configured, CallStats s) {
        return new ProviderStatus(name, kind, type, model, configured, s.lastLatencyMs(), s.lastError());
    }

    /** Empty when the name is unknown. */
    public Optional<PingResult> ping(String name) {
        if (router.providers().containsKey(name)) {
            LlmRequest req = LlmRequest.of("Одговори кратко.", "Кажи 'здраво' на македонски.", 64).withForceProvider(name);
            LlmResult r = router.complete(Route.CHAT, req);
            boolean ok = r.text() != null && !r.text().startsWith(DefaultModelRouter.ERROR_PREFIX);
            return Optional.of(new PingResult(ok, r.latencyMs(), ok ? abbreviate(r.text()) : null, ok ? null : r.text()));
        }
        long t0 = System.currentTimeMillis();
        try {
            switch (name) {
                case EMBEDDINGS -> {
                    if (!embeddings.available()) return Optional.of(notConfigured());
                    int dim = embeddings.embed(List.of("здраво"), true).get(0).length;
                    return Optional.of(new PingResult(true, System.currentTimeMillis() - t0, "dim=" + dim, null));
                }
                case TTS -> {
                    if (!tts.available()) return Optional.of(notConfigured());
                    TextToSpeechService.Audio a = tts.synthesize("Здраво.");
                    return Optional.of(new PingResult(true, System.currentTimeMillis() - t0, a.contentType() + ", " + a.bytes().length + " bytes", null));
                }
                case STT -> {
                    return Optional.of(stt.available()
                            ? new PingResult(true, 0, "configured (STT ping needs audio; try /api/stt)", null)
                            : notConfigured());
                }
                default -> {
                    if (!ocr.ocrEntries().containsKey(name)) return Optional.empty();
                    return Optional.of(ocr.entryConfigured(name)
                            ? new PingResult(true, 0, "configured (OCR ping needs an image)", null)
                            : notConfigured());
                }
            }
        } catch (Exception e) {
            return Optional.of(new PingResult(false, System.currentTimeMillis() - t0, null, CallStats.describe(e)));
        }
    }

    private static PingResult notConfigured() {
        return new PingResult(false, 0, null, "не е конфигуриран");
    }

    public RoutesView routes() {
        return new RoutesView(router.routes(), router.fallbackChain());
    }

    /**
     * Partial update, validated first and then applied (all or nothing).
     * @throws IllegalArgumentException with a Macedonian message on invalid route keys / provider names
     */
    public synchronized RoutesView updateRoutes(Map<String, String> routes, List<String> fallbackChain) {
        Map<Route, String> validated = new LinkedHashMap<>();
        if (routes != null) {
            for (Map.Entry<String, String> e : routes.entrySet()) {
                Route r;
                try {
                    r = Route.fromKey(e.getKey());
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException("Непозната рута: " + e.getKey());
                }
                String p = e.getValue() == null ? "" : e.getValue().trim();
                boolean known = router.providers().containsKey(p) || (r == Route.OCR && ocr.ocrEntries().containsKey(p));
                if (!known) throw new IllegalArgumentException("Непознат провајдер „" + p + "“ за рутата " + r.key());
                validated.put(r, p);
            }
        }
        List<String> chain = null;
        if (fallbackChain != null) {
            LinkedHashSet<String> dedup = new LinkedHashSet<>();
            for (String n : fallbackChain) {
                String p = n == null ? "" : n.trim();
                if (p.isEmpty()) continue;
                if (!router.providers().containsKey(p)) throw new IllegalArgumentException("Непознат провајдер во fallbackChain: " + p);
                dedup.add(p);
            }
            chain = List.copyOf(dedup);
        }
        validated.forEach(router::setRoute);
        if (chain != null) router.setFallbackChain(chain);
        return routes();
    }

    /** Configured LLM providers except scripted (default set for the eval). */
    public List<String> configuredLlms() {
        return router.providers().values().stream()
                .filter(p -> p.configured() && !"scripted".equals(p.name()))
                .map(LlmProvider::name).toList();
    }

    private static String abbreviate(String s) {
        String t = s.strip();
        return t.length() > 200 ? t.substring(0, 200) + "…" : t;
    }
}
