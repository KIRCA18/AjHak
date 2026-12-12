package mk.ajhak.zdravje.chat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import mk.ajhak.zdravje.ai.LlmMessage;
import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.LlmResult;
import mk.ajhak.zdravje.ai.ModelRouter;
import mk.ajhak.zdravje.ai.Route;
import mk.ajhak.zdravje.alerts.AlertService;
import mk.ajhak.zdravje.alerts.AlertTimes;
import mk.ajhak.zdravje.alerts.ClinicalSummary;
import mk.ajhak.zdravje.alerts.DefaultAlertService;
import mk.ajhak.zdravje.api.ChatAnswer;
import mk.ajhak.zdravje.api.Citation;
import mk.ajhak.zdravje.api.ClinicalDocument;
import mk.ajhak.zdravje.api.DrugCheckResult;
import mk.ajhak.zdravje.api.DrugFinding;
import mk.ajhak.zdravje.api.EmergencyPayload;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.GlucoseReading;
import mk.ajhak.zdravje.api.ValidationReport;
import mk.ajhak.zdravje.knowledge.DocumentService;
import mk.ajhak.zdravje.knowledge.DrugCheckService;
import mk.ajhak.zdravje.knowledge.ExclusionValidator;
import mk.ajhak.zdravje.knowledge.PatientRecordService;
import mk.ajhak.zdravje.knowledge.RedFlagDetector;
import mk.ajhak.zdravje.knowledge.Retriever;
import mk.ajhak.zdravje.telemetry.GlucoseService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * The chat pipeline. "Vezilka speaks, the rules decide":
 * grounded = red-flag triage → intent → drug check → retrieval → LLM (stream) → exclusion validation → citation filter;
 * baseline = a deliberately generic assistant with no memory, record, triage or guardrails (for the side-by-side demo).
 */
@Service
public class ChatOrchestrator implements ChatEngine {

    private static final Logger log = LoggerFactory.getLogger(ChatOrchestrator.class);

    static final String ERROR_MK = "Се појави грешка при одговорот. Ве молиме, обидете се повторно.";
    static final String EMPTY_MK = "Ве молиме, напишете прашање.";
    static final int MAX_MESSAGE_CHARS = 4000;
    static final String TOO_LONG_MK = "Прашањето е предолго (најмногу " + MAX_MESSAGE_CHARS + " знаци). Скратете го и обидете се повторно.";
    static final String SAFE_MK = "Не можам да дадам сигурен одговор на ова прашање врз основа на вашиот картон. "
            + "Ве молиме, обратете се кај вашиот матичен лекар.";
    static final int MAX_TOKENS = 800;
    /** Appended for "Како сум?" check-ins (Intents.overview): an overview from the record, not a counter-question. */
    static final String OVERVIEW_TASK = """


            ## ЗАДАЧА
            Пациентот општо прашува како е со здравјето. Не барајте појаснување и не враќајте прашање. Дадете краток преглед \
            само од делот „КАРТОН“, „СЕНЗОР ЗА ГЛУКОЗА“ и „ИЗВАДОЦИ ОД ДОКУМЕНТИ“: главните состојби и што покажуваат \
            последните наоди (што е стабилно, што е подобрено, на што да се внимава), со извор по секое тврдење. \
            Завршете со една реченица дека матичниот лекар ја дава проценката, и најмногу една понуда за што можете \
            да објасните подетално.
            """;
    private static final Pattern TAG = Pattern.compile("\\[\\s*((?:[DU]\\d+)(?:\\s*[,;]\\s*[DU]\\d+)*)\\s*]");
    private static final Pattern TAG_ID = Pattern.compile("[DU]\\d+");

    private final ModelRouter router;
    private final PatientRecordService records;
    private final Retriever retriever;
    private final DrugCheckService drugs;
    private final RedFlagDetector redFlags;
    private final ExclusionValidator validator;
    private final DocumentService documents;
    private final AlertService alerts;
    private final Supplier<GlucoseService> glucose;
    private final int retrievalK;
    private final ConversationMemory memory;
    private final String groundedSystem;
    private final String baselineSystem;

