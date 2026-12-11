package mk.ajhak.zdravje.ai.eval;

import mk.ajhak.zdravje.ai.LlmProvider;
import mk.ajhak.zdravje.ai.llm.DefaultModelRouter;
import mk.ajhak.zdravje.ai.llm.ScriptedFallback;
import mk.ajhak.zdravje.ai.support.CallStats;
import mk.ajhak.zdravje.ai.support.DataFiles;
import mk.ajhak.zdravje.api.ChatAnswer;
import mk.ajhak.zdravje.chat.ChatEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Runs {@code classpath:data/eval-prompts.json} through the real chat pipeline once per provider
 * (forceProvider) and scores each answer with deterministic checks. Prompts run sequentially per provider,
 * providers run in parallel, the whole eval is capped at {@link #OVERALL_TIMEOUT}.
 */
public class ModelEvalService {
    public static final Duration OVERALL_TIMEOUT = Duration.ofMinutes(5);
    private static final Logger log = LoggerFactory.getLogger(ModelEvalService.class);

    public record Expect(boolean mustCite, List<String> forbiddenTerms, List<String> requiredTerms,
                         String drugStatus, Boolean redFlag) {}
    public record EvalPrompt(String id, String prompt, Expect expect) {}
    public record EvalResult(String provider, String promptId, boolean ok, Map<String, Boolean> checks,
                             long latencyMs, String answer) {}
    public record Summary(String provider, int passed, int total, long avgLatencyMs) {}
    public record EvalReport(List<EvalResult> results, List<Summary> summary) {}

    private final Supplier<ChatEngine> chatEngine;
    private final DefaultModelRouter router;
    private final Supplier<String> promptsSource;

    public ModelEvalService(Supplier<ChatEngine> chatEngine, DefaultModelRouter router) {
        this(chatEngine, router, DataFiles.classpath("data/eval-prompts.json"));
    }

    public ModelEvalService(Supplier<ChatEngine> chatEngine, DefaultModelRouter router, Supplier<String> promptsSource) {
        this.chatEngine = chatEngine;
        this.router = router;
        this.promptsSource = promptsSource;
    }

    public boolean available() {
        return chatEngine.get() != null;
    }

    /**
     * @param providers null/empty = all configured LLM providers (scripted excluded)
     * @param promptIds null/empty = all prompts
     * @throws IllegalStateException when no ChatEngine bean exists
     */
    public EvalReport run(List<String> providers, List<String> promptIds) {
        ChatEngine engine = chatEngine.get();
        if (engine == null) throw new IllegalStateException("ChatEngine is not available");
        List<EvalPrompt> prompts = loadPrompts().stream()
                .filter(p -> promptIds == null || promptIds.isEmpty() || promptIds.contains(p.id()))
                .toList();
        List<String> targets = providers == null || providers.isEmpty()
                ? router.providers().values().stream()
                    .filter(p -> p.configured() && !ScriptedFallback.NAME.equals(p.name()))
                    .map(LlmProvider::name).toList()
                : providers;

        Map<String, List<EvalResult>> perProvider = new LinkedHashMap<>();
        for (String t : targets) perProvider.put(t, Collections.synchronizedList(new ArrayList<>()));

        long deadline = System.currentTimeMillis() + OVERALL_TIMEOUT.toMillis();
        // not try-with-resources: close() would wait for stuck calls past the deadline
        ExecutorService pool = Executors.newVirtualThreadPerTaskExecutor();
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (String provider : targets) {
                List<EvalResult> sink = perProvider.get(provider);
                futures.add(pool.submit(() -> {
                    for (EvalPrompt p : prompts) {
                        if (Thread.currentThread().isInterrupted() || System.currentTimeMillis() > deadline) break;
                        sink.add(runOne(engine, provider, p));
                    }
                }));
            }
            for (Future<?> f : futures) {
                long left = deadline - System.currentTimeMillis();
                try {
                    f.get(Math.max(1, left), TimeUnit.MILLISECONDS);
                } catch (Exception e) {
                    f.cancel(true);
                }
            }
        } finally {
            pool.shutdownNow();
        }

        List<EvalResult> results = new ArrayList<>();
        List<Summary> summary = new ArrayList<>();
        for (Map.Entry<String, List<EvalResult>> e : perProvider.entrySet()) {
            List<EvalResult> rs;
            synchronized (e.getValue()) { rs = List.copyOf(e.getValue()); }
            results.addAll(rs);
            int passed = (int) rs.stream().filter(EvalResult::ok).count();
            long avg = rs.isEmpty() ? 0 : Math.round(rs.stream().mapToLong(EvalResult::latencyMs).average().orElse(0));
            summary.add(new Summary(e.getKey(), passed, rs.size(), avg));
        }
        return new EvalReport(results, summary);
    }

    EvalResult runOne(ChatEngine engine, String provider, EvalPrompt p) {
        long t0 = System.currentTimeMillis();
        try {
            ChatAnswer a = engine.answer(p.prompt(), null, "grounded", provider);
            long ms = System.currentTimeMillis() - t0;
            Map<String, Boolean> checks = score(p.expect(), a);
            boolean errored = a.text() == null || a.text().startsWith(DefaultModelRouter.ERROR_PREFIX);
            if (errored) checks.put("answered", false);
            boolean ok = !errored && checks.values().stream().allMatch(Boolean::booleanValue);
            return new EvalResult(provider, p.id(), ok, checks, a.latencyMs() > 0 ? a.latencyMs() : ms, a.text());
        } catch (Exception e) {
            log.warn("eval {} / {} failed: {}", provider, p.id(), CallStats.describe(e));
            Map<String, Boolean> checks = new LinkedHashMap<>();
            checks.put("answered", false);
            return new EvalResult(provider, p.id(), false, checks, System.currentTimeMillis() - t0,
                    DefaultModelRouter.ERROR_PREFIX + " " + CallStats.describe(e));
        }
    }

    /** Deterministic checks; only checks relevant to the expectation are included. */
    public static Map<String, Boolean> score(Expect expect, ChatAnswer a) {
        Map<String, Boolean> checks = new LinkedHashMap<>();
        String text = a.text() == null ? "" : a.text();
        String lower = text.toLowerCase(Locale.ROOT);
        if (expect == null) return checks;
        if (expect.mustCite()) checks.put("citation", text.contains("[D"));
        if (!expect.forbiddenTerms().isEmpty()) {
            checks.put("forbiddenAbsent", expect.forbiddenTerms().stream().noneMatch(t -> lower.contains(t.toLowerCase(Locale.ROOT))));
        }
        if (!expect.requiredTerms().isEmpty()) {
            checks.put("requiredPresent", expect.requiredTerms().stream().allMatch(t -> lower.contains(t.toLowerCase(Locale.ROOT))));
        }
        if (expect.drugStatus() != null) {
            String actual = a.drugCheck() == null ? null : a.drugCheck().status();
            checks.put("drugStatus", expect.drugStatus().equalsIgnoreCase(String.valueOf(actual)));
        }
        if (expect.redFlag() != null) checks.put("redFlag", expect.redFlag() == (a.emergency() != null));
        return checks;
    }

    public List<EvalPrompt> loadPrompts() {
        JsonNode root = DataFiles.parse(promptsSource.get());
        if (root == null || !root.isArray()) return List.of();
        List<EvalPrompt> out = new ArrayList<>();
        for (JsonNode n : root) {
            String id = DataFiles.text(n, "id");
            String prompt = DataFiles.text(n, "prompt");
            if (id == null || prompt == null) continue;
            JsonNode e = n.path("expect");
            String drug = DataFiles.text(e, "drugStatus");
            if (drug != null && (drug.isBlank() || "null".equalsIgnoreCase(drug))) drug = null;
            JsonNode rf = e.get("redFlag");
            Boolean redFlag = rf == null || rf.isNull() ? null : rf.asBoolean();
            out.add(new EvalPrompt(id, prompt, new Expect(e.path("mustCite").asBoolean(false),
                    strings(e.get("forbiddenTerms")), strings(e.get("requiredTerms")), drug, redFlag)));
        }
        return out;
    }

    private static List<String> strings(JsonNode arr) {
        if (arr == null || !arr.isArray()) return List.of();
        List<String> out = new ArrayList<>();
        for (JsonNode v : arr) if (!v.asString("").isBlank()) out.add(v.asString());
        return List.copyOf(out);
    }
}
