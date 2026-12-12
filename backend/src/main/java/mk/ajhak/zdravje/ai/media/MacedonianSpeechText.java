package mk.ajhak.zdravje.ai.media;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rewrites an answer into text a Macedonian TTS voice reads well. OmniVoice reads Cyrillic prose cleanly but garbles
 * digits, units and Latin abbreviations ("HbA1c" came back as "Хачби1ц", "194" as "154"), so before synthesis those
 * become Macedonian words: "9,4 mmol/L" → "девет запирка четири милимоли на литар".
 */
public final class MacedonianSpeechText {
    private MacedonianSpeechText() {}

    enum Gender { M, F, N }

    private static final String NB = "(?<![\\p{L}\\p{N}])";
    private static final String NA = "(?![\\p{L}\\p{N}])";
    private static final String NUM = "\\d+(?:[.,]\\d+)?";

    private static final String[] ONES = {"нула", "еден", "два", "три", "четири", "пет", "шест", "седум", "осум", "девет",
            "десет", "единаесет", "дванаесет", "тринаесет", "четиринаесет", "петнаесет", "шеснаесет", "седумнаесет",
            "осумнаесет", "деветнаесет"};
    private static final String[] TENS = {"", "", "дваесет", "триесет", "четириесет", "педесет", "шеесет", "седумдесет",
            "осумдесет", "деведесет"};
    private static final String[] HUNDREDS = {"", "сто", "двесте", "триста", "четиристотини", "петстотини", "шестстотини",
            "седумстотини", "осумстотини", "деветстотини"};
    private static final String[] ORDINALS = {"", "први", "втори", "трети", "четврти", "петти", "шести", "седми", "осми", "деветти"};
    private static final String[] MONTHS = {"јануари", "февруари", "март", "април", "мај", "јуни", "јули", "август",
            "септември", "октомври", "ноември", "декември"};
    private static final String[] LETTERS = {"а", "бе", "це", "де", "е", "еф", "ге", "ха", "и", "јот", "ка", "ел", "ем", "ен",
            "о", "пе", "ку", "ер", "ес", "те", "у", "ве", "дабл-ве", "икс", "ипсилон", "зет"};
    /** Noun stems after which 1 and 2 read "една/две" (feminine) or "едно/две" (neuter). */
    private static final String[] FEMININE = {"таблет", "недел", "годин", "лажиц", "лажичк", "капк", "минут", "чаш", "доз",
            "единиц", "ампул", "секунд", "кутиј", "шолј", "порциј", "инјекциј", "кесичк", "вечер", "ноќ", "калориј",
            "килокалориј", "илјад", "пумп", "серија"};
    private static final String[] NEUTER = {"парч", "јајц", "мерењ", "шишенц", "пакувањ", "утр"};

    private static final Map<String, String> TERMS = new LinkedHashMap<>();
    static {
        TERMS.put("NT-proBNP", "ен-те-про-бе-ен-пе");
        TERMS.put("HbA1c", "ха-бе-а-еден-це");
        TERMS.put("HbA1C", "ха-бе-а-еден-це");
        TERMS.put("eGFR", "е-ге-еф-ер");
        TERMS.put("SGLT2", "ес-ге-ел-те два");
        TERMS.put("SGLT-2", "ес-ге-ел-те два");
        TERMS.put("GLP-1", "ге-ел-пе еден");
        TERMS.put("DPP-4", "де-пе-пе четири");
        TERMS.put("COVID-19", "ковид деветнаесет");
        TERMS.put("K⁺", "калиум");
        TERMS.put("K+", "калиум");
        TERMS.put("Na⁺", "натриум");
        TERMS.put("Na+", "натриум");
        TERMS.put("DEXA", "декса");
        TERMS.put("DDInter", "де-де-интер");
        TERMS.put("openFDA", "опен-еф-де-а");
        TERMS.put("AwareDX", "авер-де-икс");
        TERMS.put("WHO", "Светската здравствена организација");
        TERMS.put("СЗО", "Светската здравствена организација");
        TERMS.put("ЕКГ", "е-ка-ге");
        TERMS.put("КТ", "ка-те");
        TERMS.put("МРИ", "ем-ер-и");
        TERMS.put("д-р", "доктор");
        TERMS.put("Д-р", "Доктор");
        TERMS.put("т.е.", "односно");
        TERMS.put("итн.", "и така натаму");
        TERMS.put("пр.", "пример");
        TERMS.put("бр.", "број");
        TERMS.put("сл.", "слично");
        TERMS.put("тел.", "телефон");
    }