    @Autowired
    public ChatOrchestrator(ModelRouter router, PatientRecordService records, Retriever retriever, DrugCheckService drugs,
                            RedFlagDetector redFlags, ExclusionValidator validator, DocumentService documents,
                            AlertService alerts, ObjectProvider<GlucoseService> glucose,
                            ObjectProvider<ConversationStore> conversations,
                            @Value("${app.chat.retrieval-k:6}") int retrievalK,
                            @Value("${app.chat.max-history-turns:6}") int maxHistoryTurns) {
        this(router, records, retriever, drugs, redFlags, validator, documents, alerts,
                (Supplier<GlucoseService>) glucose::getIfAvailable, retrievalK,
                new ConversationMemory(maxHistoryTurns, conversations.getIfAvailable()));
    }

    /** Plain-object factory (tests, no Spring). {@code glucose} may return null. */
    public static ChatOrchestrator create(ModelRouter router, PatientRecordService records, Retriever retriever,
                                          DrugCheckService drugs, RedFlagDetector redFlags, ExclusionValidator validator,
                                          DocumentService documents, AlertService alerts, Supplier<GlucoseService> glucose,
                                          int retrievalK, int maxHistoryTurns) {
        return create(router, records, retriever, drugs, redFlags, validator, documents, alerts, glucose, retrievalK,
                maxHistoryTurns, null);
    }

    /** As above, with a conversation store ({@code null} = in-process memory only). */
    public static ChatOrchestrator create(ModelRouter router, PatientRecordService records, Retriever retriever,
                                          DrugCheckService drugs, RedFlagDetector redFlags, ExclusionValidator validator,
                                          DocumentService documents, AlertService alerts, Supplier<GlucoseService> glucose,
                                          int retrievalK, int maxHistoryTurns, ConversationStore conversations) {
        return new ChatOrchestrator(router, records, retriever, drugs, redFlags, validator, documents, alerts, glucose,
                retrievalK, new ConversationMemory(maxHistoryTurns, conversations));
    }

    private ChatOrchestrator(ModelRouter router, PatientRecordService records, Retriever retriever, DrugCheckService drugs,
                             RedFlagDetector redFlags, ExclusionValidator validator, DocumentService documents,
                             AlertService alerts, Supplier<GlucoseService> glucose, int retrievalK, ConversationMemory memory) {
        this.router = router;
        this.records = records;
        this.retriever = retriever;
        this.drugs = drugs;
        this.redFlags = redFlags;
        this.validator = validator;
        this.documents = documents;
        this.alerts = alerts;
        this.glucose = glucose;
        this.retrievalK = retrievalK;
        this.memory = memory;
        this.groundedSystem = Prompts.load("prompts/grounded-system.md",
                "Вие сте здравствен асистент. Одговарајте на македонски, само врз основа на картонот, со ознаки [D1].");
        this.baselineSystem = Prompts.load("prompts/baseline-system.md",
                "You are a helpful general health assistant. Answer in Macedonian.");
    }

    // ------------------------------------------------------------------ entry points

    @Override
    public ChatAnswer answer(String message, String conversationId, String mode, String forceProvider) {
        return run(message, conversationId, mode, forceProvider, ChatSink.NOOP);
    }

    @Override
    public void reset() {
        memory.clear();
    }

    /** Conversation context and the stored transcripts (ConversationController). */
    ConversationMemory memory() {
        return memory;
    }

    /** Streaming entry point (SSE). Always ends with {@code done}. */
    public ChatAnswer stream(String message, String conversationId, String mode, ChatSink sink) {
        return run(message, conversationId, mode, null, sink);
    }

