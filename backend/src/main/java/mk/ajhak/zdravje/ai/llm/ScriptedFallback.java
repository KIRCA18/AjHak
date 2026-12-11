package mk.ajhak.zdravje.ai.llm;

import mk.ajhak.zdravje.ai.LlmProvider;
import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.Route;
import mk.ajhak.zdravje.ai.support.DataFiles;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Last resort of every chain: canned answers from {@code classpath:data/demo-fallbacks.json}
 * ({@code [{id, route, match[], text, usedFactIds}]}). Selection: {@code fallbackKey == id}; else same route and
 * ≥2 of the entry's match tokens in the last user message (or its single token); else nothing.
 * The file is re-read while it is missing/empty (it may be written while the app runs).
 */
public class ScriptedFallback implements LlmProvider {
    public static final String NAME = "scripted";
    public static final String GENERIC =
            "Моментално не можам да одговорам. Обидете се повторно за неколку минути. Ако имате итни симптоми, јавете се на 194.";

    private static final Logger log = LoggerFactory.getLogger(ScriptedFallback.class);
    private static final long RELOAD_EMPTY_AFTER_MS = 5_000;

    public record Entry(String id, String route, List<String> match, String text, List<String> usedFactIds) {}

    private final Supplier<String> source;
    private volatile List<Entry> entries = List.of();
    private volatile long loadedAt;

    public ScriptedFallback(Supplier<String> source) {
        this.source = source;
    }

    public static ScriptedFallback fromClasspath() {
        return new ScriptedFallback(DataFiles.classpath("data/demo-fallbacks.json"));
    }

    @Override public String name() { return NAME; }
    @Override public String type() { return NAME; }
    @Override public String model() { return "demo-fallbacks.json"; }
    @Override public boolean configured() { return true; }

    /** Route-less use (e.g. forced "scripted"): matches entries of any route. */
    @Override
    public String complete(LlmRequest request) {
        return answer(null, request);
    }

    @Override
    public String stream(LlmRequest request, Consumer<String> onToken) {
        String text = complete(request);
        onToken.accept(text);
        return text;
    }

    /** Matched text or the generic MK "unavailable" message. */
    public String answer(Route route, LlmRequest request) {
        return find(route, request).map(Entry::text).orElse(GENERIC);
    }

    public Optional<Entry> find(Route route, LlmRequest request) {
        List<Entry> all = entries();
        if (request.fallbackKey() != null) {
            Optional<Entry> byKey = byId(request.fallbackKey());
            if (byKey.isPresent()) return byKey;
        }
        String q = request.lastUserText() == null ? "" : request.lastUserText().toLowerCase(Locale.ROOT);
        if (q.isBlank()) return Optional.empty();
        Entry best = null;
        int bestScore = 0;
        for (Entry e : all) {
            if (route != null && e.route() != null && !e.route().equalsIgnoreCase(route.key())) continue;
            if (e.match().isEmpty()) continue;
            int hits = 0;
            for (String token : e.match()) if (q.contains(token)) hits++;
            boolean ok = e.match().size() == 1 ? hits == 1 : hits >= 2;
            if (ok && hits > bestScore) { best = e; bestScore = hits; }
        }
        return Optional.ofNullable(best);
    }

    public Optional<Entry> byId(String id) {
        if (id == null) return Optional.empty();
        return entries().stream().filter(e -> id.equals(e.id())).findFirst();
    }

    /** usedFactIds of the entry whose text this is (lets the chat pipeline cite facts of a scripted answer). */
    public List<String> usedFactIds(String text) {
        if (text == null) return List.of();
        return entries().stream().filter(e -> text.strip().equals(e.text().strip()))
                .findFirst().map(Entry::usedFactIds).orElse(List.of());
    }

    public List<Entry> entries() {
        List<Entry> cur = entries;
        if (cur.isEmpty() && System.currentTimeMillis() - loadedAt > RELOAD_EMPTY_AFTER_MS) {
            synchronized (this) {
                if (entries.isEmpty() && System.currentTimeMillis() - loadedAt > RELOAD_EMPTY_AFTER_MS) {
                    entries = load();
                    loadedAt = System.currentTimeMillis();
                }
                cur = entries;
            }
        }
        return cur;
    }

    private List<Entry> load() {
        String content;
        try {
            content = source.get();
        } catch (Exception e) {
            content = null;
        }
        JsonNode root = DataFiles.parse(content);
        if (root == null || !root.isArray()) {
            log.debug("demo-fallbacks.json missing or unreadable; scripted fallback uses the generic message");
            return List.of();
        }
        List<Entry> out = new ArrayList<>();
        for (JsonNode n : root) {
            String text = DataFiles.text(n, "text");
            if (text == null || text.isBlank()) continue;
            out.add(new Entry(DataFiles.text(n, "id"), DataFiles.text(n, "route"),
                    strings(n.get("match"), true), text, strings(n.get("usedFactIds"), false)));
        }
        log.info("Loaded {} scripted fallback answers", out.size());
        return List.copyOf(out);
    }

    private static List<String> strings(JsonNode arr, boolean lower) {
        if (arr == null || !arr.isArray()) return List.of();
        List<String> out = new ArrayList<>();
        for (JsonNode v : arr) {
            String s = v.asString("");
            if (s.isBlank()) continue;
            out.add(lower ? s.strip().toLowerCase(Locale.ROOT) : s.strip());
        }
        return List.copyOf(out);
    }
}