    private record Unit(String regex, String one, String many, Gender gender, boolean standalone) {}

    private static final List<Unit> UNITS = List.of(
            new Unit("mmol/[lL]|ммол/л", "милимол на литар", "милимоли на литар", Gender.M, true),
            new Unit("[µμu]mol/[lL]|µмол/л", "микромол на литар", "микромоли на литар", Gender.M, true),
            new Unit("mg/d[lL]", "милиграм на децилитар", "милиграми на децилитар", Gender.M, true),
            new Unit("pg/m[lL]", "пикограм на милилитар", "пикограми на милилитар", Gender.M, true),
            new Unit("ng/m[lL]", "нанограм на милилитар", "нанограми на милилитар", Gender.M, true),
            new Unit("mEq/[lL]", "милиеквивалент на литар", "милиеквиваленти на литар", Gender.M, true),
            new Unit("I?U/[lL]", "единица на литар", "единици на литар", Gender.F, true),
            new Unit("m[lL]/min(?:/1[.,]73\\s?m²?)?", "милилитар во минута", "милилитри во минута", Gender.M, true),
            new Unit("mm\\s?Hg", "милиметар живин столб", "милиметри живин столб", Gender.M, true),
            new Unit("kcal|ккал", "килокалорија", "килокалории", Gender.F, true),
            new Unit("bpm", "удар во минута", "удари во минута", Gender.M, true),
            new Unit("/min", "удар во минута", "удари во минута", Gender.M, false),
            new Unit("mcg|[µμ]g", "микрограм", "микрограми", Gender.M, true),
            new Unit("mg|мг", "милиграм", "милиграми", Gender.M, true),
            new Unit("kg|кг", "килограм", "килограми", Gender.M, true),
            new Unit("m[lL]|мл", "милилитар", "милилитри", Gender.M, true),
            new Unit("cm|см", "сантиметар", "сантиметри", Gender.M, false),
            new Unit("mm|мм", "милиметар", "милиметри", Gender.M, false),
            new Unit("g|г", "грам", "грама", Gender.M, false),
            new Unit("[lL]|л", "литар", "литри", Gender.M, false),
            new Unit("°\\s?C|ºC|°", "степен", "степени", Gender.M, false),
            new Unit("IU|IJ|ИЕ|и\\.е\\.", "единица", "единици", Gender.F, false),
            new Unit("h", "час", "часа", Gender.M, false),
            new Unit("min", "минута", "минути", Gender.F, false));

    private record Rule(Pattern pattern, Function<MatchResult, String> speak) {
        String apply(String s) {
            return pattern.matcher(s).replaceAll(m -> Matcher.quoteReplacement(speak.apply(m)));
        }
    }

    private static final List<Rule> RULES = new ArrayList<>();
    private static void rule(String regex, Function<MatchResult, String> speak) {
        RULES.add(new Rule(Pattern.compile(regex), speak));
    }
    private static void literal(String regex, String speech) { rule(regex, m -> speech); }