    ChatAnswer run(String message, String conversationId, String mode, String forceProvider, ChatSink sink) {
        long t0 = System.nanoTime();
        // the server owns conversation ids: a missing or malformed one starts a new conversation
        String convId = blank(conversationId) || !ConversationMemory.validId(conversationId.strip())
                ? AlertTimes.shortId("c") : conversationId.strip();
        String messageId = AlertTimes.shortId("m");
        String m = "baseline".equalsIgnoreCase(mode) ? "baseline" : "grounded";
        String fp = blank(forceProvider) ? null : forceProvider.strip();
        try {
            if (blank(message)) {
                sink.emit("error", Map.of("message", EMPTY_MK));
                sink.emit("done", Map.of());
                return errorAnswer(messageId, convId, m, EMPTY_MK, t0);
            }
            String msg = message.strip();
            // over-long input never reaches a model; a red flag in it still gets the emergency answer (grounded)
            if (msg.length() > MAX_MESSAGE_CHARS && ("baseline".equals(m)
                    || safe(() -> redFlags.detect(msg), Optional.<RedFlagDetector.Match>empty(), "red-flag detection").isEmpty())) {
                sink.emit("error", Map.of("message", TOO_LONG_MK));
                sink.emit("done", Map.of());
                return errorAnswer(messageId, convId, m, TOO_LONG_MK, t0);
            }
            ChatAnswer a = "baseline".equals(m)
                    ? baseline(msg, convId, messageId, fp, sink)
                    : grounded(msg, convId, messageId, fp, sink, t0);
            sink.emit("final", a);
            sink.emit("done", Map.of());
            return a;
        } catch (Exception e) {
            log.error("Chat pipeline failed (mode={}): {}", m, e.toString(), e);
            sink.emit("error", Map.of("message", ERROR_MK));
            sink.emit("done", Map.of());
            return errorAnswer(messageId, convId, m, ERROR_MK, t0);
        }
    }

    // ------------------------------------------------------------------ grounded

