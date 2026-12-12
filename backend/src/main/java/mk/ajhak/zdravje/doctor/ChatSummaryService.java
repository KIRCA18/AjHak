package mk.ajhak.zdravje.doctor;

import mk.ajhak.zdravje.ai.LlmMessage;
import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.LlmResult;
import mk.ajhak.zdravje.ai.ModelRouter;
import mk.ajhak.zdravje.ai.Route;
import mk.ajhak.zdravje.api.ChatSummary;
import mk.ajhak.zdravje.api.DrugCheckResult;
import mk.ajhak.zdravje.api.PatientQuestion;
import mk.ajhak.zdravje.api.WeeklyActivity;
import mk.ajhak.zdravje.knowledge.DrugCheckService;
import mk.ajhak.zdravje.telemetry.PromptText;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One week of the patient's questions to the assistant, summarised for the doctor without quoting them.
 * Grouping, counts and drug mentions are rules ({@link ChatSummaryRules}); the LLM (Route.BRIEF) only rewords
 * the overview and the per-topic sentences, with the rule template as fallback. Cached by the week's questions.
 */
@Service
public class ChatSummaryService {
    private static final Logger log = LoggerFactory.getLogger(ChatSummaryService.class);
    static final int MAX_SENTENCE = 280;
    private static final String DEFAULT_SYSTEM = """
            Ти си асистент што сумира за матичниот лекар што прашувал пациентот во разговорите со здравствениот асистент.
            Пишувај само на македонски јазик, со кирилица, клинички и концизно, во трето лице. Не користи зборови од други јазици
            (англиски, шпански, кинески…); латиница е дозволена само за имиња на лекови и кратенки како INR или HbA1c.
            Пациентот го нарекуваш по име, никогаш „пациентот“.
            Не цитирај ги прашањата дословно, туку опиши ја суштината. Не поставувај дијагнози и не давај препораки за терапија.
            Не измислувај ништо што го нема во прашањата. Одговори само со еден JSON објект.""";

    private final DoctorPanelService panel;
    private final ObjectProvider<ModelRouter> router;
    private final ObjectProvider<DrugCheckService> drugs;
    private final JsonMapper json;
    private final Map<String, ChatSummary> cache = new ConcurrentHashMap<>();

    public ChatSummaryService(DoctorPanelService panel, ObjectProvider<ModelRouter> router,
                              ObjectProvider<DrugCheckService> drugs, JsonMapper json) {
        this.panel = panel;
        this.router = router;
        this.drugs = drugs;
        this.json = json;
    }

    public ChatSummary summary(String patientId, int week) {
        WeeklyActivity w = panel.weekly(patientId, week);
        List<PatientQuestion> qs = w.questions();
        String name = panel.fullName(patientId);
        String key = patientId + "|" + name + "|" + qs.stream().map(q -> q.id() + ":" + q.text().hashCode()).toList();
        ChatSummary hit = cache.get(key);
        if (hit != null) return new ChatSummary(patientId, w.periodFrom(), w.periodTo(), hit.questions(), hit.emergencies(),
                hit.overview(), hit.points(), hit.provider());

        List<ChatSummary.Point> points = ChatSummaryRules.points(qs, this::drugName);
        String overview = ChatSummaryRules.overview(name, qs.size(), points);
        String provider = "rules";
        if (!qs.isEmpty()) {
            Worded llm = reword(name, qs, points);
            if (llm != null) {
                overview = llm.overview() == null ? overview : llm.overview();
                points = llm.points();
                provider = llm.provider();
            }
        }
        int emergencies = (int) qs.stream().filter(PatientQuestion::emergency).count();
        ChatSummary out = new ChatSummary(patientId, w.periodFrom(), w.periodTo(), qs.size(), emergencies, overview,
                points, provider);
        cache.put(key, out);
        return out;
    }