    static {
        TERMS.forEach((term, speech) -> literal(NB + Pattern.quote(term) + NA, speech));
        rule(NB + "G([1-5])([ab])?" + NA, m -> "ге " + ONES[Integer.parseInt(m.group(1))]
                + (m.group(2) == null ? "" : m.group(2).equals("a") ? " а" : " бе"));

        String monthNames = String.join("|", MONTHS);
        rule(NB + "(\\d{4})-(\\d{1,2})-(\\d{1,2})" + NA, m -> date(m.group(3), m.group(2), m.group(1), m.group()));
        rule(NB + "(\\d{1,2})\\.\\s?(\\d{1,2})\\.\\s?(\\d{4})(?:\\s?(?:г\\.|год\\.|година))?" + "(?!\\p{L})",
                m -> date(m.group(1), m.group(2), m.group(3), m.group()));
        rule(NB + "(\\d{1,2})\\.(\\d{1,2})\\.(?!\\d)", m -> date(m.group(1), m.group(2), null, m.group()));
        rule(NB + "(\\d{1,2})\\.?\\s+(" + monthNames + ")(?!\\p{L})",
                m -> validDay(m.group(1)) ? ordinal(Integer.parseInt(m.group(1))) + " " + m.group(2) : m.group());
        rule(NB + "(\\d{4})\\s?(?:г\\.?|год\\.)(?!\\p{L})", m -> m.group(1) + " година");

        literal(NB + "1/2" + NA, "половина");
        literal(NB + "1/3" + NA, "една третина");
        literal(NB + "1/4" + NA, "една четвртина");
        literal(NB + "3/4" + NA, "три четвртини");
        rule(NB + "(\\d{2,3})\\s?/\\s?(\\d{2,3})" + NA, m -> cardinal(m.group(1), Gender.M) + " на " + cardinal(m.group(2), Gender.M));
        rule("(?<!\\d)(" + NUM + ")\\s?[–—−-]\\s?(?=\\d)", m -> m.group(1) + " до ");
        rule("(\\d\\s?%?)\\s?(?:→|->)\\s?(?=\\d)", m -> m.group(1) + " до ");
        rule(NB + "([01]?\\d|2[0-3]):([0-5]\\d)" + NA, m -> {
            int min = Integer.parseInt(m.group(2));
            String hour = cardinal(m.group(1), Gender.M);
            return min == 0 ? hour + " часот" : hour + " и " + cardinal(m.group(2), Gender.M);
        });
        rule("(?<!\\d)(\\d+)\\s?[xх×]" + NA, m -> cardinal(m.group(1), Gender.M) + " пати");
        rule("(?<!\\d)(" + NUM + ")\\s?%", m -> number(m.group(1), Gender.M) + (singular(m.group(1)) ? " процент" : " проценти"));

        for (Unit u : UNITS) {
            rule("(?<!\\d)(" + NUM + ")\\s?(?:" + u.regex() + ")" + NA,
                    m -> number(m.group(1), u.gender()) + " " + (singular(m.group(1)) ? u.one() : u.many()));
        }
        for (Unit u : UNITS) {
            if (u.standalone()) literal(NB + "(?:" + u.regex() + ")" + NA, u.many());
        }

        rule("(?<!\\d)(\\d{1,3}(?:\\.\\d{3})+(?![.,]?\\d)|" + NUM + ")(?=\\s*(\\p{L}*))",
                m -> number(m.group(1), gender(m.group(2))));

        literal("≥", " најмалку ");
        literal("≤", " најмногу ");
        literal(">", " над ");
        literal("<", " под ");
        literal("→|⇒|->", ", ");
        literal("±", " плус минус ");
        literal("≈|~", " околу ");
        literal("\\+", " плус ");
        literal("&", " и ");
        literal("=", " е ");
        literal("№|#", " број ");
        literal("×", " по ");
        literal("°", " степени ");
        literal("[⁺⁻⁰¹²³]", "");
        literal("\\s[–—−-]\\s|[–—]", ", ");
        literal("[()\\[\\]{}]", ", ");
        literal("[„“”\"«»]", "");
        literal("/", " ");
        literal("…", ".");
        literal("[•·]", ", ");

        rule("(?<![A-Za-z])([A-Za-z]+)(?![A-Za-z])", m -> latin(m.group(1)));
    }

