package mk.ajhak.zdravje.knowledge;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whose document is this? A deterministic check of the patient name written on a clinical document against the record,
 * so a scan of somebody else's findings never enters the patient's record or the assistant's context.
 *
 * <p>Reads the first labelled name line ("Пациент:", "Пациентка:", "Име и презиме:", "Patient:", "Ime i prezime:" …),
 * transliterates Latin to Macedonian Cyrillic and compares word stems, so case endings and OCR noise still match.
 * A name matches when the surname matches and the first name (or its initial) matches or is absent.
 */
public final class PatientIdentity {

    public enum Verdict { MATCH, MISMATCH, UNKNOWN }

    /** {@code foundName} is the name read from the document (null when none was found). */
    public record Result(Verdict verdict, String foundName) {
        public boolean foreign() { return verdict == Verdict.MISMATCH; }
    }

    private static final Pattern NAME_LINE = Pattern.compile(
            "(?imu)^[ \\t*_>#|-]*(пациентка|пациент|име\\s+и\\s+презиме|презиме\\s+и\\s+име|име|patient\\s+name|patient"
                    + "|name|ime\\s+i\\s+prezime|prezime\\s+i\\s+ime|pacientka|pacient|ime)[ \\t]*[*_]*[ \\t]*[:：][ \\t]*[*_]*[ \\t]*(.+)$");
    /** A name ends at the first comma, digit, bracket or field separator ("Гордана Петровска, ж., род. 17.04.1973"). */
    private static final Pattern NAME_END = Pattern.compile("[,;(\\[\\d|/]");
    private static final int STEM = 5;

    private PatientIdentity() {}

    public static Result check(String patientFullName, String documentText) {
        if (documentText == null || documentText.isBlank()) return new Result(Verdict.UNKNOWN, null);
        Matcher m = NAME_LINE.matcher(documentText);
        while (m.find()) {
            String raw = NAME_END.split(m.group(2), 2)[0].replaceAll("[*_]", "").strip();
            List<String> found = words(raw);
            if (found.isEmpty()) continue;                       // "Име и презиме: ______" → keep looking
            String shown = raw.length() > 60 ? raw.substring(0, 60).strip() : raw;
            return new Result(matches(words(patientFullName), found) ? Verdict.MATCH : Verdict.MISMATCH, shown);
        }
        return new Result(Verdict.UNKNOWN, null);
    }

    /** Record "Гордана Петровска" vs found words: surname must match; the first name must match, be an initial, or be absent. */
    static boolean matches(List<String> record, List<String> found) {
        if (record.isEmpty()) return true;                       // no name on file: nothing to contradict
        String surname = record.getLast();
        if (found.stream().noneMatch(w -> sameStem(w, surname))) return false;
        if (record.size() == 1) return true;
        String first = record.getFirst();
        List<String> others = found.stream().filter(w -> !sameStem(w, surname)).toList();
        if (others.isEmpty()) return true;
        return others.stream().anyMatch(w -> sameStem(w, first) || (w.length() == 1 && first.startsWith(w)));
    }

    private static boolean sameStem(String a, String b) {
        if (a.length() < 2 || b.length() < 2) return false;
        int n = Math.min(STEM, Math.min(a.length(), b.length()));
        return a.regionMatches(0, b, 0, n) && Math.abs(a.length() - b.length()) <= 3;
    }

    /** Lower-case Cyrillic words (Latin transliterated), dots of initials dropped. */
    static List<String> words(String s) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        for (String w : toCyrillic(s.toLowerCase(Locale.ROOT)).split("[^\\p{L}]+")) {
            if (!w.isEmpty()) out.add(w);
        }
        return out;
    }

    private static final String[][] DIGRAPHS = {
            {"dž", "џ"}, {"dzh", "џ"}, {"lj", "љ"}, {"nj", "њ"}, {"gj", "ѓ"}, {"kj", "ќ"}, {"dz", "ѕ"},
            {"ch", "ч"}, {"sh", "ш"}, {"zh", "ж"}, {"č", "ч"}, {"ć", "ќ"}, {"š", "ш"}, {"ž", "ж"}, {"đ", "ѓ"}};
    private static final String LATIN = "abvgdezijklmnoprstufhc";
    private static final String CYR = "абвгдезијклмнопрстуфхц";

    static String toCyrillic(String s) {
        String t = s;
        for (String[] d : DIGRAPHS) t = t.replace(d[0], d[1]);
        StringBuilder sb = new StringBuilder(t.length());
        for (char c : t.toCharArray()) {
            int i = LATIN.indexOf(c);
            if (i >= 0) sb.append(CYR.charAt(i));
            else if (c == 'y') sb.append('ј');
            else if (c == 'w') sb.append('в');
            else if (c == 'q') sb.append('к');
            else if (c == 'x') sb.append("кс");
            else sb.append(c);
        }
        return sb.toString();
    }
}
