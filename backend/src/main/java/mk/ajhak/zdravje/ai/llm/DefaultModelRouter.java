package mk.ajhak.zdravje.ai.llm;

import mk.ajhak.zdravje.ai.LlmProvider;
import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.LlmResult;
import mk.ajhak.zdravje.ai.ModelRouter;
import mk.ajhak.zdravje.ai.Route;
import mk.ajhak.zdravje.ai.support.CallStats;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Route → provider resolution with a runtime-mutable route map and fallback chain.
 * Chain = [routed provider] + fallbackChain (dedup, unconfigured skipped) + "scripted" (always last).
 * Never throws for provider failures. With {@code forceProvider} only that provider is used and its errors come back
 * as text starting with {@code "[грешка]"}.
 */
public class DefaultModelRouter implements ModelRouter {
    public static final String ERROR_PREFIX = "[грешка]";
    private static final Logger log = LoggerFactory.getLogger(DefaultModelRouter.class);

    private final Map<String, LlmProvider> providers; // insertion-ordered, includes scripted
    private final ScriptedFallback scripted;
    private final ConcurrentHashMap<String, String> routes = new ConcurrentHashMap<>();
    private volatile List<String> fallbackChain;
    private final ConcurrentHashMap<String, CallStats> stats = new ConcurrentHashMap<>();
    private final long scriptedChunkDelayMs;

    public DefaultModelRouter(Collection<? extends LlmProvider> llmProviders, ScriptedFallback scripted,
                              Map<String, String> initialRoutes, List<String> fallbackChain, long scriptedChunkDelayMs) {
        Map<String, LlmProvider> map = new LinkedHashMap<>();
        for (LlmProvider p : llmProviders) if (!ScriptedFallback.NAME.equals(p.name())) map.put(p.name(), p);
        map.put(ScriptedFallback.NAME, scripted);
        this.providers = java.util.Collections.unmodifiableMap(map);
        this.scripted = scripted;
        if (initialRoutes != null) initialRoutes.forEach((k, v) -> {
            if (k != null && v != null && !v.isBlank()) routes.put(k.toLowerCase(), v.trim());
        });
        this.fallbackChain = List.copyOf(fallbackChain == null ? List.of() : fallbackChain);
        this.scriptedChunkDelayMs = scriptedChunkDelayMs;
        for (String name : map.keySet()) stats.put(name, new CallStats());
    }

    // ------------------------------------------------------------------ ModelRouter

    @Override
    public String providerFor(Route route) {
        String p = routes.get(route.key());
        if (p != null) return p;
        return fallbackChain.isEmpty() ? ScriptedFallback.NAME : fallbackChain.get(0);
    }

    /** Model of the routed provider; "" when it is unknown (e.g. route ocr → an ai.ocr.* entry). */
    @Override
    public String modelFor(Route route) {
        LlmProvider p = providers.get(providerFor(route));
        String m = p == null ? null : p.model();
        return m == null ? "" : m;
    }

    @Override
    public LlmResult complete(Route route, LlmRequest request) {
        return execute(route, request, null);
    }

    @Override
    public LlmResult stream(Route route, LlmRequest request, Consumer<String> onToken) {
        return execute(route, request, onToken == null ? t -> { } : onToken);
    }

    // ------------------------------------------------------------------ admin API

    public Map<String, LlmProvider> providers() { return providers; }

    public Optional<LlmProvider> provider(String name) { return Optional.ofNullable(providers.get(name)); }

    public CallStats stats(String name) { return stats.computeIfAbsent(name, n -> new CallStats()); }

    /** Snapshot of the route map in {@link Route} order. */
    public Map<String, String> routes() {
        Map<String, String> out = new LinkedHashMap<>();
        for (Route r : Route.values()) out.put(r.key(), providerFor(r));
        return out;
    }

    public void setRoute(Route route, String provider) {
        routes.put(route.key(), provider.trim());
        log.info("Route {} -> {}", route.key(), provider);
    }

    public List<String> fallbackChain() { return fallbackChain; }

    public void setFallbackChain(List<String> chain) {
        this.fallbackChain = List.copyOf(chain);
        log.info("Fallback chain -> {}", this.fallbackChain);
    }

    /** Providers that would actually be tried for this route, in order. */
    public List<String> resolveChain(Route route) {
        Set<String> names = new LinkedHashSet<>();
        names.add(providerFor(route));
        names.addAll(fallbackChain);
        List<String> out = new ArrayList<>();
        for (String n : names) {
            if (ScriptedFallback.NAME.equals(n)) continue;
            LlmProvider p = providers.get(n);
            if (p != null && p.configured()) out.add(n);
        }
        out.add(ScriptedFallback.NAME);
        return out;
    }

    // ------------------------------------------------------------------ core

