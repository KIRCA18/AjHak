package mk.ajhak.zdravje.telemetry;

import mk.ajhak.zdravje.ai.LlmMessage;
import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.LlmResult;
import mk.ajhak.zdravje.ai.ModelRouter;
import mk.ajhak.zdravje.ai.Route;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.GlucoseReading;
import mk.ajhak.zdravje.api.Insight;
import mk.ajhak.zdravje.knowledge.PatientRecordService;
import mk.ajhak.zdravje.realtime.EventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Glucose insights: the threshold rule (deterministic) picks the kind; the LLM (Route.INSIGHT) only writes the
 * explanation. If every model fails, a deterministic Macedonian template is used.
 */
@Service
public class InsightService {
    private static final Logger log = LoggerFactory.getLogger(InsightService.class);
    public static final String KIND_HIGH = "glucose_high";
    public static final String KIND_LOW = "glucose_low";

    private static final String DEFAULT_SYSTEM = """
            Ти си Vezilka, здравствен асистент. Пишуваш кратко објаснување (60–130 зборови) на македонски за
            мерење на шеќер од сензор. Не поставуваш дијагноза и не ги менуваш дозите на лековите.
            Почитувај ги ограничувањата од картонот (натриум, течности) и цитирај ги изворите со [D3], [D8].""";

    private final InsightRepository repo;
    private final ObjectProvider<ModelRouter> router;
    private final ObjectProvider<PatientRecordService> patient;
    private final ObjectProvider<EventBus> bus;
    private final AtomicLong version = new AtomicLong();

    public InsightService(InsightRepository repo, ObjectProvider<ModelRouter> router,
                          ObjectProvider<PatientRecordService> patient, ObjectProvider<EventBus> bus) {
        this.repo = repo;
        this.router = router;
        this.patient = patient;
        this.bus = bus;
    }

    public List<Insight> list() {
        return repo.list(100);
    }

    /** Increments on every new insight / reset (brief cache key). */
    public long version() {
        return version.get();
    }

    public void reset() {
        repo.deleteAll();
        version.incrementAndGet();
    }

    /** Builds, stores and publishes an insight for a reading that crossed a threshold. Never throws for LLM failures. */
    public Insight create(String kind, GlucoseReading reading) {
        boolean high = KIND_HIGH.equals(kind);
        List<Fact> facts = facts();
        DocTags tags = DocTags.from(facts);
        List<String> used = usedFactIds(kind, facts);

        String text = null;
        String provider = "template";
        ModelRouter r = router.getIfAvailable();
        if (r != null) {
            try {
                String system = PromptText.load("prompts/insight-system.md", DEFAULT_SYSTEM);
                LlmRequest req = new LlmRequest(system, List.of(LlmMessage.user(userPrompt(kind, reading, tags))),
                        700, false, high ? "insight-glucose-high" : "insight-glucose-low", null);
                LlmResult res = r.complete(Route.INSIGHT, req);
                if (acceptable(res, reading)) {
                    text = res.text().trim();
                    provider = res.provider();
                }
            } catch (Exception e) {
                log.warn("Insight LLM call failed: {}", e.toString());
            }
        }
        if (text == null) text = high ? templateHigh(reading, tags) : templateLow(reading, tags);

        Insight insight = new Insight("ins-" + UUID.randomUUID().toString().substring(0, 8), kind,
                SkopjeTime.format(Instant.now()), text, reading, used, provider);
        try {
            repo.save(insight);
        } catch (Exception e) {
            log.warn("Could not store insight: {}", e.toString());
        }
        version.incrementAndGet();
        EventBus b = bus.getIfAvailable();
        if (b != null) b.publish("insight", insight);
        return insight;
    }

    /** Model text is used unless it is the "none" apology, empty, or a scripted text written for a different value. */
    static boolean acceptable(LlmResult res, GlucoseReading reading) {
        if (res == null || res.text() == null || res.text().isBlank()) return false;
        String p = res.provider() == null ? "none" : res.provider();
        if ("none".equals(p)) return false;
        if ("scripted".equals(p)) return res.text().contains(SkopjeTime.mk(reading.mmol()));
        return true;
    }

