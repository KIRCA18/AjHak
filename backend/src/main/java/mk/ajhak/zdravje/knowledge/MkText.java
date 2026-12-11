package mk.ajhak.zdravje.knowledge;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Macedonian text normalization used by full-text search, drug mention detection, red-flag triage and the
 * exclusion validator.
 * <ul>
 *   <li>{@link #translit(String)}: lowercase + Latin→Cyrillic (keeps punctuation; for regexes)</li>
 *   <li>{@link #fold(String)}: Cyrillic diacritic folding (ж→з, ш→с, ќ→к …) for Latin typed without diacritics</li>
 *   <li>{@link #normalize(String)}: translit + punctuation stripped + doubled letters collapsed + single spaces</li>
 *   <li>{@link #stem(String)}: light suffix-stripping stemmer; the stem is always a prefix of the token</li>
 *   <li>{@link #tokenMatches(String, String)}: inflection-tolerant token match (name + short suffix)</li>
 * </ul>
 */
public final class MkText {

    private MkText() {}

    /** Ordered: longer Latin sequences first. */
    private static final String[][] DIGRAPHS = {
            {"dzh", "џ"}, {"dž", "џ"}, {"gj", "ѓ"}, {"dj", "ѓ"}, {"kj", "ќ"}, {"dz", "ѕ"}, {"lj", "љ"}, {"nj", "њ"},
            {"ch", "ч"}, {"sh", "ш"}, {"zh", "ж"}, {"ph", "ф"}, {"ck", "к"}, {"th", "т"},
    };

    private static final Set<Character> VOWELS = Set.of('а', 'е', 'и', 'о', 'у');

    /** Suffix list for the stemmer (articles, plural, case endings); longest first. */
    private static final String[] SUFFIXES = {"ите", "ата", "ото", "ете", "ови", "еви", "от", "та", "то", "те",
            "и", "а", "о", "е", "у"};

    /** Lowercase + Latin→Cyrillic transliteration. Keeps punctuation and spacing (length may change, e.g. x→кс). */
    public static String translit(String s) {
        if (s == null || s.isEmpty()) return "";
        String in = s.toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder(in.length() + 8);
        int i = 0;
        outer:
        while (i < in.length()) {
            char ch = in.charAt(i);
            if (!isLatinish(ch)) {
                out.append(mapCyrillicVariant(ch));
                i++;
                continue;
            }
            for (String[] d : DIGRAPHS) {
                if (in.startsWith(d[0], i)) {
                    out.append(d[1]);
                    i += d[0].length();
                    continue outer;
                }
            }
            if (ch == 'c') {
                // Latin/brand spelling: "ca/co/cu" → к (caffetin, concor); otherwise ц (crevo, cel)
                char next = i + 1 < in.length() ? in.charAt(i + 1) : ' ';
                out.append(next == 'a' || next == 'o' || next == 'u' ? "к" : "ц");
                i++;
                continue;
            }
            out.append(latin(ch));
            i++;
        }
        return out.toString();
    }

    /**
     * Diacritic folding of (already transliterated, lowercase) Cyrillic: ж→з, ш→с, ч→ц, ќ→к, ѓ→г, ѕ/џ→з, љ→л, њ→н.
     * Latin typed without diacritics ("ne mozam da disam", "povrakjav", "sekjerot") transliterates to these folded
     * forms, so matching folded text against folded patterns catches it. 1:1 per char, so offsets are preserved.
     */
    public static String fold(String s) {
        if (s == null || s.isEmpty()) return "";
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            out.append(switch (ch) {
                case 'ж', 'ѕ', 'џ' -> 'з';
                case 'Ж', 'Ѕ', 'Џ' -> 'З';
                case 'ш' -> 'с';
                case 'Ш' -> 'С';
                case 'ч' -> 'ц';
                case 'Ч' -> 'Ц';
                case 'ќ' -> 'к';
                case 'Ќ' -> 'К';
                case 'ѓ' -> 'г';
                case 'Ѓ' -> 'Г';
                case 'љ' -> 'л';
                case 'Љ' -> 'Л';
                case 'њ' -> 'н';
                case 'Њ' -> 'Н';
                default -> ch;
            });
        }
        return out.toString();
    }

    private static boolean isLatinish(char ch) {
        return (ch >= 'a' && ch <= 'z') || (ch >= 'à' && ch <= 'ž' && ch != '×' && ch != '÷') || ch == 'ǵ' || ch == 'ḱ';
    }

    private static char mapCyrillicVariant(char ch) {
        return switch (ch) {
            case 'ћ' -> 'ќ';
            case 'ђ' -> 'ѓ';
            case 'й' -> 'ј';
            case 'ё' -> 'е';
            case 'ѐ' -> 'е';
            case 'ѝ' -> 'и';
            default -> ch;
        };
    }

    private static String latin(char ch) {
        return switch (ch) {
            case 'a' -> "а"; case 'b' -> "б"; case 'd' -> "д"; case 'e' -> "е"; case 'f' -> "ф";
            case 'g' -> "г"; case 'h' -> "х"; case 'i' -> "и"; case 'j' -> "ј"; case 'k' -> "к";
            case 'l' -> "л"; case 'm' -> "м"; case 'n' -> "н"; case 'o' -> "о"; case 'p' -> "п";
            case 'q' -> "к"; case 'r' -> "р"; case 's' -> "с"; case 't' -> "т"; case 'u' -> "у";
            case 'v' -> "в"; case 'w' -> "в"; case 'x' -> "кс"; case 'y' -> "и"; case 'z' -> "з";
            case 'č' -> "ч"; case 'ć' -> "ќ"; case 'š' -> "ш"; case 'ž' -> "ж"; case 'đ' -> "ѓ";
            case 'ǵ' -> "ѓ"; case 'ḱ' -> "ќ";
            default -> {
                // other accented Latin letters: strip the diacritic (é → e) and map the base letter
                String base = Normalizer.normalize(String.valueOf(ch), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
                yield base.length() == 1 && base.charAt(0) >= 'a' && base.charAt(0) <= 'z' ? latin(base.charAt(0)) : base;
            }
        };
    }

    /** translit + every non letter/digit → space + doubled letters collapsed + whitespace collapsed + trimmed. */
    public static String normalize(String s) {
        String t = translit(s);
        StringBuilder out = new StringBuilder(t.length());
        char prev = ' ';
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            char c = Character.isLetterOrDigit(ch) ? ch : ' ';
            if (c == ' ' && prev == ' ') continue;
            if (c != ' ' && c == prev && Character.isLetter(c)) continue; // аппендицитис → апендицитис
            out.append(c);
            prev = c;
        }
        int len = out.length();
        if (len > 0 && out.charAt(len - 1) == ' ') out.setLength(len - 1);
        return out.toString();
    }

    public static List<String> tokens(String s) {
        String n = normalize(s);
        if (n.isEmpty()) return List.of();
        return List.of(n.split(" "));
    }

    /**
     * Light stemmer: strip one inflectional suffix (keeping ≥3 chars), truncate to 5 chars, drop a trailing vowel.
     * The result is always a prefix of the input, so {@code stem:*} prefix queries find every inflected form.
     */
    public static String stem(String token) {
        if (token == null) return "";
        String t = token;
        if (t.length() <= 3 || !allLetters(t)) return t;
        for (String suf : SUFFIXES) {
            if (t.endsWith(suf) && t.length() - suf.length() >= 3) {
                t = t.substring(0, t.length() - suf.length());
                break;
            }
        }
        if (t.length() > 5) t = t.substring(0, 5);
        if (t.length() > 3 && VOWELS.contains(t.charAt(t.length() - 1))) t = t.substring(0, t.length() - 1);
        return t;
    }

    public static List<String> stems(String s) {
        List<String> out = new ArrayList<>();
        for (String t : tokens(s)) out.add(stem(t));
        return out;
    }

    public static Set<String> stemSet(String s) {
        return new LinkedHashSet<>(stems(s));
    }

    /**
     * Inflection-tolerant match of a text token against a name token (both normalized): numbers must be equal;
     * otherwise the text token must start with the name token (a trailing vowel of the name may change, e.g.
     * слепо → слепото, црево → цревото) and add at most 4 chars (бруфен → бруфенот, калиум → калиумот).
     */
    public static boolean tokenMatches(String textTok, String nameTok) {
        if (textTok.equals(nameTok)) return true;
        if (nameTok.isEmpty() || !allLetters(nameTok) || nameTok.length() < 3) return false;
        String base = nameTok;
        if (base.length() > 4 && VOWELS.contains(base.charAt(base.length() - 1))) base = base.substring(0, base.length() - 1);
        return textTok.startsWith(base) && textTok.length() - base.length() <= 4;
    }

    /** First index where the name tokens occur consecutively in the text tokens (using {@link #tokenMatches}), or -1. */
    public static int findPhrase(List<String> textTokens, List<String> nameTokens) {
        if (nameTokens.isEmpty() || nameTokens.size() > textTokens.size()) return -1;
        outer:
        for (int i = 0; i + nameTokens.size() <= textTokens.size(); i++) {
            for (int j = 0; j < nameTokens.size(); j++) {
                if (!tokenMatches(textTokens.get(i + j), nameTokens.get(j))) continue outer;
            }
            return i;
        }
        return -1;
    }

    private static boolean allLetters(String s) {
        for (int i = 0; i < s.length(); i++) if (!Character.isLetter(s.charAt(i))) return false;
        return true;
    }
}