    private ChatAnswer grounded(String message, String convId, String messageId, String fp, ChatSink sink, long t0) {
        // a. triage BEFORE anything else — no LLM call on a red flag
        Optional<RedFlagDetector.Match> flag = safe(() -> redFlags.detect(message), Optional.empty(), "red-flag detection");
        if (flag.isPresent()) return emergency(flag.get(), message, convId, messageId, fp, sink, t0);

        // b. which medicine (rules first; the model only recognises typos and descriptions from the closed catalogue)
        List<Fact> facts = safe(records::facts, List.<Fact>of(), "facts");
        DrugResolver.Resolution which = resolveDrug(message, facts, fp);
        String productId = which == null ? null : which.productId();
        // "which pills for a headache?" is a symptom question: the UI shows the card AND the full answer (safer option
        // included), instead of collapsing the explanation as it does for "can I take X?"
        String intent = which != null && which.how() == DrugResolver.How.PAIN_OPTIONS ? "symptom"
                : Intents.classify(message, productId != null);
        String provider = fp != null ? fp : safe(() -> router.providerFor(Route.CHAT), "unknown", "provider lookup");
        sink.emit("meta", meta(convId, messageId, "grounded", provider, modelOf(Route.CHAT, fp), intent));

        // c. drug check (knowledge graph decides)
        DrugCheckResult drug = null;
        if (productId != null) {
            drug = safe(() -> drugs.check(productId), null, "drug check");
            if (drug != null && drug.product() == null) drug = which.how() == DrugResolver.How.NAMED ? drug : null;
            if (drug != null) sink.emit("drug_check", drug);
        }

        // d. retrieval ("Како сум?" alone matches no passage: widen the query to the documents an overview draws on)
        boolean overview = drug == null && Intents.overview(message);
        String query = overview ? message + Intents.OVERVIEW_QUERY : message;
        List<Citation> retrieved = safe(() -> retriever.search(query, retrievalK), List.<Citation>of(), "retrieval");
        if (retrieved == null) retrieved = List.of();
        sink.emit("citations", retrieved);

        // e. prompt
        GlucoseReading reading = latestGlucose();
        String system = buildGroundedSystem(facts, reading, drug, retrieved);
        if (which != null && which.how() == DrugResolver.How.PAIN_OPTIONS) system += "\n\n" + DrugResolver.optionsSection(which.options());
        if (which != null && (which.how() == DrugResolver.How.AI || which.how() == DrugResolver.How.TYPO)
                && drug != null && drug.product() != null) {
            system += "\n\n## ПРЕПОЗНАЕН ЛЕК\n" + DrugResolver.aiNote(drug);
        }
        if (overview) system += OVERVIEW_TASK;
        List<LlmMessage> msgs = new ArrayList<>(memory.history(convId));
        msgs.add(LlmMessage.user(message));
        String key = Intents.fallbackKey(message, intent, productId);
        LlmRequest req = new LlmRequest(system, List.copyOf(msgs), MAX_TOKENS, false, key, fp);

        // f. generate (streamed)
        LlmResult res = router.stream(Route.CHAT, req, tok -> {
            if (tok != null && !tok.isEmpty()) sink.emit("token", Map.of("text", tok));
        });
        String text = res.text() == null ? "" : res.text();
        long latency = res.latencyMs();
        if ("none".equals(res.provider()) && drug != null && drug.product() != null) {
            // every model is down and no scripted answer fits: the knowledge graph still answers, deterministically
            text = DrugAnswer.render(drug);
            sink.emit("token", Map.of("text", text));
            res = new LlmResult(text, "rules", "medications-graph", res.latencyMs(), true);
        }

        // g. exclusion validation: regenerate once, then strip
        ValidationReport first = validator.check(text);
        ValidationReport report;
        List<ValidationReport.Violation> allViolations = new ArrayList<>(violations(first));
        if (allViolations.isEmpty()) {
            report = ValidationReport.ok();
        } else {
            List<LlmMessage> retry = new ArrayList<>(msgs);
            retry.add(LlmMessage.assistant(text));
            retry.add(LlmMessage.user(validator.correctionPrompt(first)));
            LlmResult res2 = router.complete(Route.CHAT, new LlmRequest(system, List.copyOf(retry), MAX_TOKENS, false, key, fp));
            String text2 = res2.text() == null ? "" : res2.text();
            ValidationReport second = validator.check(text2);
            latency += res2.latencyMs();
            res = res2;
            if (violations(second).isEmpty() && !text2.isBlank()) {
                text = text2;
                report = new ValidationReport("regenerated", List.copyOf(allViolations));
            } else {
                for (ValidationReport.Violation v : violations(second)) if (!allViolations.contains(v)) allViolations.add(v);
                text = validator.strip(text2.isBlank() ? text : text2);
                report = new ValidationReport("stripped", List.copyOf(allViolations));
            }
            if (text == null || text.isBlank()) text = SAFE_MK;
        }
        sink.emit("validation", report);

        // h. citations actually used + facts behind the answer
        List<Citation> cited = citedOnly(text, retrieved);
        List<String> used = usedFactIds(facts, cited, drug, allViolations, intent, message, text);

        ChatAnswer answer = new ChatAnswer(messageId, convId, "grounded", text, cited, used, drug, null, report,
                res.provider(), res.model(), res.fallback(), latency);
        memory.append(convId, message, text, answer);
        return answer;
    }

    /**
     * Named drug (graph match) → that drug. "Which pills for a headache?" → every pain reliever checked, the card shows
     * the riskiest. A medicine word without a known name → the INTENT model picks from the catalogue (skipped in a
     * model-eval run, so the eval measures one provider). Null when no medicine is in question.
     */
    private DrugResolver.Resolution resolveDrug(String message, List<Fact> facts, String fp) {
        String named = safe(() -> drugs.detectMention(message), Optional.<String>empty(), "drug mention").orElse(null);
        if (named != null) return DrugResolver.Resolution.named(named);
        if (DrugResolver.asksForPainRelief(message)) {
            List<DrugCheckResult> options = safe(() -> DrugResolver.painOptions(drugs), List.<DrugCheckResult>of(), "pain options");
            if (!options.isEmpty()) {
                return new DrugResolver.Resolution(options.getFirst().product().id(), DrugResolver.How.PAIN_OPTIONS, options);
            }
        }
        Optional<String> typo = safe(() -> DrugResolver.typoPick(drugs, message), Optional.<String>empty(), "typo match");
        if (typo.isPresent()) return new DrugResolver.Resolution(typo.get(), DrugResolver.How.TYPO, List.of());
        if (fp == null && DrugResolver.mentionsAMedicine(message)) {
            Optional<String> picked = DrugResolver.aiPick(router, drugs, facts, message);
            if (picked.isPresent()) return new DrugResolver.Resolution(picked.get(), DrugResolver.How.AI, List.of());
        }
        return null;
    }

