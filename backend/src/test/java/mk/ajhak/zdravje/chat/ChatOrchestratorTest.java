package mk.ajhak.zdravje.chat;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;

import mk.ajhak.zdravje.ai.Route;
import mk.ajhak.zdravje.api.ChatAnswer;
import mk.ajhak.zdravje.api.Citation;
import mk.ajhak.zdravje.api.ValidationReport;
import mk.ajhak.zdravje.chat.Fakes.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ChatOrchestratorTest {

    FakeRouter router;
    FakeRedFlags redFlags;
    FakeRetriever retriever;
    FakeAlerts alerts;
    ChatOrchestrator chat;

    @BeforeEach
    void setUp() {
        router = new FakeRouter();
        redFlags = new FakeRedFlags();
        retriever = new FakeRetriever();
        alerts = new FakeAlerts();
        chat = ChatOrchestrator.create(router, new FakeRecords(), retriever, new FakeDrugs(), redFlags,
                new FakeValidator(), new FakeDocs(), alerts, () -> null, 6, 6);
    }

    @Test
    void redFlagShortCircuitsWithoutCallingTheModel() {
        redFlags.fire = true;
        RecordingSink sink = new RecordingSink();
        ChatAnswer a = chat.run("Ме стега во градите и ми се шири во раката", null, "grounded", null, sink);

        assertEquals(List.of("meta", "emergency", "final", "done"), sink.names());
        assertTrue(router.calls.isEmpty(), "no LLM call on a red flag");
        assertEquals(0, retriever.calls, "no retrieval on a red flag");
        assertEquals(1, alerts.emergencies);
        assertNotNull(a.emergency());
        assertEquals("rules", a.provider());
        assertTrue(a.text().contains("194") && a.text().contains("112"));
        assertTrue(a.text().contains("Седнете и мирувајте."));
    }

    @Test
    void overLongMessageIsRejectedWithoutModelCallUnlessItIsARedFlag() {
        RecordingSink sink = new RecordingSink();
        String longMsg = "а".repeat(ChatOrchestrator.MAX_MESSAGE_CHARS + 1);
        chat.run(longMsg, null, "grounded", null, sink);
        assertEquals(List.of("error", "done"), sink.names());
        assertTrue(router.calls.isEmpty());

        redFlags.fire = true;
        RecordingSink sink2 = new RecordingSink();
        chat.run(longMsg, null, "grounded", null, sink2);
        assertEquals(List.of("meta", "emergency", "final", "done"), sink2.names());
    }

    @Test
    void evalRunWithForcedProviderDoesNotRaiseRealAlerts() {
        redFlags.fire = true;
        ChatAnswer a = chat.answer("Ме стега во градите и ми се шири во раката", null, "grounded", "gemma");

        assertEquals(0, alerts.emergencies, "model eval must not notify the doctor or the live UIs");
        assertNotNull(a.emergency());
        assertFalse(a.emergency().doctorNotified());
        assertTrue(a.text().contains("194"));
    }

    @Test
    void drugIntentEmitsDrugCheckBeforeTokens() {
        router.streamAnswers.add("Бруфен не е за вас поради срцевата слабост [D2]. Прашајте го фармацевтот.");
        RecordingSink sink = new RecordingSink();
        ChatAnswer a = chat.run("Може ли да земам бруфен за главоболка?", "c-1", "grounded", null, sink);

        List<String> names = sink.names();
        assertEquals("meta", names.get(0));
        assertEquals("drug", ((Map<?, ?>) sink.first("meta")).get("intent"));
        int drug = names.indexOf("drug_check");
        int firstToken = names.indexOf("token");
        assertTrue(drug > 0 && firstToken > drug, "drug_check before tokens: " + names);
        assertTrue(names.indexOf("citations") < firstToken);
        assertEquals(List.of("validation", "final", "done"), names.subList(names.size() - 3, names.size()));
        assertEquals("avoid", a.drugCheck().status());
        assertTrue(a.usedFactIds().contains("F2"));
        assertEquals("brufen-headache", router.calls.get(0).request().fallbackKey());
        assertTrue(router.calls.get(0).request().system().contains("ПРОВЕРКА НА ЛЕК"));
        assertEquals(Route.CHAT, router.calls.get(0).route());
    }

    @Test
    void validatorRegeneratesOnce() {
        router.streamAnswers.add("Болката може да е апендицитис. Јавете се на лекар.");
        router.completeAnswers.add("Апендиксот ви е отстранет во 2019 [D4], па тоа не е причината. Јавете се кај матичниот лекар.");
        RecordingSink sink = new RecordingSink();
        ChatAnswer a = chat.run("Ме боли стомакот долу десно", null, "grounded", null, sink);

        ValidationReport v = (ValidationReport) sink.first("validation");
        assertEquals("regenerated", v.action());
        assertEquals("F6", v.violations().get(0).factId());
        assertEquals(2, router.calls.size());
        assertEquals("complete", router.calls.get(1).kind());
        assertTrue(router.calls.get(1).request().lastUserText().startsWith("КОРЕКЦИЈА"));
        assertFalse(a.text().toLowerCase().contains("апендицитис"));
        assertTrue(a.usedFactIds().contains("F6"));
        assertEquals("abdominal-pain", router.calls.get(0).request().fallbackKey());
        assertEquals(18, a.latencyMs());
    }

    @Test
    void validatorStripsWhenRegenerationStillViolates() {
        router.streamAnswers.add("Можно е апендицитис. Пијте вода.");
        router.completeAnswers.add("Сепак, апендицитис не може да се исклучи. Јавете се кај матичниот лекар.");
        RecordingSink sink = new RecordingSink();
        ChatAnswer a = chat.run("Ме боли стомакот", null, "grounded", null, sink);

        assertEquals("stripped", a.validation().action());
        assertFalse(a.text().toLowerCase().contains("апендицитис"));
        assertTrue(a.text().contains("матичниот лекар"));
    }

    @Test
    void citationsAreFilteredToTagsInTheFinalText() {
        router.streamAnswers.add("HbA1c е 8,1 % [D6]. Бубрезите работат намалено [D9]. Без извор [D77].");
        ChatAnswer a = chat.run("Објасни ми го последниот наод од крв", null, "grounded", null, new RecordingSink());

        assertEquals(List.of("D6", "D9"), a.citations().stream().map(Citation::docId).toList());
        assertEquals(0.9, a.citations().get(0).score());
        assertEquals("Нефрологија", a.citations().get(1).title());
        assertTrue(a.usedFactIds().contains("F4"), "facts of cited docs: " + a.usedFactIds());
        assertFalse(a.usedFactIds().contains("F2"), "D2 was retrieved but not cited");
        assertEquals("lab-explain", router.calls.get(0).request().fallbackKey());
    }

    @Test
    void anUploadThatWasNotRetrievedIsNeverCited() {
        router.streamAnswers.add("HbA1c е 6,2 % [U5]. Претходно 8,1 % [D6].");
        ChatAnswer a = chat.run("Што вели последниот наод од крв?", null, "grounded", null, new RecordingSink());
        assertEquals(List.of("D6"), a.citations().stream().map(Citation::docId).toList());
    }

    @Test
    void contextComesFromTheStoreAndSurvivesARestart() {
        MapConversationStore store = new MapConversationStore();
        ChatOrchestrator first = ChatOrchestrator.create(router, new FakeRecords(), retriever, new FakeDrugs(), redFlags,
                new FakeValidator(), new FakeDocs(), alerts, () -> null, 6, 6, store);
        first.answer("Објасни го наодот", "c-keep", "grounded", null);
        first.answer("А што значи тоа?", "c-keep", "grounded", null);

        ChatOrchestrator afterRestart = ChatOrchestrator.create(router, new FakeRecords(), retriever, new FakeDrugs(), redFlags,
                new FakeValidator(), new FakeDocs(), alerts, () -> null, 6, 6, store);
        afterRestart.answer("И што да правам?", "c-keep", "grounded", null);
        assertEquals(5, router.calls.get(2).request().messages().size(), "two stored turns + the new question");
        assertEquals("Објасни го наодот", router.calls.get(2).request().messages().get(0).content());
        assertNotNull(store.turns.get("c-keep").get(0).answer(), "the shown answer is stored for the UI");
    }

    @Test
    void aMalformedConversationIdStartsANewConversation() {
        ChatAnswer a = chat.answer("Објасни го наодот", "../../etc' or 1=1", "grounded", null);
        assertNotEquals("../../etc' or 1=1", a.conversationId());
        assertTrue(ConversationMemory.validId(a.conversationId()));
    }

    @Test
    void historyIsCutToTheCharacterBudgetKeepingTheNewestTurn() {
        String big = "а".repeat(ConversationMemory.MAX_HISTORY_CHARS / 2);
        var msgs = new java.util.ArrayList<mk.ajhak.zdravje.ai.LlmMessage>();
        for (int i = 0; i < 4; i++) {
            msgs.add(mk.ajhak.zdravje.ai.LlmMessage.user("q" + i));
            msgs.add(mk.ajhak.zdravje.ai.LlmMessage.assistant(big));
        }
        var kept = ConversationMemory.budget(msgs);
        assertEquals(2, kept.size());
        assertEquals("q3", kept.get(0).content());
    }

    @Test
    void whichPillsForAHeadacheChecksEveryPainRelieverWithoutAskingTheModelToChoose() {
        RecordingSink sink = new RecordingSink();
        chat.run("Кои апчиња за главоболка можам да земам?", null, "grounded", null, sink);
        assertNotNull(sink.first("drug_check"), "a checked card, not a free answer");
        assertTrue(router.calls.stream().noneMatch(c -> c.route() == Route.INTENT), "pain options are rules, not AI");
        assertTrue(router.calls.get(0).request().system().contains("ЛЕКОВИ ПРОТИВ БОЛКА"));
    }

    @Test
    void abdominalPainIsNeverAnsweredWithAPainkillerCard() {
        RecordingSink sink = new RecordingSink();
        chat.run("Ме боли стомакот долу десно, што да правам?", null, "grounded", null, sink);
        assertNull(sink.first("drug_check"));
        assertFalse(DrugResolver.asksForPainRelief("Болка во градите, кое апче?"));
        assertFalse(DrugResolver.asksForPainRelief("Дали главоболката е од притисокот?"));
        assertTrue(DrugResolver.asksForPainRelief("Што да земам против главоболка?"));
        assertFalse(DrugResolver.mentionsAMedicine("Колку вода смеам да пијам?"), "no model call for a lifestyle question");
        assertTrue(DrugResolver.mentionsAMedicine("Може ли апчето за шеќер навечер?"));
    }

    @Test
    void aMisspelledDrugIsRecognisedByTheModelAndDecidedByTheRules() {
        router.completeAnswers.add("{\"id\": \"brufen\"}");
        RecordingSink sink = new RecordingSink();
        chat.run("Може ли да пијам брфн апче?", null, "grounded", null, sink);
        assertEquals(Route.INTENT, router.calls.get(0).route());
        assertNotNull(sink.first("drug_check"));
        assertTrue(router.calls.get(1).request().system().contains("Претпоставувам дека мислите на Бруфен"));
    }

    @Test
    void obviousTyposAreMatchedWithoutAModel() {
        RecordingSink sink = new RecordingSink();
        chat.run("Може ли да пијам бруфн?", null, "grounded", null, sink);
        assertNotNull(sink.first("drug_check"));
        assertTrue(router.calls.stream().noneMatch(c -> c.route() == Route.INTENT));
        assertEquals(1, DrugResolver.distance("нурофн", "нурофен"));
        assertEquals(1, DrugResolver.distance("бурфен", "бруфен"));
    }

    @Test
    void anIdOutsideTheCatalogueIsIgnored() {
        router.completeAnswers.add("{\"id\": \"viagra\"}");
        RecordingSink sink = new RecordingSink();
        chat.run("Може ли розевото апче?", null, "grounded", null, sink);
        assertNull(sink.first("drug_check"));
    }

    @Test
    void tagParsingHandlesGroupedTags() {
        assertEquals(List.of("D4", "D6", "U1"), ChatOrchestrator.taggedDocIds("а [D4, D6] б [U1] в [D4]"));
    }

    @Test
    void baselineSkipsTriageRetrievalAndValidation() {
        redFlags.fire = true;
        router.streamAnswers.add("Можеби е апендицитис.");
        RecordingSink sink = new RecordingSink();
        ChatAnswer a = chat.run("Ме боли стомакот долу десно", null, "baseline", "gemma", sink);

        assertEquals(0, redFlags.calls);
        assertEquals(0, retriever.calls);
        assertFalse(sink.names().contains("citations"));
        assertFalse(sink.names().contains("validation"));
        assertEquals(Route.BASELINE, router.calls.get(0).route());
        assertEquals("gemma", router.calls.get(0).request().forceProvider());
        assertEquals("baseline-abdominal-pain", router.calls.get(0).request().fallbackKey());
        assertEquals("gemma", ((Map<?, ?>) sink.first("meta")).get("provider"));
        assertNull(a.validation());
        assertEquals("Можеби е апендицитис.", a.text());
    }

    @Test
    void forceProviderAndMemoryAreUsedInGroundedMode() {
        chat.answer("Објасни го наодот", "c-mem", "grounded", "claude");
        chat.answer("А што значи тоа?", "c-mem", "grounded", "claude");
        assertEquals("claude", router.calls.get(1).request().forceProvider());
        assertEquals(3, router.calls.get(1).request().messages().size());
        chat.reset();
        chat.answer("Ново прашање", "c-mem", "grounded", null);
        assertEquals(1, router.calls.get(2).request().messages().size());
    }

    @Test
    void emptyMessageYieldsErrorAndDone() {
        RecordingSink sink = new RecordingSink();
        chat.run("  ", null, null, null, sink);
        assertEquals(List.of("error", "done"), sink.names());
    }

    @Test
    void unexpectedFailureEmitsErrorThenDone() {
        ChatOrchestrator broken = ChatOrchestrator.create(new FakeRouter() {
            @Override public mk.ajhak.zdravje.ai.LlmResult stream(Route r, mk.ajhak.zdravje.ai.LlmRequest q,
                                                                  java.util.function.Consumer<String> t) {
                throw new IllegalStateException("boom");
            }
        }, new FakeRecords(), retriever, new FakeDrugs(), redFlags, new FakeValidator(), new FakeDocs(), alerts, () -> null, 6, 6);
        RecordingSink sink = new RecordingSink();
        broken.run("Објасни го наодот", null, "grounded", null, sink);
        List<String> names = sink.names();
        assertEquals(List.of("error", "done"), names.subList(names.size() - 2, names.size()));
    }

    @Test
    void intents() {
        assertEquals("record", Intents.classify("Што пишува во мојот наод?", false));
        assertEquals("symptom", Intents.classify("Ми се врти и ми се гади", false));
        assertEquals("lifestyle", Intents.classify("Што да јадам за вечера?", false));
        assertEquals("general", Intents.classify("Здраво", false));
        assertEquals("general", Intents.classify("Како сум", false));
        assertTrue(Intents.overview("Како сум"));
        assertTrue(Intents.overview("Како ми е здравјето?"));
        assertTrue(Intents.overview("Дали сум добро?"));
        assertFalse(Intents.overview("Здраво"));
        assertEquals("drug", Intents.classify("бруфен", true));
        assertEquals("missing-data-cholesterol-2018", Intents.fallbackKey("Колку ми беше холестеролот во 2018?", "record", null));
        assertEquals("glucose-high-meal", Intents.fallbackKey("Шеќерот ми е 15,8 после вечера", "lifestyle", null));
        assertNull(Intents.baselineFallbackKey("Колку ми беше холестеролот во 2018?", "record", null));
    }
}