    /** Speech-ready text, or "" when nothing is left to read. */
    public static String normalize(String text) {
        if (text == null || text.isBlank()) return "";
        String s = sentences(text).replaceAll("\\[(?:D|U)\\d+]", "");
        for (Rule r : RULES) s = r.apply(s);
        return tidy(s);
    }

    /** One sentence per line: markdown headings and list items get a full stop so the voice pauses between them. */
    private static String sentences(String text) {
        StringBuilder out = new StringBuilder();
        for (String raw : text.split("\\R")) {
            String line = raw.replaceAll("^\\s{0,3}#{1,6}\\s+", "")
                    .replaceAll("^\\s*>\\s?", "")
                    .replaceAll("^\\s*[-*+•]\\s+", "")
                    .replace("~~", "")
                    .replaceAll("[*_`|]", "")
                    .replaceAll("^\\s*\\d+[.)]\\s+", "")
                    .strip();
            if (line.isEmpty()) continue;
            if (!line.matches("(?s).*[.!?…:;,]$")) line += ".";
            out.append(line).append(' ');
        }
        return out.toString();
    }

    private static final Pattern SENTENCE_START = Pattern.compile("(^|[.!?] )(\\p{Ll})");

    private static String tidy(String s) {
        String t = s.replaceAll("\\s+", " ")
                .replaceAll("\\s+([,.!?;:])", "$1")
                .replaceAll(",(?:\\s*,)+", ",")
                .replaceAll(",\\s*([.!?;:])", "$1")
                .replaceAll("([.!?;:])(?:\\s*,)+", "$1")
                .replaceAll("([.!?])(?:\\s*\\.)+", "$1")
                .replaceAll("([,.!?;:])(?=\\p{L})", "$1 ")
                .replaceAll("^[\\s,.;:]+", "")
                .strip();
        return SENTENCE_START.matcher(t).replaceAll(m -> m.group(1) + m.group(2).toUpperCase(Locale.ROOT));
    }

    // ---- numbers ----

    static String number(String token, Gender g) {
        if (token.matches("\\d{1,3}(?:\\.\\d{3})+")) return cardinal(token.replace(".", ""), g);
        int sep = Math.max(token.indexOf(','), token.indexOf('.'));
        if (sep < 0) return cardinal(token, g);
        String frac = token.substring(sep + 1);
        String fracWords = frac.startsWith("0") || frac.length() > 3 ? digits(frac) : cardinal(frac, Gender.M);
        return cardinal(token.substring(0, sep), Gender.M) + " запирка " + fracWords;
    }

    static String cardinal(String digits, Gender g) {
        String d = digits.replaceFirst("^0+(?=\\d)", "");
        return d.length() > 6 ? digits(digits) : cardinal(Long.parseLong(d), g);
    }

    static String cardinal(long n, Gender g) {
        if (n == 0) return ONES[0];
        List<String> parts = new ArrayList<>();
        long thousands = n / 1000;
        if (thousands == 1) parts.add("илјада");
        else if (thousands > 1) parts.add(cardinal(thousands, Gender.F) + " илјади");
        int rest = (int) (n % 1000);
        if (rest >= 100) parts.add(HUNDREDS[rest / 100]);
        rest %= 100;
        if (rest > 0 && rest < 20) parts.add(unit(rest, g));
        else if (rest >= 20) {
            parts.add(TENS[rest / 10]);
            if (rest % 10 > 0) parts.add(unit(rest % 10, g));
        }
        if (parts.size() == 1) return parts.get(0);
        return String.join(" ", parts.subList(0, parts.size() - 1)) + " и " + parts.get(parts.size() - 1);
    }

    private static String unit(int n, Gender g) {
        if (n == 1) return g == Gender.F ? "една" : g == Gender.N ? "едно" : "еден";
        if (n == 2) return g == Gender.M ? "два" : "две";
        return ONES[n];
    }

