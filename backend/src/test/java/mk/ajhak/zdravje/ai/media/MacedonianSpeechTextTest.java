package mk.ajhak.zdravje.ai.media;

import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MacedonianSpeechTextTest {
    private static String say(String s) { return MacedonianSpeechText.normalize(s); }

    @Test
    void cardinals() {
        assertEquals("сто деведесет и четири", MacedonianSpeechText.cardinal(194, MacedonianSpeechText.Gender.M));
        assertEquals("две илјади дваесет и шест", MacedonianSpeechText.cardinal(2026, MacedonianSpeechText.Gender.M));
        assertEquals("две илјади и тринаесет", MacedonianSpeechText.cardinal(2013, MacedonianSpeechText.Gender.M));
        assertEquals("илјада и двесте", MacedonianSpeechText.cardinal(1200, MacedonianSpeechText.Gender.M));
        assertEquals("четири илјади осумстотини и дваесет", MacedonianSpeechText.cardinal(4820, MacedonianSpeechText.Gender.M));
        assertEquals("сто и шест", MacedonianSpeechText.cardinal(106, MacedonianSpeechText.Gender.M));
        assertEquals("дваесет и еден", MacedonianSpeechText.cardinal(21, MacedonianSpeechText.Gender.M));
        assertEquals("дванаесет", MacedonianSpeechText.cardinal(12, MacedonianSpeechText.Gender.M));
    }

    @Test
    void numbersWithUnitsAndPercent() {
        assertEquals("Шеќерот на гладно е девет запирка четири милимоли на литар.", say("Шеќерот на гладно е **9,4 mmol/L**"));
        assertEquals("Се покачил од седум запирка четири проценти на осум запирка еден проценти.", say("Се покачил од **7,4%** [D5] на **8,1%** [D6]."));
        assertEquals("Метформин петстотини милиграми два пати дневно.", say("Метформин 500 mg два пати дневно."));
        assertEquals("Еден запирка пет литри вода.", say("1,5 L вода."));
        assertEquals("Температура над триесет и осум степени.", say("Температура над 38 °C."));
        assertEquals("Креатинин сто и шест микромоли на литар.", say("Креатинин 106 µmol/L."));
    }

    @Test
    void genderFollowsTheNoun() {
        assertEquals("Една лажица и две таблети, два пати.", say("1 лажица и 2 таблети, 2 пати."));
    }

    @Test
    void datesRangesAndTimes() {
        assertEquals("Наод од дваесетти ноември две илјади дваесет и шест.", say("Наод од 20.11.2026"));
        assertEquals("Во последните два до три месеци.", say("Во последните 2–3 месеци."));
        assertEquals("На осми декември.", say("На 8 декември."));
        assertEquals("Во осум и триесет.", say("Во 08:30."));
        assertEquals("Притисок сто и четириесет на деведесет милиметри живин столб.", say("Притисок 140/90 mmHg."));
    }

    @Test
    void abbreviationsAndLatin() {
        assertEquals("Ха-бе-а-еден-це е покачен.", say("HbA1c е покачен."));
        assertEquals("Калиум пет запирка еден милимоли на литар.", say("K⁺ 5,1 mmol/L"));
        assertEquals("Доктор Весна Стојанова, односно вашиот лекар.", say("д-р Весна Стојанова, т.е. вашиот лекар."));
        assertEquals("Ел-де-ел холестерол.", say("LDL холестерол."));
        assertEquals("Метформин и Аторвастатин.", say("Metformin и Atorvastatin."));
        assertEquals("Стадиум ге три а, умерено.", say("Стадиум G3a – умерено."));
    }

    @Test
    void markdownLinesBecomeSentences() {
        assertEquals("Шеќер, просекот е покачен. Целта е под седум проценти.",
                say("**1. Шеќер – просекот е покачен**\n- Целта е под 7%"));
    }

    @Test
    void nothingUnspeakableIsLeftInTheDemoAnswers() throws Exception {
        JsonMapper json = JsonMapper.builder().build();
        JsonNode root;
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("data/demo-fallbacks.json")) {
            assertNotNull(in, "data/demo-fallbacks.json on the classpath");
            root = json.readTree(in);
        }
        List<String> texts = new ArrayList<>();
        collect(root, texts);
        assertFalse(texts.isEmpty());
        for (String t : texts) {
            String spoken = say(t);
            assertFalse(spoken.matches("(?s).*[0-9A-Za-z%/*#\\[\\]].*"), () -> "left unspeakable characters in: " + spoken);
        }
    }

    @Test
    void requestCarriesTheVoiceDescriptionUnlessItIsBlank() {
        JsonMapper json = JsonMapper.builder().build();
        OpenAiTextToSpeechService tts = tts(json, "{\"instructions\":\"female\"}");
        JsonNode body = tts.body("Здраво.", "", true);
        assertEquals("", body.path("voice").asString());
        assertEquals("omnivoice", body.path("model").asString());
        assertEquals("female", body.path("instructions").asString());
        assertTrue(tts.body("Здраво.", "", false).path("instructions").isMissingNode());
        assertTrue(tts(json, "{\"instructions\":\"\"}").body("Здраво.", "", true).path("instructions").isMissingNode());
        assertTrue(tts(json, "not json").body("Здраво.", "", true).path("instructions").isMissingNode());
    }

    private static OpenAiTextToSpeechService tts(JsonMapper json, String extraBody) {
        return new OpenAiTextToSpeechService(new ProviderProps("openai-compatible", "https://proxy.test/v1", "k", "omnivoice",
                extraBody, null, null, "", null), null, json, null);
    }

    private static void collect(JsonNode n, List<String> out) {
        if (n.isString() && n.asString().length() > 60) out.add(n.asString());
        else for (JsonNode c : n) collect(c, out);
    }
}
