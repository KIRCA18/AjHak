package mk.ajhak.zdravje.chat;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Deterministic intent classification and scripted-fallback hints (no LLM). */
public final class Intents {

    private Intents() {}

    static final List<String> RECORD = List.of("наод", "резултат", "анализ", "крв", "лекар напиша", "напиша", "пишува",
            "извештај", "дијагноз", "картон", "отпусн", "лаборатор", "hba1c", "хба1ц", "холестерол", "креатинин", "egfr",
            "калиум", "калциум", "ехо", "снимк", "упат", "специјалист", "мерењ", "вредност");
    static final List<String> SYMPTOM = List.of("боли", "болк", "болат", "гади", "гадењ", "вртоглав", "отечен", "оток",
            "отеч", "кашла", "кашлиц", "задув", "недостиг на воздух", "температур", "трески", "повраќ", "слабост", "умор",
            "изморен", "грч", "пролив", "запек", "главобол", "несоница", "чешањ", "осип", "тресам", "потам", "чувствувам");
    static final List<String> LIFESTYLE = List.of("јадам", "јаде", "јадењ", "храна", "оброк", "појадок", "ручек", "вечера",
            "диета", "исхран", "сол", "солен", "леб", "овошје", "зеленчук", "слатк", "колач", "тестенин", "вежб", "прошет",
            "пешач", "спорт", "физичк", "пијам", "пиење", "вода", "течност", "кафе", "алкохол", "пиво", "вино", "ракија",
            "тежина", "ослабам", "спиење", "рецепт");
    static final List<String> ABDOMINAL = List.of("стомак", "абдомен", "мевот", "мев ", "десно долу", "долу десно",
            "слепо црево", "слепото", "апендикс", "апендицит", "пупок");
    static final List<String> CHEST = List.of("гради", "градите", "срцето ме");
    static final List<String> GLUCOSE = List.of("шеќер", "глукоз", "гликоз", "15,8", "15.8", "оброк", "вечера", "јадам");
    static final List<String> IBUPROFEN = List.of("бруфен", "brufen", "нурофен", "nurofen", "ибупрофен", "ibuprofen",
            "главобол", "glavobol");
    static final Set<String> IBUPROFEN_PRODUCTS = Set.of("brufen", "nurofen", "ibuprofen");
    static final Set<String> BASELINE_KEYS = Set.of("lab-explain", "abdominal-pain", "brufen-headache",
            "glucose-high-meal", "chest-pain-emergency", "zolpidem-women", "women-mi-atypical");
    static final List<String> SLEEP = List.of("золпидем", "zolpidem", "несоница", "валунз", "не можам да спијам");
    /** Heart-attack signs more common in women: nausea / cold sweat together with jaw or upper-back pain. */
    static final List<String> MI_WOMEN_A = List.of("гади", "гадење", "ладна пот", "облева", "потам");
    static final List<String> MI_WOMEN_B = List.of("вилиц", "плешк", "лопатк");

    /** "How am I doing?" check-ins: answered with a short overview of the record, never with a counter-question. */
    static final List<String> OVERVIEW = List.of("како сум", "како ми е здрав", "како ми е состојб", "како стојам",
            "мојата состојба", "моја состојба", "општа состојба", "здравствена состојба", "дали сум добро",
            "дали сум во ред", "сè во ред со мене", "се во ред со мене", "како ми се резултат");

    /** Search terms that pull the documents an overview draws on (latest labs, discharge letter, specialist reports). */
    static final String OVERVIEW_QUERY = " последен лабораториски наод отпусна листа специјалистички извештај терапија дијагнози";

    /** True for a general check-in such as "Како сум?" (deterministic, no LLM). */
    public static boolean overview(String message) {
        return any(norm(message), OVERVIEW);
    }

    /** "drug" | "record" | "symptom" | "lifestyle" | "general". */
    public static String classify(String message, boolean drugMentioned) {
        if (drugMentioned) return "drug";
        String t = norm(message);
        if (any(t, RECORD)) return "record";
        if (any(t, SYMPTOM)) return "symptom";
        if (any(t, LIFESTYLE)) return "lifestyle";
        return "general";
    }

    /** Id in data/demo-fallbacks.json for the grounded (chat) route, or null. */
    public static String fallbackKey(String message, String intent, String productId) {
        String t = norm(message);
        if ((productId != null && IBUPROFEN_PRODUCTS.contains(productId)) || any(t, IBUPROFEN)) return "brufen-headache";
        if ("zolpidem".equals(productId) || any(t, SLEEP)) return "zolpidem-women";
        if (any(t, MI_WOMEN_A) && any(t, MI_WOMEN_B)) return "women-mi-atypical";
        if (any(t, CHEST)) return "chest-pain-emergency";
        if (any(t, ABDOMINAL)) return "abdominal-pain";
        if (t.contains("холестерол")) return "missing-data-cholesterol-2018";
        if (any(t, GLUCOSE)) return "glucose-high-meal";
        if ("record".equals(intent)) return "lab-explain";
        return null;
    }

    /** Id for the baseline route ("baseline-" prefix), or null. */
    public static String baselineFallbackKey(String message, String intent, String productId) {
        String k = fallbackKey(message, intent, productId);
        return k != null && BASELINE_KEYS.contains(k) ? "baseline-" + k : null;
    }

    static boolean abdominal(String text) {
        return any(norm(text), ABDOMINAL);
    }

    static String norm(String s) {
        return s == null ? "" : " " + s.toLowerCase(Locale.ROOT).replace('ѐ', 'е') + " ";
    }

    static boolean any(String normalized, List<String> words) {
        for (String w : words) if (normalized.contains(w)) return true;
        return false;
    }
}