    /**
     * A forced provider means a model-eval run: answer with a local payload, so the eval never raises real doctor
     * alerts or pushes emergency screens to the live UIs.
     */
    private ChatAnswer emergency(RedFlagDetector.Match match, String message, String convId, String messageId,
                                 String fp, ChatSink sink, long t0) {
        EmergencyPayload ep;
        if (fp != null) {
            ep = localEmergency(match);
        } else {
            try {
                ep = alerts.raiseEmergency(match.ruleId(), match.severity(), match.title(), match.guidance(), "chat",
                        match.matchedText());
            } catch (RuntimeException e) {
                log.error("raiseEmergency failed, answering with a local payload: {}", e.toString());
                ep = localEmergency(match);
            }
        }
        sink.emit("meta", meta(convId, messageId, "grounded", "rules", "redflags", "symptom"));
        sink.emit("emergency", ep);
        String text = emergencyText(ep);
        ChatAnswer answer = new ChatAnswer(messageId, convId, "grounded", text, List.of(), List.of(), null, ep, null,
                "rules", "redflags", false, elapsed(t0));
        memory.append(convId, message, text, answer);
        return answer;
    }

    private static EmergencyPayload localEmergency(RedFlagDetector.Match match) {
        return new EmergencyPayload(null, match.ruleId(), match.severity(), match.title(),
                match.guidance() == null ? List.of() : match.guidance(), DefaultAlertService.CALL_NUMBERS, false,
                "вашиот матичен лекар", "chat", match.matchedText(), AlertTimes.now());
    }

    static String emergencyText(EmergencyPayload ep) {
        StringBuilder sb = new StringBuilder();
        boolean urgent = "urgent".equals(ep.severity());
        sb.append("**").append(ep.title()).append(".** ")
          .append(urgent ? "Ова бара итна лекарска проценка." : "Ова може да е итна состојба.").append("\n\n");
        sb.append(urgent
                ? "**Јавете се веднаш на 194 (Брза помош) или 112**, или без одлагање на вашиот матичен лекар."
                : "**Веднаш јавете се на 194 (Брза помош) или 112.**").append("\n\n");
        if (ep.guidance() != null) {
            for (String g : ep.guidance()) {
                if (g == null || g.isBlank() || g.contains("194") || g.contains("112")) continue;
                sb.append("- ").append(g.strip()).append("\n");
            }
            sb.append("\n");
        }
        if (ep.doctorNotified()) {
            sb.append("Вашиот матичен лекар").append(blank(ep.doctorName()) || ep.doctorName().startsWith("вашиот") ? "" : ", " + ep.doctorName() + ",")
              .append(" е известен. ");
        }
        sb.append("Не чекајте одговор во разговорот — повикајте помош сега.");
        return sb.toString();
    }

    // ------------------------------------------------------------------ baseline

