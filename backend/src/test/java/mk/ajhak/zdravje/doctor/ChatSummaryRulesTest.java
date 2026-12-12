package mk.ajhak.zdravje.doctor;

import mk.ajhak.zdravje.api.ChatSummary;
import mk.ajhak.zdravje.api.PatientQuestion;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ChatSummaryRulesTest {
    static PatientQuestion q(String id, String topic, String text, boolean emergency) {
        return new PatientQuestion(id, "2026-12-10T10:00:00+01:00", topic, text, emergency);
    }

    @Test
    void groupsByTopicWithDrugMentionsAndNeverQuotes() {
        List<PatientQuestion> qs = List.of(
                q("1", "drug", "Смеам ли Бруфен со мојата терапија?", false),
                q("2", "drug", "Може ли Кафетин за главоболка?", false),
                q("3", "symptom", "Ме стега во градите", true),
                q("4", "weird", "Кога е прегледот?", false));
        List<ChatSummary.Point> points = ChatSummaryRules.points(qs,
                t -> t.contains("Бруфен") ? "Brufen" : t.contains("Кафетин") ? "Caffetin" : null);

        assertEquals(List.of("symptom", "drug", "general"), points.stream().map(ChatSummary.Point::topic).toList());
        ChatSummary.Point drug = points.get(1);
        assertEquals(2, drug.count());
        assertEquals(List.of("Brufen", "Caffetin"), drug.mentions());
        assertTrue(drug.summary().contains("други лекови"), drug.summary());
        assertTrue(points.get(0).summary().contains("протоколот за итни состојби"));
        for (ChatSummary.Point p : points) {
            for (PatientQuestion x : qs) assertFalse(p.summary().contains(x.text()), p.summary());
        }
        assertEquals("Илија Трајковски постави 4 прашања на 3 теми, најмногу „лекови“ (2).", ChatSummaryRules.overview("Илија Трајковски", 4, points));
    }

    @Test
    void tiedTopicsAreListedWithoutAWinner() {
        List<ChatSummary.Point> points = ChatSummaryRules.points(List.of(q("1", "drug", "а", false), q("2", "lifestyle", "б", false)), t -> null);
        assertEquals("Пациентот постави 2 прашања на 2 теми: лекови, исхрана и навики.", ChatSummaryRules.overview(null, 2, points));
    }

    @Test
    void noQuestions() {
        assertEquals(List.of(), ChatSummaryRules.points(List.of(), t -> null));
        assertEquals("Марија Стојанова не постави ниту едно прашање до асистентот во овој период.", ChatSummaryRules.overview("Марија Стојанова", 0, List.of()));
    }

    @Test
    void rejectsOutputThatSlipsOutOfMacedonian() {
        Set<String> meds = Set.of("Варфарин", "Aspirin");
        assertTrue(ChatSummaryRules.foreign("Илија Трајковски esta на Варфарин и се грижи за модринки.", meds));
        assertTrue(ChatSummaryRules.foreign("Прашуваше за 药物 и терапијата.", meds));
        assertFalse(ChatSummaryRules.foreign("Илија Трајковски е на Варфарин, прашуваше за INR и HbA1c.", meds));
        assertFalse(ChatSummaryRules.foreign("Прашуваше дали смее Aspirin со терапијата.", meds));
    }
}
