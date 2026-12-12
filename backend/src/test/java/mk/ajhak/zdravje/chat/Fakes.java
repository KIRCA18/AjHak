package mk.ajhak.zdravje.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.LlmResult;
import mk.ajhak.zdravje.ai.ModelRouter;
import mk.ajhak.zdravje.ai.Route;
import mk.ajhak.zdravje.alerts.AlertService;
import mk.ajhak.zdravje.alerts.DefaultAlertService;
import mk.ajhak.zdravje.api.ChatAnswer;
import mk.ajhak.zdravje.api.Citation;
import mk.ajhak.zdravje.api.ClinicalDocument;
import mk.ajhak.zdravje.api.DoctorAlert;
import mk.ajhak.zdravje.api.DocumentSummary;
import mk.ajhak.zdravje.api.DrugCheckResult;
import mk.ajhak.zdravje.api.DrugFinding;
import mk.ajhak.zdravje.api.EmergencyPayload;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.PatientProfile;
import mk.ajhak.zdravje.api.ValidationReport;
import mk.ajhak.zdravje.knowledge.DocumentService;
import mk.ajhak.zdravje.knowledge.DrugCheckService;
import mk.ajhak.zdravje.knowledge.ExclusionValidator;
import mk.ajhak.zdravje.knowledge.PatientRecordService;
import mk.ajhak.zdravje.knowledge.RedFlagDetector;
import mk.ajhak.zdravje.knowledge.Retriever;

/** Hand-written fakes of the contract interfaces. */
final class Fakes {

    record Event(String name, Object data) {}

    static final class RecordingSink implements ChatSink {
        final List<Event> events = new ArrayList<>();
        @Override public synchronized void emit(String event, Object data) { events.add(new Event(event, data)); }
        List<String> names() { return events.stream().map(Event::name).toList(); }
        Object first(String name) { return events.stream().filter(e -> e.name().equals(name)).findFirst().map(Event::data).orElse(null); }
    }

    record Call(String kind, Route route, LlmRequest request) {}

    static class FakeRouter implements ModelRouter {
        final List<Call> calls = new ArrayList<>();
        final List<String> streamAnswers = new ArrayList<>();
        final List<String> completeAnswers = new ArrayList<>();

        @Override public LlmResult complete(Route route, LlmRequest request) {
            calls.add(new Call("complete", route, request));
            String t = completeAnswers.isEmpty() ? "ok" : completeAnswers.remove(0);
            return new LlmResult(t, "fake", "fake-model", 7, false);
        }
        @Override public LlmResult stream(Route route, LlmRequest request, Consumer<String> onToken) {
            calls.add(new Call("stream", route, request));
            String t = streamAnswers.isEmpty() ? "ok" : streamAnswers.remove(0);
            for (String part : t.split("(?<= )")) onToken.accept(part);
            return new LlmResult(t, "fake", "fake-model", 11, false);
        }
        @Override public String providerFor(Route route) { return "fake"; }
    }

    static final List<Fact> FACTS = List.of(
            fact("F1", "diagnosis", "Дијабетес тип 2", "D3", List.of(), List.of()),
            fact("F2", "diagnosis", "Срцева слабост", "D2", List.of(), List.of()),
            fact("F4", "diagnosis", "Хронична бубрежна болест", "D9", List.of(), List.of()),
            fact("F6", "surgery", "Отстранет апендикс (2019)", "D4", List.of("апендицитис"),
                    List.of("апендицитис", "слепо црево", "appendicitis")),
            fact("F9", "therapy", "Еналаприл", "D1", List.of(), List.of()));

    static Fact fact(String id, String kind, String label, String doc, List<String> excludes, List<String> terms) {
        return new Fact(id, kind, label, label, null, null, doc, excludes, terms, null, null, null, null);
    }

    static final class FakeRecords implements PatientRecordService {
        @Override public PatientProfile profile() {
            return new PatientProfile("p-001", "Гордана Петровска", "F", "1973-04-17", 53, "Скопје", 164,
                    new PatientProfile.Doctor("д-р Весна Стојановска", "ПЗУ", "02"), FACTS, List.of(), Map.of(), List.of());
        }
        @Override public List<Fact> facts() { return FACTS; }
        @Override public Optional<Fact> fact(String id) { return FACTS.stream().filter(f -> f.id().equals(id)).findFirst(); }
        @Override public String factSheet() { return "ДИЈАГНОЗИ: Дијабетес тип 2 [D3]; Срцева слабост [D2]"; }
    }

    static final class FakeRetriever implements Retriever {
        List<Citation> results = List.of(
                new Citation("D6", "Лабораториски наод", "Лаб 11/2026", "2026-11-20", "HbA1c 8.1 %", 0.9),
                new Citation("D5", "Лабораториски наод", "Лаб 05/2026", "2026-05-14", "HbA1c 7.4 %", 0.7),
                new Citation("D2", "Специјалистички извештај", "Кардиологија", "2025-03-02", "EF 35%", 0.5));
        int calls;
        @Override public List<Citation> search(String query, int k) { calls++; return results; }
    }