    private LlmResult execute(Route route, LlmRequest request, Consumer<String> onToken) {
        if (request.forceProvider() != null && !request.forceProvider().isBlank()) {
            return executeForced(route, request, onToken);
        }
        String routed = providerFor(route);
        for (String name : resolveChain(route)) {
            if (ScriptedFallback.NAME.equals(name)) return scriptedResult(route, request, routed, onToken);
            LlmProvider p = providers.get(name);
            boolean fallback = !name.equals(routed);
            long t0 = System.currentTimeMillis();
            AtomicBoolean emitted = new AtomicBoolean();
            StringBuilder acc = new StringBuilder();
            try {
                String text = call(p, request, onToken, emitted, acc);
                long ms = System.currentTimeMillis() - t0;
                if (text == null || text.isBlank()) text = acc.toString();
                if (text.isBlank()) throw new IllegalStateException("empty response");
                stats(name).success(ms);
                log.info("[{}] answered by {} ({} ms{})", route.key(), name, ms, fallback ? ", fallback" : "");
                return new LlmResult(text, name, p.model(), ms, fallback);
            } catch (Exception e) {
                long ms = System.currentTimeMillis() - t0;
                stats(name).failure(ms, e);
                if (emitted.get()) {
                    // tokens already reached the client: keep them, never duplicate by switching provider
                    log.warn("[{}] {} failed mid-stream after {} chars: {}", route.key(), name, acc.length(), CallStats.describe(e));
                    return new LlmResult(acc.toString(), name, p.model(), ms, fallback);
                }
                log.warn("[{}] {} failed ({} ms): {} -> trying next", route.key(), name, ms, CallStats.describe(e));
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            }
        }
        return scriptedResult(route, request, routed, onToken); // unreachable: chain always ends with scripted
    }

    private LlmResult executeForced(Route route, LlmRequest request, Consumer<String> onToken) {
        String name = request.forceProvider().trim();
        if (ScriptedFallback.NAME.equals(name)) {
            LlmResult r = scriptedResult(route, request, name, onToken);
            return new LlmResult(r.text(), r.provider(), r.model(), r.latencyMs(), false);
        }
        LlmProvider p = providers.get(name);
        if (p == null) return new LlmResult(ERROR_PREFIX + " " + name + ": непознат провајдер", name, "", 0, false);
        if (!p.configured()) return new LlmResult(ERROR_PREFIX + " " + name + ": не е конфигуриран", name, p.model(), 0, false);
        long t0 = System.currentTimeMillis();
        AtomicBoolean emitted = new AtomicBoolean();
        StringBuilder acc = new StringBuilder();
        try {
            String text = call(p, request, onToken, emitted, acc);
            long ms = System.currentTimeMillis() - t0;
            if (text == null || text.isBlank()) text = acc.toString();
            if (text.isBlank()) throw new IllegalStateException("empty response");
            stats(name).success(ms);
            log.info("[{}] answered by forced {} ({} ms)", route.key(), name, ms);
            return new LlmResult(text, name, p.model(), ms, false);
        } catch (Exception e) {
            long ms = System.currentTimeMillis() - t0;
            stats(name).failure(ms, e);
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warn("[{}] forced {} failed ({} ms): {}", route.key(), name, ms, CallStats.describe(e));
            if (emitted.get()) return new LlmResult(acc.toString(), name, p.model(), ms, false);
            return new LlmResult(ERROR_PREFIX + " " + name + ": " + CallStats.describe(e), name, p.model(), ms, false);
        }
    }

    private static String call(LlmProvider p, LlmRequest request, Consumer<String> onToken,
                               AtomicBoolean emitted, StringBuilder acc) throws Exception {
        if (onToken == null) return p.complete(request);
        Consumer<String> tap = t -> {
            if (t == null || t.isEmpty()) return;
            emitted.set(true);
            acc.append(t);
            onToken.accept(t);
        };
        return p.stream(request, tap);
    }

    private LlmResult scriptedResult(Route route, LlmRequest request, String routed, Consumer<String> onToken) {
        long t0 = System.currentTimeMillis();
        Optional<ScriptedFallback.Entry> entry = scripted.find(route, request);
        String text = entry.map(ScriptedFallback.Entry::text).orElse(ScriptedFallback.GENERIC);
        String provider = entry.isPresent() ? ScriptedFallback.NAME : "none";
        if (onToken != null) emitChunked(text, onToken);
        long ms = System.currentTimeMillis() - t0;
        stats(ScriptedFallback.NAME).success(ms);
        log.info("[{}] answered by {} (entry={})", route.key(), provider, entry.map(ScriptedFallback.Entry::id).orElse("-"));
        return new LlmResult(text, provider, scripted.model(), ms, !ScriptedFallback.NAME.equals(routed));
    }

    /** Simulated streaming so the UI looks alive: word-ish chunks with a small delay. */
    private void emitChunked(String text, Consumer<String> onToken) {
        for (String chunk : chunks(text, 12)) {
            onToken.accept(chunk);
            if (scriptedChunkDelayMs > 0) {
                try {
                    Thread.sleep(scriptedChunkDelayMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    // keep emitting without delay so the text stays complete
                }
            }
        }
    }

    /** Splits after whitespace once a chunk reaches ~minLen chars; concatenation equals the input. */
    static List<String> chunks(String text, int minLen) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            cur.append(c);
            if (cur.length() >= minLen && Character.isWhitespace(c)) {
                out.add(cur.toString());
                cur.setLength(0);
            }
        }
        if (!cur.isEmpty()) out.add(cur.toString());
        return out;
    }
}