    private String drugName(String text) {
        DrugCheckService d = drugs.getIfAvailable();
        if (d == null) return null;
        try {
            if (d.detectMention(text).isEmpty()) return null;
            DrugCheckResult r = d.check(text);
            return r == null || r.product() == null ? null : r.product().brand();
        } catch (Exception e) {
            log.debug("Drug mention lookup failed: {}", e.toString());
            return null;
        }
    }

    private record Worded(String overview, List<ChatSummary.Point> points, String provider) {}

    /** LLM wording for the overview and each topic; null when no real provider answered or the JSON is unusable. */
    private Worded reword(String name, List<PatientQuestion> qs, List<ChatSummary.Point> points) {
        ModelRouter r = router.getIfAvailable();
        if (r == null) return null;
        try {
            String system = PromptText.load("prompts/chat-summary-system.md", DEFAULT_SYSTEM);
            LlmRequest req = new LlmRequest(system, List.of(LlmMessage.user(userPrompt(name, qs, points))), 700, true,
                    null, null);
            LlmResult res = r.complete(Route.BRIEF, req);
            if (res == null || res.text() == null || "none".equals(res.provider()) || "scripted".equals(res.provider())) {
                return null;
            }
            String text = res.text();
            int a = text.indexOf('{'), b = text.lastIndexOf('}');
            if (a < 0 || b <= a) return null;
            JsonNode root = json.readTree(text.substring(a, b + 1));
            Set<String> allowed = new HashSet<>();
            points.forEach(p -> allowed.addAll(p.mentions()));
            String overview = clean(root.path("overview").asString(""));
            if (ChatSummaryRules.foreign(overview, allowed)) {
                log.info("Chat summary overview rejected (not Macedonian): {}", overview);
                overview = null;
            }
            JsonNode topics = root.path("topics");
            List<ChatSummary.Point> out = new ArrayList<>();
            for (ChatSummary.Point p : points) {
                String s = clean(topics.path(p.topic()).asString(""));
                if (ChatSummaryRules.foreign(s, allowed)) {
                    log.info("Chat summary sentence rejected (not Macedonian): {}", s);
                    s = null;
                }
                out.add(s == null ? p : new ChatSummary.Point(p.topic(), p.label(), p.count(), s, p.mentions()));
            }
            return new Worded(overview, out, res.provider());
        } catch (Exception e) {
            log.warn("Chat summary LLM call failed: {}", e.toString());
            return null;
        }
    }

    private static String clean(String s) {
        if (s == null) return null;
        s = s.strip();
        if (s.isEmpty()) return null;
        return s.length() > MAX_SENTENCE ? s.substring(0, MAX_SENTENCE - 1).strip() + "…" : s;
    }

    static String userPrompt(String name, List<PatientQuestion> qs, List<ChatSummary.Point> points) {
        StringBuilder sb = new StringBuilder();
        if (name != null && !name.isBlank()) sb.append("Пациентот се вика ").append(name.strip()).append(".\n\n");
        sb.append("Прашања на пациентот до асистентот во оваа недела, по теми (само за тебе, не ги цитирај):\n");
        for (ChatSummary.Point p : points) {
            sb.append("\n[").append(p.topic()).append("] ").append(p.label());
            if (!p.mentions().isEmpty()) sb.append(" (спомнати лекови: ").append(String.join(", ", p.mentions())).append(')');
            sb.append('\n');
            for (PatientQuestion q : qs) {
                String t = ChatSummaryRules.ORDER.contains(q.topic()) ? q.topic() : "general";
                if (t.equals(p.topic())) sb.append("- ").append(q.emergency() ? "(итно) " : "").append(q.text()).append('\n');
            }
        }
        sb.append("""

                Врати JSON: {"overview": "<1–2 реченици што почнуваат со името на пациентот: за што најмногу се грижи оваа недела>",
                "topics": {"<ознака на темата>": "<една реченица, до 30 зборови, што почнува со глагол, на пр. „Прашуваше…“>"}}
                Користи ги точно ознаките на темите од горе (на пр. "drug", "symptom"). Спомени ги лековите по име ако се дадени.
                """);
        return sb.toString();
    }
}