    static final class FakeDrugs implements DrugCheckService {
        @Override public Optional<String> detectMention(String text) {
            return text.toLowerCase().contains("бруфен") ? Optional.of("brufen") : Optional.empty();
        }
        @Override public DrugCheckResult check(String query) {
            DrugFinding f = new DrugFinding("R1", "contraindication", "high", "Може да ја влоши срцевата слабост",
                    "НСАИЛ задржуваат течност.", new DrugFinding.PatientFactRef("F2", "diagnosis", "Срцева слабост", "D2"),
                    "Контраиндикации", "…");
            return new DrugCheckResult(query, new DrugCheckResult.Product("brufen", "Бруфен", "таблети 400 mg",
                    List.of(new DrugCheckResult.Ingredient("ibuprofen", "ибупрофен"))), "avoid", List.of(f),
                    List.of(new DrugCheckResult.Alternative("panadol", "Панадол", "Прашајте фармацевт.")),
                    new DrugCheckResult.Graph(List.of(), List.of()));
        }
        @Override public List<ProductHit> search(String prefix) {
            return List.of(new ProductHit("brufen", "Бруфен", "таблети 400 mg"), new ProductHit("panadol", "Панадол", "таблети 500 mg"));
        }
    }

    static final class FakeRedFlags implements RedFlagDetector {
        boolean fire;
        int calls;
        @Override public Optional<Match> detect(String text) {
            calls++;
            return fire ? Optional.of(new Match("chest_pain", "emergency", "Можен срцев удар",
                    List.of("Веднаш јавете се на 194 или 112.", "Седнете и мирувајте."), "ме стега во градите"))
                    : Optional.empty();
        }
    }

    /** Flags "апендицитис" as violating F6. */
    static final class FakeValidator implements ExclusionValidator {
        @Override public ValidationReport check(String answer) {
            return answer.toLowerCase().contains("апендицитис")
                    ? new ValidationReport("violations", List.of(new ValidationReport.Violation("апендицитис", "F6", "D4")))
                    : ValidationReport.ok();
        }
        @Override public String strip(String answer) {
            StringBuilder sb = new StringBuilder();
            for (String s : answer.split("(?<=\\.)\\s*")) if (!s.toLowerCase().contains("апендицитис")) sb.append(s).append(' ');
            return sb.toString().strip();
        }
        @Override public String correctionPrompt(ValidationReport report) { return "КОРЕКЦИЈА: апендицитис е исклучен."; }
    }

    static final class FakeDocs implements DocumentService {
        @Override public List<DocumentSummary> list() { return List.of(); }
        @Override public Optional<ClinicalDocument> get(String id) {
            if (id.equals("U5")) return Optional.of(new ClinicalDocument("U5", "scan", "Скениран наод", "Скениран документ",
                    "2026-12-12", null, null, "ocr", "Пациент: Марко Николовски\nHbA1c 6.2 %"));
            if (!id.equals("D9")) return Optional.empty();
            return Optional.of(new ClinicalDocument("D9", "specialist", "Специјалистички извештај", "Нефрологија",
                    "2026-09-01", "КЦ", "д-р", "seed", "# Нефролошки извештај\neGFR 52 ml/min."));
        }
        @Override public ClinicalDocument addOcrDocument(String t, String tl, String d, String c) { throw new UnsupportedOperationException(); }
        @Override public void resetUploads() {}
    }

    /** ConversationStore in a map: survives a new ChatOrchestrator, like Postgres survives a restart. */
    static final class MapConversationStore implements ConversationStore {
        final java.util.Map<String, List<Turn>> turns = new java.util.LinkedHashMap<>();
        @Override public List<Turn> recent(String id, int max) {
            List<Turn> t = turns.getOrDefault(id, List.of());
            return List.copyOf(t.subList(Math.max(0, t.size() - max), t.size()));
        }
        @Override public void append(String id, String q, String text, ChatAnswer a) {
            turns.computeIfAbsent(id, k -> new ArrayList<>()).add(new Turn(q, text, a, "2026-12-12T20:00:00+01:00"));
        }
        @Override public List<Summary> list(int limit) { return List.of(); }
        @Override public Optional<Conversation> get(String id) { return Optional.empty(); }
        @Override public boolean delete(String id) { return turns.remove(id) != null; }
        @Override public void clear() { turns.clear(); }
    }

    static final class FakeAlerts implements AlertService {
        int emergencies;
        @Override public EmergencyPayload raiseEmergency(String ruleId, String severity, String title, List<String> guidance,
                                                         String triggeredBy, String matchedText) {
            emergencies++;
            return new EmergencyPayload("a-test", ruleId, severity, title, guidance, DefaultAlertService.CALL_NUMBERS,
                    true, "д-р Весна Стојановска", triggeredBy, matchedText, "2026-12-11T10:15:00+01:00");
        }
        @Override public DoctorAlert raise(String p, String k, String t, String s, String tb, String m, String b) { return null; }
        @Override public List<DoctorAlert> list() { return List.of(); }
        @Override public DoctorAlert acknowledge(String id) { return null; }
        @Override public void reset() {}
    }

    private Fakes() {}
}