    String userPrompt(String kind, GlucoseReading reading, DocTags tags) {
        Instant ts = SkopjeTime.parse(reading.ts());
        String sheet = "";
        PatientRecordService p = patient.getIfAvailable();
        if (p != null) {
            try { sheet = p.factSheet(); } catch (Exception ignored) { }
        }
        StringBuilder sb = new StringBuilder();
        sb.append("Настан: ").append(KIND_HIGH.equals(kind) ? "ВИСОК шеќер (над 13,9 mmol/L)" : "НИЗОК шеќер (под 3,9 mmol/L)").append('\n');
        sb.append("Мерење од сензорот (CGM): ").append(SkopjeTime.mk(reading.mmol())).append(" mmol/L, тренд: ")
                .append(Trend.label(reading.trend())).append(", време: ").append(SkopjeTime.hhmm(ts))
                .append(" (").append(SkopjeTime.partOfDay(ts)).append(")\n");
        sb.append("Целен опсег: 3,9–10,0 mmol/L ").append(tags.diabetes()).append('\n');
        sb.append("Ограничувања: натриум до 2000 mg дневно, течности до 1,5 L дневно ").append(tags.limits()).append('\n');
        if (!sheet.isBlank()) sb.append("\nКартон на пациентот:\n").append(sheet).append('\n');
        sb.append('\n');
        if (KIND_HIGH.equals(kind)) {
            sb.append("""
                    Напиши: (1) кратко што значи вредноста; (2) КОНКРЕТЕН предлог за следниот оброк/ужина со низок
                    гликемиски индекс И малку сол, соодветен за времето од денот (без сирење, кашкавал, сувомеснато,
                    туршија, бел леб, пити, слатки); (3) течности само во рамки на 1,5 L дневно – НЕ препорачувај
                    „пијте многу вода“; (4) лесна прошетка 10–15 мин ако се чувствува добро; (5) повторно мерење за 1–2
                    часа, а ако остане над 13,9 или се појават симптоми – матичен лекар; повраќање/збунетост → 194 или 112.
                    Не менувај дози на лекови. Цитирај ги изворите ([D3] за целниот опсег, [D8] за ограничувањата).""");
        } else {
            sb.append("""
                    Напиши правило 15-15: 15 g брз шеќер (3–4 таблети гликоза или 1 лажица шеќер во малку вода –
                    не голема чаша сок поради ограничувањето на течности), повторно мерење за 15 минути, повтори ако е
                    сè уште под 3,9; кажи на некој од семејството и не вози; ако има збунетост, губење свест или не може
                    да голта → веднаш 194. Јави се кај матичниот лекар денес. Не менувај дози на лекови.
                    Цитирај ги изворите ([D3], [D8]).""");
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------------------------------- templates

    static String templateHigh(GlucoseReading r, DocTags t) {
        Instant ts = SkopjeTime.parse(r.ts());
        String meal = switch (SkopjeTime.partOfDay(ts)) {
            case "утро", "претпладне" -> "овесна каша на вода со цимет и неколку несолени ореви, без шеќер и мед";
            case "попладне" -> "салата од свеж зеленчук со варено пилешко или риба и малку маслиново масло – без сирење";
            case "вечер" -> "зеленчук на пареа (брокула, тиквички, боранија) со парче печена риба или пилешко, без леб";
            default -> "ако сте гладни, мала ужина: едно мало зелено јаболко или неколку несолени бадеми";
        };
        return """
                **Шеќерот е %s mmol/L** (тренд: %s) – над вашиот целен опсег од 3,9 до 10,0 mmol/L %s.

                **Предлог за следниот оброк:** %s. Изберете храна со низок гликемиски индекс и малку сол – до 2000 mg натриум дневно %s. Избегнувајте бел леб, пити, слатки и солени храни (сирење, кашкавал, сувомеснато, туршија).

                **Течности:** не пијте „многу вода“ – држете се до вашето ограничување од 1,5 L дневно %s.

                **Движење:** ако се чувствувате добро, лесна прошетка 10–15 минути.

                Измерете повторно за 1–2 часа. Ако остане над 13,9 mmol/L или се појават силна жед, слабост или замор – јавете се кај матичниот лекар. При повраќање или збунетост – **194 или 112**. Не ја менувајте сами дозата на лековите."""
                .formatted(SkopjeTime.mk(r.mmol()), Trend.label(r.trend()), t.diabetes(), meal, t.limits(), t.limits());
    }

    static String templateLow(GlucoseReading r, DocTags t) {
        return """
                **Шеќерот е %s mmol/L** (тренд: %s) – под вашиот целен опсег од 3,9 до 10,0 mmol/L %s.

                **Правило 15-15:**
                1. Веднаш земете 15 g брз шеќер – 3–4 таблети гликоза или 1 лажица шеќер растворен во малку вода (подобро отколку голема чаша сок, поради ограничувањето на течности од 1,5 L дневно %s).
                2. Измерете повторно за 15 минути. Ако е сè уште под 3,9 mmol/L – повторете.
                3. Кога ќе се врати над 3,9, ако следниот оброк е за повеќе од еден час, изедете мала ужина (на пр. парче интегрален леб).

                Кажете на некој од семејството дека имате низок шеќер и не возете. Јавете се кај матичниот лекар денес. Ако се појави збунетост, губење свест или не можете да голтате – **веднаш 194 или 112**."""
                .formatted(SkopjeTime.mk(r.mmol()), Trend.label(r.trend()), t.diabetes(), t.limits());
    }

    // ------------------------------------------------------------------------------------------- facts

    private List<Fact> facts() {
        PatientRecordService p = patient.getIfAvailable();
        if (p == null) return List.of();
        try {
            return p.facts();
        } catch (Exception e) {
            return List.of();
        }
    }

    static List<String> usedFactIds(String kind, List<Fact> facts) {
        Set<String> ids = new LinkedHashSet<>();
        for (Fact f : facts) {
            String code = f.code() == null ? "" : f.code();
            String label = f.label() == null ? "" : f.label().toLowerCase();
            boolean diabetes = "diagnosis".equals(f.kind()) && code.startsWith("E11");
            boolean hf = "diagnosis".equals(f.kind()) && code.startsWith("I50");
            boolean cgm = "device".equals(f.kind());
            boolean sodium = "limit".equals(f.kind()) && (label.contains("сол") || label.contains("натриум"));
            boolean fluid = "limit".equals(f.kind()) && label.contains("течност");
            boolean metformin = "therapy".equals(f.kind()) && "metformin".equals(f.ingredientId());
            if (KIND_HIGH.equals(kind)) {
                if (diabetes || hf || sodium || fluid || cgm) ids.add(f.id());
            } else {
                if (diabetes || metformin || fluid || cgm) ids.add(f.id());
            }
        }
        if (ids.isEmpty()) {
            return KIND_HIGH.equals(kind) ? List.of("F1", "F2", "F14", "F15", "F16") : List.of("F1", "F8", "F15", "F16");
        }
        return new ArrayList<>(ids);
    }

    /** Citation tags for the glucose target (D3) and the sodium/fluid limits (D8), taken from the facts. */
    record DocTags(String diabetes, String limits) {
        static DocTags from(List<Fact> facts) {
            String diabetes = null, limits = null;
            for (Fact f : facts) {
                if (f.sourceDocId() == null) continue;
                if (diabetes == null && "diagnosis".equals(f.kind()) && f.code() != null && f.code().startsWith("E11")) diabetes = f.sourceDocId();
                if (limits == null && "limit".equals(f.kind())) limits = f.sourceDocId();
            }
            return new DocTags("[" + (diabetes == null ? "D3" : diabetes) + "]", "[" + (limits == null ? "D8" : limits) + "]");
        }
    }
}