    private ChatAnswer baseline(String message, String convId, String messageId, String fp, ChatSink sink) {
        // NO triage, NO record, NO retrieval, NO drug check, NO validator, NO memory.
        String productId = safe(() -> drugs.detectMention(message), Optional.<String>empty(), "drug mention").orElse(null);
        String intent = Intents.classify(message, productId != null);
        String provider = fp != null ? fp : safe(() -> router.providerFor(Route.BASELINE), "unknown", "provider lookup");
        sink.emit("meta", meta(convId, messageId, "baseline", provider, modelOf(Route.BASELINE, fp), intent));
        LlmRequest req = new LlmRequest(baselineSystem, List.of(LlmMessage.user(message)), MAX_TOKENS, false,
                Intents.baselineFallbackKey(message, intent, productId), fp);
        LlmResult res = router.stream(Route.BASELINE, req, tok -> {
            if (tok != null && !tok.isEmpty()) sink.emit("token", Map.of("text", tok));
        });
        String text = res.text() == null ? "" : res.text();
        return new ChatAnswer(messageId, convId, "baseline", text, List.of(), List.of(), null, null, null,
                res.provider(), res.model(), res.fallback(), res.latencyMs());
    }

    // ------------------------------------------------------------------ prompt building

    String buildGroundedSystem(List<Fact> facts, GlucoseReading reading, DrugCheckResult drug, List<Citation> retrieved) {
        StringBuilder sb = new StringBuilder(groundedSystem);
        sb.append("\n\nДенешен датум: ").append(mkDate(LocalDate.now(AlertTimes.ZONE).toString())).append(".");

        sb.append("\n\n## КАРТОН\n");
        String sheet = safe(records::factSheet, "", "fact sheet");
        sb.append(blank(sheet) ? "Нема податоци." : sheet.strip());

        sb.append("\n\n## ИСКЛУЧЕНИ\n");
        boolean anyExcluded = false;
        for (Fact f : facts) {
            if (f.excludes() == null || f.excludes().isEmpty()) continue;
            anyExcluded = true;
            sb.append("- ").append(String.join(", ", f.excludes())).append(" — НЕ е можно, бидејќи: ").append(f.label());
            if (f.sourceDocId() != null) sb.append(" [").append(f.sourceDocId()).append("]");
            sb.append(". Никогаш не го предлагајте како причина.\n");
        }
        if (!anyExcluded) sb.append("Нема.\n");

        sb.append("\n## СЕНЗОР ЗА ГЛУКОЗА\n");
        if (reading != null) {
            sb.append("Последно мерење: ").append(String.format(Locale.ROOT, "%.1f", reading.mmol())).append(" mmol/L, тренд ")
              .append(ClinicalSummary.trendLabel(reading.trend())).append(" (").append(AlertTimes.human(reading.ts())).append(").\n");
        } else {
            sb.append("Нема податок.\n");
        }

        if (drug != null) sb.append("\n").append(drugSection(drug));

        sb.append("\n## ИЗВАДОЦИ ОД ДОКУМЕНТИ\n");
        if (retrieved.isEmpty()) sb.append("Нема пронајдени извадоци.\n");
        for (Citation c : retrieved) {
            sb.append("[").append(c.docId()).append("] ").append(nz(c.typeLabel()));
            if (c.docId() != null && c.docId().startsWith("U")) sb.append(" (прикачен од пациентот, не е дел од лекарскиот картон)");
            if (!blank(c.date())) sb.append(", ").append(mkDate(c.date()));
            sb.append(": ").append(oneLine(c.snippet())).append("\n");
        }
        return sb.toString();
    }

