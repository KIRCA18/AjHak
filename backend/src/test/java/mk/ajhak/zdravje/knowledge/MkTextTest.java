package mk.ajhak.zdravje.knowledge;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MkTextTest {

    @Test
    void transliteratesMacedonianLatin() {
        assertThat(MkText.normalize("brufen")).isEqualTo("бруфен");
        assertThat(MkText.normalize("Bруфен")).isEqualTo("бруфен"); // Latin B + Cyrillic
        assertThat(MkText.normalize("Brufen 400!")).isEqualTo("бруфен 400");
        assertThat(MkText.translit("gjorgji kjerka dzvezda dzhamija")).isEqualTo("ѓорѓи ќерка ѕвезда џамија");
        assertThat(MkText.translit("ljubov njiva chaj shuma zhaba")).isEqualTo("љубов њива чај шума жаба");
        assertThat(MkText.translit("čaj šuma žaba džamija")).isEqualTo("чај шума жаба џамија");
        assertThat(MkText.translit("slepo crevo")).isEqualTo("слепо црево");
        assertThat(MkText.normalize("caffetin")).isEqualTo("кафетин");
        assertThat(MkText.normalize("amoxicillin")).isEqualTo("амоксицилин");
        assertThat(MkText.normalize("appendicitis")).isEqualTo("апендицитис");
    }

    @Test
    void stemsInflectedFormsToSharedPrefix() {
        assertThat(MkText.stem("бруфенот")).isEqualTo(MkText.stem("бруфен"));
        assertThat(MkText.stem("градите")).isEqualTo(MkText.stem("гради"));
        assertThat(MkText.stem("болка")).isEqualTo(MkText.stem("болки"));
        assertThat(MkText.stem("болката")).isEqualTo(MkText.stem("болка"));
        assertThat(MkText.stem("притисокот")).isEqualTo(MkText.stem("притисок"));
        assertThat(MkText.stem("цревото")).isEqualTo(MkText.stem("црево"));
        assertThat(MkText.stem("наодите")).isEqualTo("наод");
        assertThat(MkText.stem("400")).isEqualTo("400");
        for (String w : List.of("бруфенот", "градите", "притисокот", "апендицитис", "резултатите")) {
            assertThat(w).startsWith(MkText.stem(w)); // always a prefix → safe for tsquery prefix search
        }
    }

    @Test
    void tokenMatchToleratesInflection() {
        assertThat(MkText.tokenMatches("бруфенот", "бруфен")).isTrue();
        assertThat(MkText.tokenMatches("слепото", "слепо")).isTrue();
        assertThat(MkText.tokenMatches("апендектомија", "апендикс")).isFalse();
        assertThat(MkText.tokenMatches("амоксиклав", "амоксицилин")).isFalse();
        assertThat(MkText.tokenMatches("400", "40")).isFalse();
        assertThat(MkText.findPhrase(MkText.tokens("ме боли слепото црево"), MkText.tokens("слепо црево"))).isEqualTo(2);
    }

    @Test
    void foldRemovesCyrillicDiacriticsOneToOne() {
        assertThat(MkText.fold("не можам да дишам")).isEqualTo("не мозам да дисам");
        assertThat(MkText.fold("шеќер ѓубре џеб ѕвезда љубов њива чаша")).isEqualTo("секер губре зеб звезда лубов нива цаса");
        assertThat(MkText.fold(MkText.translit("ne mozam da disam"))).isEqualTo(MkText.fold("не можам да дишам"));
        assertThat(MkText.fold(MkText.translit("povrakjav krv"))).isEqualTo(MkText.fold("повраќав крв"));
        String s = MkText.translit("Šećer 2,8 mmol/L");
        assertThat(MkText.fold(s)).hasSameSizeAs(s);
    }
}
