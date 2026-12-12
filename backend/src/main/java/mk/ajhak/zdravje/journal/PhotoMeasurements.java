package mk.ajhak.zdravje.journal;

import mk.ajhak.zdravje.api.JournalEntry;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic reading of device values from the OCR text of a journal photo (no LLM). A value is taken only when
 * a unit or a device label ties it down; when in doubt nothing is read, because a wrong number can raise an alert.
 */
public final class PhotoMeasurements {
    /** A device screen is short. Longer text is a document (e.g. old lab results), not today's measurement. */
    static final int MAX_DEVICE_TEXT = 400;

    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
    private static final Pattern SYS = Pattern.compile("\\bsys\\b|систол|горен", FLAGS);
    private static final Pattern DIA = Pattern.compile("\\bdia\\b|дијастол|долен", FLAGS);
    private static final Pattern PULSE_MARK = Pattern.compile("\\bpul|пулс|\\bbpm\\b", FLAGS);
    private static final Pattern BP_CONTEXT = Pattern.compile("mm\\s?hg|\\bsys\\b|притис|\\bbp\\b", FLAGS);
    private static final Pattern BP_SLASH = Pattern.compile("(?<![\\d./])(\\d{2,3})\\s*/\\s*(\\d{2,3})(?![\\d./])");
    private static final Pattern PULSE_INLINE = Pattern.compile("(?:pulse|pul\\b|пулс)[^\\d\\n]{0,8}(\\d{2,3})", FLAGS);
    private static final Pattern NUMBER_LINE = Pattern.compile("^[\\s*#|>_-]*(\\d{2,3})[\\s*|_]*$", Pattern.MULTILINE);
    private static final Pattern SYS_VALUE = labelled("sys|систол\\p{L}*|горен");
    private static final Pattern DIA_VALUE = labelled("dia|дијастол\\p{L}*|долен");
    private static final Pattern PULSE_VALUE = labelled("pulse|pul|пулс");
    private static final Pattern GLUCOSE_UNIT = Pattern.compile("mmol\\s?/\\s?l", FLAGS);
    private static final Pattern DECIMAL = Pattern.compile("(?<![\\d.,])(\\d{1,2}[.,]\\d)(?![\\d.,])");

    private PhotoMeasurements() {}

    /** OCR output as plain lines: some models wrap every value in HTML tables or Markdown. */
    static String plain(String ocr) {
        return ocr.replaceAll("(?i)<br\\s*/?>|</(td|th|tr|p|div|table)>", "\n")
                .replaceAll("</?[a-zA-Z][^<>]*>", "")
                .replaceAll("!\\[[^\\]]*]\\([^)]*\\)", "")
                .replaceAll("(?m)^#+\\s*", "")
                .replace("**", "")
                .replaceAll("\\n\\s*\\n+", "\n")
                .strip();
    }

    /** Values found in the text; every field is null when nothing could be read safely. */
    public static JournalEntry.Measurements read(String text, String caption) {
        if (text != null) text = plain(text);
        if (text == null || text.length() > MAX_DEVICE_TEXT) return new JournalEntry.Measurements(null, null, null, null, null);
        String context = text + "\n" + (caption == null ? "" : caption);
        Integer sys = null, dia = null, pulse = null;

        // "SYS: 140" lines, as the device reader answers
        Integer labelledSys = first(SYS_VALUE, text), labelledDia = first(DIA_VALUE, text);
        if (labelledSys != null && labelledDia != null && plausible(labelledSys, labelledDia)) {
            sys = labelledSys;
            dia = labelledDia;
        }

        Matcher slash = BP_SLASH.matcher(text);
        if (BP_CONTEXT.matcher(context).find()) {
            while (sys == null && slash.find()) {
                int s = Integer.parseInt(slash.group(1)), d = Integer.parseInt(slash.group(2));
                if (plausible(s, d)) { sys = s; dia = d; }
            }
        }
        if (sys != null) {
            Integer labelled = first(PULSE_VALUE, text);
            Matcher p = PULSE_INLINE.matcher(text);
            if (labelled != null) pulse = pulseValue(labelled);
            else if (p.find()) pulse = pulseValue(Integer.parseInt(p.group(1)));
        } else if (SYS.matcher(text).find() && DIA.matcher(text).find()) {
            List<Integer> numbers = new ArrayList<>();
            Matcher n = NUMBER_LINE.matcher(text);
            while (n.find()) numbers.add(Integer.parseInt(n.group(1)));
            if (numbers.size() >= 2 && plausible(numbers.get(0), numbers.get(1))) {
                sys = numbers.get(0);
                dia = numbers.get(1);
                if (numbers.size() == 3 && PULSE_MARK.matcher(text).find()) pulse = pulseValue(numbers.get(2));
            }
        }

        Double glucose = null;
        if (GLUCOSE_UNIT.matcher(text).find()) {
            List<Double> found = new ArrayList<>();
            Matcher g = DECIMAL.matcher(text);
            while (g.find()) found.add(Double.parseDouble(g.group(1).replace(',', '.')));
            // exactly one decimal number, otherwise we cannot tell which one is the reading
            if (found.size() == 1 && found.get(0) >= 0.5 && found.get(0) <= 40) glucose = found.get(0);
        }
        return new JournalEntry.Measurements(sys, dia, pulse, null, glucose);
    }

    public static boolean isEmpty(JournalEntry.Measurements m) {
        return m.systolic() == null && m.diastolic() == null && m.pulse() == null
                && m.weightKg() == null && m.glucoseMmol() == null;
    }

    private static Pattern labelled(String names) {
        return Pattern.compile("(?<!\\p{L})(?:" + names + ")\\s*[:=]\\s*(\\d{2,3})(?!\\d)", FLAGS);
    }

    private static Integer first(Pattern p, String text) {
        Matcher m = p.matcher(text);
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }

    private static boolean plausible(int sys, int dia) {
        return sys >= 70 && sys <= 260 && dia >= 35 && dia <= 160 && sys > dia;
    }

    private static Integer pulseValue(int p) {
        return p >= 30 && p <= 220 ? p : null;
    }
}