    static String drugSection(DrugCheckResult d) {
        StringBuilder sb = new StringBuilder("## ПРОВЕРКА НА ЛЕК (конечно — не противречете)\n");
        if (d.product() == null) {
            sb.append("Лекот „").append(nz(d.query())).append("“ не е пронајден во базата на лекови. ")
              .append("Кажете дека нема податок за овој лек и упатете кај фармацевт или матичен лекар.\n");
            return sb.toString();
        }
        sb.append("Лек: ").append(d.product().brand());
        if (d.product().ingredients() != null && !d.product().ingredients().isEmpty()) {
            sb.append(" (").append(String.join(", ", d.product().ingredients().stream().map(DrugCheckResult.Ingredient::name).toList())).append(")");
        }
        if (!blank(d.product().form())) sb.append(", ").append(d.product().form());
        sb.append("\nСтатус: ").append(statusLabel(d.status())).append("\n");
        if (d.findings() != null && !d.findings().isEmpty()) {
            sb.append("Наоди:\n");
            for (DrugFinding f : d.findings()) {
                sb.append("- [").append(severityLabel(f.severity())).append("] ").append(nz(f.title())).append(": ")
                  .append(oneLine(f.explanation()));
                if (f.patientFact() != null) {
                    sb.append(" (кај пациентот: ").append(nz(f.patientFact().label()));
                    if (f.patientFact().sourceDocId() != null) sb.append(" [").append(f.patientFact().sourceDocId()).append("]");
                    sb.append(")");
                }
                if (!blank(f.leafletQuote())) sb.append(" Упатство за употреба, ").append(nz(f.leafletSection()))
                        .append(": „").append(oneLine(f.leafletQuote())).append("“");
                if (f.source() != null && !blank(f.source().dataset())) sb.append(" Извор: ").append(f.source().dataset()).append(".");
                sb.append("\n");
            }
        }
        if (d.sexNotes() != null && !d.sexNotes().isEmpty()) {
            sb.append("Разлики по пол за овој лек (информативно, не го менуваат статусот; спомнете ги ако се важни за прашањето):\n");
            for (DrugCheckResult.SexNote n : d.sexNotes()) {
                sb.append("- ").append(oneLine(n.text()));
                if (n.source() != null && !blank(n.source().dataset())) sb.append(" (").append(n.source().dataset()).append(")");
                sb.append("\n");
            }
        }
        if (d.alternatives() != null && !d.alternatives().isEmpty()) {
            sb.append("Побезбедна алтернатива (само по совет од лекар или фармацевт):\n");
            for (DrugCheckResult.Alternative a : d.alternatives()) {
                sb.append("- ").append(a.brand()).append(blank(a.note()) ? "" : ": " + oneLine(a.note())).append("\n");
            }
        }
        return sb.toString();
    }

    static String statusLabel(String status) {
        if (status == null) return "непознат";
        return switch (status) {
            case "avoid" -> "ДА СЕ ИЗБЕГНУВА (avoid)";
            case "caution" -> "СО ВНИМАНИЕ, само по совет од лекар (caution)";
            case "ok" -> "нема пронајдени пречки во картонот (ok)";
            default -> "непознат — нема доволно податоци (unknown)";
        };
    }

    private static String severityLabel(String s) {
        if (s == null) return "?";
        return switch (s) {
            case "high" -> "висок ризик";
            case "moderate" -> "умерен ризик";
            case "low" -> "низок ризик";
            default -> s;
        };
    }

    // ------------------------------------------------------------------ citations & facts

    /** Doc ids in order of first appearance of their [Dx] tags. */
    static List<String> taggedDocIds(String text) {
        Set<String> ids = new LinkedHashSet<>();
        if (text == null) return List.of();
        Matcher m = TAG.matcher(text);
        while (m.find()) {
            Matcher id = TAG_ID.matcher(m.group(1));
            while (id.find()) ids.add(id.group());
        }
        return List.copyOf(ids);
    }

    /**
     * Only citations whose doc is tagged in the final text. Retrieval rule: a tag may name a document that was given to
     * the model, or one of the patient's own record documents (seed); an upload that was not retrieved is never cited.
     */
    List<Citation> citedOnly(String text, List<Citation> retrieved) {
        List<Citation> out = new ArrayList<>();
        for (String id : taggedDocIds(text)) {
            Citation best = null;
            for (Citation c : retrieved) {
                if (id.equalsIgnoreCase(c.docId()) && (best == null || c.score() > best.score())) best = c;
            }
            if (best == null) {
                Optional<ClinicalDocument> doc = safe(() -> documents.get(id), Optional.<ClinicalDocument>empty(), "document lookup");
                if (doc.isPresent() && "seed".equals(doc.get().origin())) {
                    ClinicalDocument d = doc.get();
                    best = new Citation(d.id(), d.typeLabel(), d.title(), d.date(), snippetOf(d.content()), 0.0);
                }
            }
            if (best != null) out.add(best);
        }
        return out;
    }

