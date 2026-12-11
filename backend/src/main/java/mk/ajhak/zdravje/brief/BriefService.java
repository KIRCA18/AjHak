package mk.ajhak.zdravje.brief;

import mk.ajhak.zdravje.ai.LlmMessage;
import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.LlmResult;
import mk.ajhak.zdravje.ai.ModelRouter;
import mk.ajhak.zdravje.ai.Route;
import mk.ajhak.zdravje.alerts.AlertService;
import mk.ajhak.zdravje.api.Brief;
import mk.ajhak.zdravje.api.Citation;
import mk.ajhak.zdravje.api.ClinicalDocument;
import mk.ajhak.zdravje.api.DoctorAlert;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.GlucoseReading;
import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.api.Lab;
import mk.ajhak.zdravje.api.PatientProfile;
import mk.ajhak.zdravje.journal.JournalService;
import mk.ajhak.zdravje.knowledge.DocumentService;
import mk.ajhak.zdravje.knowledge.PatientRecordService;
import mk.ajhak.zdravje.telemetry.GlucoseService;
import mk.ajhak.zdravje.telemetry.InsightService;
import mk.ajhak.zdravje.telemetry.PromptText;
import mk.ajhak.zdravje.telemetry.SkopjeTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pre-visit (14 days) and weekly (7 days) briefs for the матичен лекар. Stats and questions are deterministic;
 * the LLM (Route.BRIEF) only writes the narrative, with a template fallback. Cached per kind until
 * {@code refresh=true} or new journal entries / insights / demo reset.
 */
@Service
public class BriefService {
    private static final Logger log = LoggerFactory.getLogger(BriefService.class);
    private static final Pattern DOC_TAG = Pattern.compile("\\[(D\\d+|U\\d+)]");
    private static final String DEFAULT_SYSTEM = """
            Ти си Vezilka, асистент што подготвува краток клинички извештај за матичниот лекар на македонски.
            Користи само дадените податоци, не поставувај дијагнози и не препорачувај промена на терапија.
            Цитирај ги изворите со ознаки [D3], [D6], [D8] каде што е релевантно.""";

    private record Cached(Brief brief, String key) {}

    private final GlucoseService glucose;
    private final JournalService journal;
    private final InsightService insights;
    private final ObjectProvider<PatientRecordService> patient;
    private final ObjectProvider<DocumentService> documents;
    private final ObjectProvider<ModelRouter> router;
    private final ObjectProvider<AlertService> alerts;
    private final Map<String, Cached> cache = new ConcurrentHashMap<>();

    public BriefService(GlucoseService glucose, JournalService journal, InsightService insights,
                        ObjectProvider<PatientRecordService> patient, ObjectProvider<DocumentService> documents,
                        ObjectProvider<ModelRouter> router, ObjectProvider<AlertService> alerts) {
        this.glucose = glucose;
        this.journal = journal;
        this.insights = insights;
        this.patient = patient;
        this.documents = documents;
        this.router = router;
        this.alerts = alerts;
    }

    public static int days(String kind) {
        return switch (kind) {
            case "previsit" -> 14;
            case "weekly" -> 7;
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Непознат вид извештај: " + kind);
        };
    }

    public void clearCache() {
        cache.clear();
    }

    public synchronized Brief get(String kind, boolean refresh) {
        days(kind);
        String key = journal.version() + ":" + insights.version();
        Cached c = cache.get(kind);
        if (!refresh && c != null && c.key().equals(key)) return c.brief();
        Brief b = generate(kind);
        cache.put(kind, new Cached(b, key));
        return b;
    }

