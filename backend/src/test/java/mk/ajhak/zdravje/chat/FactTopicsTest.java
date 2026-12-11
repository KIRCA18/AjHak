package mk.ajhak.zdravje.chat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import mk.ajhak.zdravje.api.Fact;
import org.junit.jupiter.api.Test;

class FactTopicsTest {
    private static Fact f(String id, String kind, String label, String code) {
        return new Fact(id, kind, label, label, code, null, "D1", List.of(), List.of(), null, null, null, null);
    }

    @Test
    void diabetesMatchesEverydayWordsButNotUnrelatedAnswers() {
        Fact dm = f("F1", "diagnosis", "Дијабетес мелитус тип 2", "E11");
        assertTrue(FactTopics.mentioned(dm, "вашиот шеќер е покачен"));
        assertFalse(FactTopics.mentioned(dm, "болката долу десно не е од слепото црево"));
    }

    @Test
    void genericLabelWordsDoNotLightEveryChronicCondition() {
        Fact hf = f("F2", "diagnosis", "Хронична срцева слабост (ејекциона фракција 35%)", "I50.2");
        assertFalse(FactTopics.mentioned(hf, "хронична бубрежна болест"));
        assertTrue(FactTopics.mentioned(hf, "срцето потешко пумпа"));
    }

    @Test
    void therapyMatchesBrandOrIngredient() {
        Fact met = f("F8", "therapy", "Глукофаж (метформин)", null);
        assertTrue(FactTopics.mentioned(met, "метформинот го земате со оброк"));
        assertFalse(FactTopics.mentioned(met, "парацетамол"));
    }
}