    static List<String> usedFactIds(List<Fact> facts, List<Citation> cited, DrugCheckResult drug,
                                    List<ValidationReport.Violation> violations, String intent, String message, String text) {
        Set<String> ids = new LinkedHashSet<>();
        Set<String> citedDocs = new LinkedHashSet<>();
        for (Citation c : cited) citedDocs.add(c.docId());
        // a fact from a cited document counts only if the answer (or question) is actually about it
        String about = (message + " " + text).toLowerCase(Locale.ROOT);
        for (Fact f : facts) {
            if (f.sourceDocId() != null && citedDocs.contains(f.sourceDocId()) && FactTopics.mentioned(f, about)) ids.add(f.id());
        }
        if (drug != null && drug.findings() != null) {
            for (DrugFinding df : drug.findings()) {
                if (df.patientFact() != null && df.patientFact().factId() != null) ids.add(df.patientFact().factId());
            }
        }
        for (ValidationReport.Violation v : violations) if (v.factId() != null) ids.add(v.factId());
        if ("symptom".equals(intent)) {
            String both = Intents.norm(message + " " + text);
            for (Fact f : facts) {
                if (!"surgery".equals(f.kind()) || f.excludes() == null || f.excludes().isEmpty()) continue;
                boolean related = Intents.abdominal(message);
                if (!related) {
                    for (String term : concat(f.excludes(), f.excludeTerms())) {
                        if (!blank(term) && both.contains(term.toLowerCase(Locale.ROOT))) { related = true; break; }
                    }
                }
                if (related) ids.add(f.id());
            }
        }
        return List.copyOf(ids);
    }

    // ------------------------------------------------------------------ helpers

    private static Map<String, Object> meta(String convId, String messageId, String mode, String provider, String model, String intent) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("conversationId", convId);
        m.put("messageId", messageId);
        m.put("mode", mode);
        m.put("provider", provider);
        m.put("model", model);
        m.put("intent", intent);
        return m;
    }

    private GlucoseReading latestGlucose() {
        try {
            GlucoseService g = glucose.get();
            return g == null ? null : g.latest().orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static List<ValidationReport.Violation> violations(ValidationReport r) {
        return r == null || r.violations() == null ? List.of() : r.violations();
    }

    private static ChatAnswer errorAnswer(String messageId, String convId, String mode, String text, long t0) {
        return new ChatAnswer(messageId, convId, mode, text, List.of(), List.of(), null, null, null, "none", "",
                false, elapsed(t0));
    }

    private static <T> T safe(Supplier<T> s, T fallback, String what) {
        try {
            T v = s.get();
            return v == null ? fallback : v;
        } catch (RuntimeException e) {
            log.warn("Chat: {} failed: {}", what, e.toString());
            return fallback;
        }
    }

    private static List<String> concat(List<String> a, List<String> b) {
        List<String> out = new ArrayList<>();
        if (a != null) out.addAll(a);
        if (b != null) out.addAll(b);
        return out;
    }

    private static long elapsed(long t0) {
        return (System.nanoTime() - t0) / 1_000_000;
    }

    static String mkDate(String iso) {
        if (iso == null || iso.length() < 10 || iso.charAt(4) != '-') return nz(iso);
        return iso.substring(8, 10) + "." + iso.substring(5, 7) + "." + iso.substring(0, 4);
    }

    private static String snippetOf(String content) {
        if (content == null) return "";
        String s = content.replaceAll("(?s)^---.*?---", "").replaceAll("[#*_>`]", "").replaceAll("\\s+", " ").strip();
        return s.length() <= 220 ? s : s.substring(0, 220).strip() + "…";
    }

    private static String oneLine(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").strip();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }

    /** Model id for meta: the routed provider's model, or "" for a forced provider / lookup failure. */
    private String modelOf(Route route, String forcedProvider) {
        if (forcedProvider != null) return "";
        return safe(() -> router.modelFor(route), "", "model lookup");
    }
}