    public DoctorAlert send(String kind) {
        Brief b = get(kind, false);
        AlertService a = alerts.getIfAvailable();
        if (a == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Известувањето до лекарот моментално не е достапно.");
        String title = "previsit".equals(kind) ? "Извештај пред преглед" : "Неделен извештај";
        return a.raise("info", "brief", title, alertSummary(b), "patient", null, b.id());
    }

    // ---------------------------------------------------------------------------------------------------------

    Brief generate(String kind) {
        int days = days(kind);
        Instant to = Instant.now();
        Instant from = to.minus(Duration.ofDays(days));
        // CGM history covers 7 days → use what exists
        List<GlucoseReading> readings = glucose.history(Math.min(days * 24, 168));
        List<JournalEntry> entries = journal.between(from, to);

        PatientProfile profile = profile();
        List<Fact> facts = profile == null ? List.of() : profile.facts();
        List<Lab> labs = profile == null ? List.of() : profile.labs();
        double fluidLimit = fluidLimit(profile);

        Brief.Stats stats = new Brief.Stats(BriefStats.glucose(readings), BriefStats.bp(entries), BriefStats.weight(entries));
        List<String> symptoms = BriefStats.symptoms(entries);
        int eveningHighs = BriefStats.eveningHighDays(readings);
        BriefQuestions.Output q = BriefQuestions.build(new BriefQuestions.Input(stats, eveningHighs,
                BriefStats.swelling(entries), BriefStats.maxFluidLiters(entries), fluidLimit, facts, labs));

        String narrative = null;
        String provider = "template";
        ModelRouter r = router.getIfAvailable();
        if (r != null) {
            try {
                String system = PromptText.load("prompts/brief-system.md", DEFAULT_SYSTEM);
                LlmRequest req = new LlmRequest(system,
                        List.of(LlmMessage.user(userPrompt(kind, days, stats, eveningHighs, symptoms, q.questions(), entries))),
                        900, false, "brief-" + kind, null);
                LlmResult res = r.complete(Route.BRIEF, req);
                if (res != null && res.text() != null && !res.text().isBlank()
                        && !"none".equals(res.provider()) && !"scripted".equals(res.provider())) {
                    narrative = res.text().trim();
                    provider = res.provider();
                }
            } catch (Exception e) {
                log.warn("Brief LLM call failed: {}", e.toString());
            }
        }
        if (narrative == null) narrative = template(kind, days, stats, eveningHighs, symptoms, fluidLimit,
                BriefStats.maxFluidLiters(entries), labs);

        Set<String> docIds = new LinkedHashSet<>();
        Matcher m = DOC_TAG.matcher(narrative);
        while (m.find()) docIds.add(m.group(1));
        docIds.addAll(q.docIds());

        return new Brief("brief-" + kind + "-" + UUID.randomUUID().toString().substring(0, 8), kind,
                SkopjeTime.format(to), SkopjeTime.format(from), SkopjeTime.format(to), narrative, stats, symptoms,
                q.questions(), citations(docIds), provider);
    }

    private String userPrompt(String kind, int days, Brief.Stats s, int eveningHighs, List<String> symptoms,
                              List<String> questions, List<JournalEntry> entries) {
        StringBuilder sb = new StringBuilder();
        sb.append("previsit".equals(kind)
                ? "Напиши извештај пред преглед за матичниот лекар (120–200 зборови), клинички стил, за последните " + days + " дена.\n"
                : "Напиши неделен извештај за матичниот лекар (80–150 зборови), клинички стил, за последните 7 дена.\n");
        sb.append("Не давај совети за терапија; само опиши ги наодите и трендовите. Користи ги ознаките [Dx] од картонот.\n\n");
        PatientRecordService p = patient.getIfAvailable();
        if (p != null) {
            try { sb.append("Картон:\n").append(p.factSheet()).append("\n\n"); } catch (Exception ignored) { }
        }
        Brief.GlucoseStats g = s.glucose();
        sb.append("CGM (сензор, последни до 7 дена): просек ").append(SkopjeTime.mk(g.avg())).append(" mmol/L, мин ")
                .append(SkopjeTime.mk(g.min())).append(", макс ").append(SkopjeTime.mk(g.max())).append(", време во опсег 3,9–10,0: ")
                .append(SkopjeTime.mk(g.timeInRangePct())).append("%, хипо епизоди (<3,9): ").append(g.hypoEvents())
                .append(", хипер епизоди (>13,9): ").append(g.hyperEvents()).append(", вечери со шеќер >12 по вечера: ")
                .append(eveningHighs).append(" (целен опсег од [D3])\n");
        if (s.bp().avgSystolic() != null) sb.append("Просечен притисок: ").append(Math.round(s.bp().avgSystolic())).append('/')
                .append(s.bp().avgDiastolic() == null ? "?" : Math.round(s.bp().avgDiastolic())).append(" mmHg\n");
        if (s.weight().first() != null) sb.append("Тежина: ").append(SkopjeTime.mk(s.weight().first())).append(" → ")
                .append(SkopjeTime.mk(s.weight().last())).append(" kg (").append(signed(s.weight().deltaKg())).append(" kg); сува тежина и ограничувања од [D8]\n");
        if (!symptoms.isEmpty()) sb.append("Симптоми од дневникот: ").append(String.join("; ", symptoms)).append('\n');
        sb.append("Записи од дневникот:\n");
        int n = 0;
        for (int i = entries.size() - 1; i >= 0 && n < 25; i--, n++) {
            JournalEntry e = entries.get(i);
            sb.append("- ").append(e.ts(), 0, Math.min(16, e.ts().length())).append(" [").append(e.kind()).append("] ").append(e.text()).append('\n');
        }
        if (!questions.isEmpty()) sb.append("\nПрашања на пациентот (само за контекст): ").append(String.join(" | ", questions)).append('\n');
        return sb.toString();
    }

    static String template(String kind, int days, Brief.Stats s, int eveningHighs, List<String> symptoms,
                           double fluidLimit, Double maxFluid, List<Lab> labs) {
        Brief.GlucoseStats g = s.glucose();
        StringBuilder sb = new StringBuilder();
        sb.append("previsit".equals(kind) ? "**Извештај пред преглед** – последни " + days + " дена.\n\n"
                : "**Неделен извештај** – последни 7 дена.\n\n");
        sb.append("**Гликемија (CGM):** просек ").append(SkopjeTime.mk(g.avg())).append(" mmol/L (")
                .append(SkopjeTime.mk(g.min())).append("–").append(SkopjeTime.mk(g.max())).append("), време во целниот опсег 3,9–10,0 mmol/L [D3]: ")
                .append(SkopjeTime.mk(g.timeInRangePct())).append("%. Хипогликемии (<3,9): ").append(g.hypoEvents())
                .append("; хипергликемии (>13,9): ").append(g.hyperEvents()).append('.');
        if (eveningHighs > 0) sb.append(" Постпрандијални вечерни вредности над 12 mmol/L во ").append(eveningHighs)
                .append(eveningHighs == 1 ? " вечер" : " вечери").append(", по оброци богати со јаглехидрати.");
        sb.append("\n\n");
        if (s.bp().avgSystolic() != null) {
            sb.append("**Крвен притисок:** просечно ").append(Math.round(s.bp().avgSystolic())).append('/')
                    .append(s.bp().avgDiastolic() == null ? "?" : Math.round(s.bp().avgDiastolic())).append(" mmHg. ");
        }
        if (s.weight().first() != null) {
            sb.append("**Тежина:** ").append(SkopjeTime.mk(s.weight().first())).append(" → ").append(SkopjeTime.mk(s.weight().last()))
                    .append(" kg (").append(signed(s.weight().deltaKg())).append(" kg) – кај HFrEF со ограничување на течности ")
                    .append(SkopjeTime.mk(fluidLimit)).append(" L/ден [D8].");
            if (maxFluid != null && maxFluid > fluidLimit) sb.append(" Еден ден пријавен внес од ").append(SkopjeTime.mk(maxFluid)).append(" L.");
        }
        sb.append("\n\n");
        if (!symptoms.isEmpty()) sb.append("**Симптоми:** ").append(joinSentences(symptoms)).append("\n\n");
        Optional<Lab> k = labs.stream().filter(l -> "K".equals(l.code())).max((a, b) -> a.date().compareTo(b.date()));
        Optional<Lab> a1c = labs.stream().filter(l -> "HbA1c".equals(l.code())).max((a, b) -> a.date().compareTo(b.date()));
        if (k.isPresent() || a1c.isPresent()) {
            sb.append("**Последни лаборатории:** ");
            a1c.ifPresent(l -> sb.append("HbA1c ").append(SkopjeTime.mk(l.value())).append("% [").append(l.sourceDocId()).append("]; "));
            k.ifPresent(l -> sb.append("K⁺ ").append(SkopjeTime.mk(l.value())).append(" mmol/L [").append(l.sourceDocId()).append("]."));
            sb.append('\n');
        }
        return sb.toString().trim();
    }

    /** Journal symptoms are full sentences: drop their final punctuation and join as one list ("а; б; в."). */
    static String joinSentences(List<String> items) {
        List<String> parts = items.stream().map(s -> s.strip().replaceAll("[.;!\\s]+$", "")).filter(s -> !s.isEmpty()).toList();
        return parts.isEmpty() ? "" : String.join("; ", parts) + ".";
    }

    private static String signed(Double d) {
        if (d == null) return "?";
        return (d > 0 ? "+" : "") + SkopjeTime.mk(d);
    }

    static String alertSummary(Brief b) {
        Brief.GlucoseStats g = b.stats().glucose();
        StringBuilder sb = new StringBuilder(b.narrative()).append("\n\n**Клучни показатели**\n");
        sb.append("- Глукоза: просек ").append(SkopjeTime.mk(g.avg())).append(" mmol/L, TIR ").append(SkopjeTime.mk(g.timeInRangePct()))
                .append("%, хипо ").append(g.hypoEvents()).append(", хипер ").append(g.hyperEvents()).append('\n');
        if (b.stats().bp().avgSystolic() != null) sb.append("- Притисок: ").append(Math.round(b.stats().bp().avgSystolic())).append('/')
                .append(b.stats().bp().avgDiastolic() == null ? "?" : Math.round(b.stats().bp().avgDiastolic())).append(" mmHg\n");
        if (b.stats().weight().first() != null) sb.append("- Тежина: ").append(SkopjeTime.mk(b.stats().weight().first())).append(" → ")
                .append(SkopjeTime.mk(b.stats().weight().last())).append(" kg (").append(signed(b.stats().weight().deltaKg())).append(" kg)\n");
        if (!b.questionsForDoctor().isEmpty()) {
            sb.append("\n**Прашања на пациентот**\n");
            for (String q : b.questionsForDoctor()) sb.append("- ").append(q).append('\n');
        }
        return sb.toString().trim();
    }

    private PatientProfile profile() {
        PatientRecordService p = patient.getIfAvailable();
        if (p == null) return null;
        try {
            return p.profile();
        } catch (Exception e) {
            return null;
        }
    }

    private static double fluidLimit(PatientProfile p) {
        if (p != null && p.limits() != null && p.limits().get("fluidLitersPerDay") instanceof Number n) return n.doubleValue();
        return 1.5;
    }

    private List<Citation> citations(Set<String> ids) {
        DocumentService ds = documents.getIfAvailable();
        List<Citation> out = new ArrayList<>();
        for (String id : ids) {
            Optional<ClinicalDocument> d = Optional.empty();
            if (ds != null) {
                try { d = ds.get(id); } catch (Exception ignored) { }
            }
            if (d.isPresent()) {
                ClinicalDocument doc = d.get();
                out.add(new Citation(doc.id(), doc.typeLabel(), doc.title(), doc.date(), snippet(doc.content()), 1.0));
            } else {
                out.add(new Citation(id, "", id, "", "", 1.0));
            }
        }
        return out;
    }

    private static String snippet(String content) {
        if (content == null) return "";
        String t = content.replaceAll("[*#>_`]", "").replaceAll("\\s+", " ").trim();
        return t.length() > 180 ? t.substring(0, 177) + "…" : t;
    }
}
