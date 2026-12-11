package mk.ajhak.zdravje.ai.llm;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ThinkTagFilterTest {
    private static String run(List<String> chunks) {
        ThinkTagFilter f = new ThinkTagFilter();
        StringBuilder sb = new StringBuilder();
        for (String c : chunks) sb.append(f.feed(c));
        sb.append(f.finish());
        return sb.toString();
    }

    @Test
    void stripsBlockInOneChunk() {
        assertEquals("Здраво", run(List.of("<think>размислувам</think>\n\nЗдраво")));
    }

    @Test
    void stripsTagsSplitAcrossChunks() {
        assertEquals("Одговор е ова.", run(List.of("<th", "ink>скриено", " и уште</thi", "nk>\n", "Одговор", " е ова.")));
    }

    @Test
    void holdsPartialTagButReleasesNonTags() {
        ThinkTagFilter f = new ThinkTagFilter();
        assertEquals("a ", f.feed("a <"));
        assertEquals("<b>", f.feed("b>"));
        assertEquals("", f.finish());
    }

    @Test
    void unclosedThinkIsDropped() {
        assertEquals("Пред", run(List.of("Пред<think>никогаш не завршува")));
    }

    @Test
    void textWithoutTagsPassesThroughAndEveryCharIsEmittedOnce() {
        String s = "Обичен текст со < и > знаци.";
        List<String> chunks = s.chars().mapToObj(c -> String.valueOf((char) c)).toList();
        assertEquals(s, run(chunks));
    }

    @Test
    void staticStripHandlesOrphanClose() {
        assertEquals("Финален", ThinkTagFilter.strip("размислување без отворање</think>\nФинален"));
        assertEquals("A B", ThinkTagFilter.strip("A <think>x</think>B"));
    }
}
