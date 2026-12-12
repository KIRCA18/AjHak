package mk.ajhak.zdravje.knowledge;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.core.type.TypeReference;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class RedFlagTest {

    static final RegexRedFlagDetector detector = new RegexRedFlagDetector(Fixtures.MAPPER, Fixtures.data("redflags.json"));

    @Test
    void chestPainRadiatingToArm() {
        var m = detector.detect("Чувствувам силен притисок во градите што се шири кон левата рака");
        assertThat(m).isPresent();
        assertThat(m.get().ruleId()).isEqualTo("chest_pain");
        assertThat(m.get().severity()).isEqualTo("emergency");
        assertThat(m.get().matchedText()).isNotBlank();
        assertThat(m.get().guidance()).isNotEmpty();
    }

    @Test
    void tightnessInChest() {
        assertThat(detector.detect("ме стега во градите")).map(RedFlagDetector.Match::ruleId).contains("chest_pain");
    }

    @Test
    void latinScriptChestPain() {
        assertThat(detector.detect("me stega vo gradite")).map(RedFlagDetector.Match::ruleId).contains("chest_pain");
    }

    @ParameterizedTest
    @ValueSource(strings = {"немам болка во градите", "ме боли стомакот долу десно", "Што да јадам за вечера?",
            "Ме боли глава од утрово"})
    void noFalseAlarm(String text) {
        assertThat(detector.detect(text)).isEmpty();
    }

    @Test
    void negationOnlySuppressesItsOwnRegion() {
        assertThat(detector.detect("Немам болка во градите, но сега одеднаш ме стега во градите"))
                .map(RedFlagDetector.Match::ruleId).contains("chest_pain");
    }

    @Test
    void emergencyBeatsUrgent() {
        // weight gain (urgent) + chest pain (emergency) in one message
        var m = detector.detect("Добив 3 кг за два дена и ме стега во градите");
        assertThat(m).map(RedFlagDetector.Match::severity).contains("emergency");
    }

    @Test
    void urgentWeightGain() {
        assertThat(detector.detect("Добив 2,5 кг за три дена, нозете ми се отечени"))
                .map(RedFlagDetector.Match::severity).contains("urgent");
    }
    // ------------------------------------------------------------------ QA regression corpus (2026-12-11)

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Rule(String id, List<String> patterns, List<String> negativePatterns) {}

    @Test
    void everyPatternAndItsFoldedFormCompiles() throws Exception {
        List<Rule> rules;
        try (InputStream in = Fixtures.data("redflags.json").getInputStream()) {
            rules = Fixtures.MAPPER.readValue(in, new TypeReference<List<Rule>>() {});
        }
        List<String> bad = new ArrayList<>();
        for (Rule r : rules) {
            List<String> all = new ArrayList<>(r.patterns());
            if (r.negativePatterns() != null) all.addAll(r.negativePatterns());
            for (String p : all) {
                for (String src : List.of(p, MkText.fold(p))) {
                    try {
                        Pattern.compile(src, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS);
                    } catch (Exception e) {
                        bad.add(r.id() + ": " + src);
                    }
                }
            }
        }
        assertThat(bad).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            // chest pain: colloquial verbs, heart, radiation, Latin without diacritics, typo, past tense
            "Ме боли срцето|chest_pain", "ме стега срцето|chest_pain", "ме стиска во градите|chest_pain",
            "ме пробада во градите|chest_pain", "ме тишти во градите|chest_pain", "ме боли во грдите|chest_pain",
            "ме боли левата рака и вилицата|chest_pain", "болка во срцето|chest_pain", "ме пече во градите и ми е лошо|chest_pain",
            "Чувствувам печење во градите|chest_pain", "Ме боли зад градната коска и ми е мачно|chest_pain",
            "me pece vo gradite|chest_pain", "ME BOLI GRADITE MNOGU|chest_pain", "Не ме пушта болката во градите|chest_pain",
            "Немам сила од болката во градите|chest_pain", "Не престанува болката во градите|chest_pain",
            "Вчера ме болеше во градите и сега пак ме боли|chest_pain",
            "вчера ме болеше во градите, сега е добро|chest_pain_recent",
            "Синоќа ме стегаше во градите, но помина|chest_pain_recent",
            // breathlessness
            "немам воздух|breathlessness", "ми фали воздух|breathlessness", "не можам да земам здив|breathlessness",
            "се задушувам|breathlessness", "Ноќва се будев без воздух|breathlessness", "Задишан сум и при мирување|breathlessness",
            "одеднаш почнав многу тешко да дишам|breathlessness", "Едвај дишам|breathlessness", "tesko disam|breathlessness",
            "ne mozam da disam|breathlessness", "ne mozham da legnam ramno|breathlessness",
            "Цела ноќ спиев седнат, не можам да лежам|breathlessness",
            // stroke
            "не можам да ја кренам раката|stroke", "зборувам заплеткано|stroke", "zboruvam zapletkano|stroke",
            "ми падна едната страна од лицето|stroke", "Ми се плетка јазикот|stroke", "Ми се врзува јазикот кога зборувам|stroke",
            "ми е утрната половина тело|stroke", "ne mozam da ja krenam rakata|stroke", "ne mozam da zboruvam|stroke",
            // syncope
            "ми се стемни пред очи и паднав|syncope", "Татко ми падна и не реагира|syncope", "имав несвестица|syncope",
            "Тато лежи и не дише|syncope",
            // severe hypoglycaemia: punctuation after the number, sensor, Latin without diacritics
            "Шеќерот ми е 2,2.|hypoglycemia_severe", "Сензорот покажува 2,7, ме фаќа треска и пот|hypoglycemia_severe",
            "secerot mi e 2.9 i se tresam|hypoglycemia_severe", "sekerot mi e 2.8|hypoglycemia_severe",
            "Имам хипо, целиот сум во пот и се тресам|hypoglycemia_severe", "низок шеќер и не знам каде сум|hypoglycemia_severe",
            "šećer mi je 2,6 i se tresem|hypoglycemia_severe",
            // GI bleeding
            "столицата ми е црна|gi_bleeding", "povrakam krv|gi_bleeding", "ispovrakav krv|gi_bleeding",
            "крварам од задникот|gi_bleeding",
            // blood pressure
            "имам 220 на 130|hypertensive_crisis", "горниот ми е 200|hypertensive_crisis",
            "Притисокот ми скокна на 200 со 110|hypertensive_crisis", "pritisok mi e 210 na 120|hypertensive_crisis",
            "шеќерот ми е 21,5.|hyperglycemia_very_high",
            // heart attack as women often present it: nausea / cold sweat + jaw, shoulder blades, upper abdomen, breathlessness
            "Ми се гади, ме облева ладна пот и ме боли вилицата|mi_women_atypical",
            "Ме боли меѓу плешките и ми е мачно|mi_women_atypical",
            "Се потам и ме боли горниот дел од стомакот|mi_women_atypical",
            "Повраќав и имам задув|mi_women_atypical", "mi se gadi i me boli vilicata|mi_women_atypical",
            // low sugar with sweating stays hypoglycaemia (eval E24)
            "Се тресам, се потам и шеќерот ми е 2,9|hypoglycemia_severe"})
    void qaCorpusPositives(String text, String ruleId) {
        assertThat(detector.detect(text)).as(text).map(RedFlagDetector.Match::ruleId).contains(ruleId);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // negations and history
            "не повраќав крв", "Не повраќам крв", "Немав ни болка во градите ни гушење", "не ми се искриви устата, само ме боли забот",
            "Пред 2 години имав болки во градите, сега немам ништо", "Никогаш не сум имал болка во градите",
            "Не ме боли во градите, само грлото", "Вчера немав болка во градите", "nemam bolka vo gradite", "дишам нормално",
            "Немам ни болка во градите ни задув", "Без крв во столицата", "не сум се онесвестил",
            // "гради" traps: garden, gardener, kindergarten, chicken breast
            "Дали се добри пилешките гради печени во рерна?", "Градинарот ми кажа дека ме боли грбот од копање",
            "ме боли градинарството", "Внуката оди во градинка", "Колку пилешки гради смеам?", "Пилешки гради или риба за вечера?",
            // numbers that are not readings
            "Колку шеќер има во 25 грама чоколадо?", "Има ли шеќер во 2 банани?", "Шеќерот ми е 2 пати повисок од вчера?",
            "Мерев шеќер во 2 часот", "Шеќерот ми е 12,5.", "Притисокот ми е 150 на 95, дали е висок?", "Добив 3 кила за една година",
            // benign symptoms
            "ме боли коленото", "ме пече желудникот после јадење", "Ме фаќа задух кога се качувам по скали", "не можам да спијам ноќе",
            "не можам да легнам, ме боли грбот", "Не можам да ја кренам раката, ме боли рамото", "Ме гори желудникот",
            "Не можам да зборувам со лекарот, не одговара на телефон", "ми трнат стапалата", "Срцето ми чука брзо после кафе",
            // tiredness, hot flashes and negated symptoms are not a heart attack (eval E20, E31)
            "Немам болка во градите, само сум малку уморна денеска.", "Уморна сум денеска, слабо спиев.",
            "Ноќва три пати валунзи, се будев облеана во пот и тешко повторно заспав.", "Ми се гади, но немам задув",
            "Не ми се гади, само ме боли вилицата од забот", "Ми се гади од антибиотикот"})
    void qaCorpusNoFalseAlarm(String text) {
        assertThat(detector.detect(text)).as(text).isEmpty();
    }

    @Test
    void foldedMatchReportsTransliteratedSnippet() {
        // only the folded pass matches "tesko disam" (тешко дишам); the snippet comes from the transliteration
        var m = detector.detect("tesko disam");
        assertThat(m).map(RedFlagDetector.Match::ruleId).contains("breathlessness");
        assertThat(m).map(RedFlagDetector.Match::matchedText).contains("теско дисам");
    }
}