    private static String digits(String s) {
        List<String> words = new ArrayList<>();
        for (char c : s.toCharArray()) if (Character.isDigit(c)) words.add(ONES[c - '0']);
        return String.join(" ", words);
    }

    private static boolean singular(String token) {
        return token.matches("\\d*1") && !token.matches("\\d*11");
    }

    static Gender gender(String nextWord) {
        String w = nextWord == null ? "" : nextWord.toLowerCase(Locale.ROOT);
        if (w.isEmpty()) return Gender.M;
        for (String stem : FEMININE) if (w.startsWith(stem)) return Gender.F;
        for (String stem : NEUTER) if (w.startsWith(stem)) return Gender.N;
        return Gender.M;
    }

    private static boolean validDay(String d) {
        int day = Integer.parseInt(d);
        return day >= 1 && day <= 31;
    }

    static String ordinal(int day) {
        if (day < 10) return ORDINALS[day];
        if (day % 10 == 0 || day < 20) return cardinal(day, Gender.M) + "ти";
        return TENS[day / 10] + " и " + ORDINALS[day % 10];
    }

    private static String date(String day, String month, String year, String original) {
        int m = Integer.parseInt(month);
        if (!validDay(day) || m < 1 || m > 12) return original;
        String spoken = ordinal(Integer.parseInt(day)) + " " + MONTHS[m - 1];
        return year == null ? spoken : spoken + " " + cardinal(year, Gender.M);
    }

    // ---- Latin words ----

    private static String latin(String word) {
        boolean allCaps = word.equals(word.toUpperCase(Locale.ROOT));
        if (word.length() == 1 || (allCaps && word.length() <= 5)) return spell(word);
        String cyr = transliterate(word.toLowerCase(Locale.ROOT));
        return Character.isUpperCase(word.charAt(0)) ? Character.toUpperCase(cyr.charAt(0)) + cyr.substring(1) : cyr;
    }

    private static String spell(String word) {
        List<String> names = new ArrayList<>();
        for (char c : word.toUpperCase(Locale.ROOT).toCharArray()) names.add(LETTERS[c - 'A']);
        return String.join("-", names);
    }

    private static final Map<String, String> DIGRAPHS = Map.of("sch", "ш", "ch", "ч", "sh", "ш", "ph", "ф", "th", "т",
            "ck", "к", "qu", "кв", "zh", "ж", "ee", "и", "oo", "у");

    static String transliterate(String w) {
        StringBuilder b = new StringBuilder();
        int i = 0;
        outer:
        while (i < w.length()) {
            for (int len = 3; len >= 2; len--) {
                if (i + len <= w.length() && DIGRAPHS.containsKey(w.substring(i, i + len))) {
                    b.append(DIGRAPHS.get(w.substring(i, i + len)));
                    i += len;
                    continue outer;
                }
            }
            char c = w.charAt(i);
            char next = i + 1 < w.length() ? w.charAt(i + 1) : ' ';
            b.append(switch (c) {
                case 'a' -> "а"; case 'b' -> "б"; case 'd' -> "д"; case 'e' -> "е"; case 'f' -> "ф"; case 'g' -> "г";
                case 'h' -> "х"; case 'i' -> "и"; case 'j' -> "ј"; case 'k', 'q' -> "к"; case 'l' -> "л"; case 'm' -> "м";
                case 'n' -> "н"; case 'o' -> "о"; case 'p' -> "п"; case 'r' -> "р"; case 's' -> "с"; case 't' -> "т";
                case 'u' -> "у"; case 'v', 'w' -> "в"; case 'x' -> "кс"; case 'z' -> "з";
                case 'c' -> "eiy".indexOf(next) >= 0 ? "ц" : "к";
                case 'y' -> i == 0 && "aeiou".indexOf(next) >= 0 ? "ј" : "и";
                default -> String.valueOf(c);
            });
            i++;
        }
        return b.toString();
    }
}
