package mk.ajhak.zdravje.doctor;

import mk.ajhak.zdravje.api.ChatSummary;
import mk.ajhak.zdravje.api.PatientQuestion;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Deterministic part of the chat summary: grouping, counts, drug mentions and a template wording (no LLM). */
public final class ChatSummaryRules {
    private ChatSummaryRules() {}

    static final List<String> ORDER = List.of("symptom", "drug", "record", "lifestyle", "general");

    /**
     * @param drugName brand name of a medicine mentioned in a question's text, or null
     * @return points ordered symptom → drug → record → lifestyle → general, only topics that occur
     */
    public static List<ChatSummary.Point> points(List<PatientQuestion> qs, Function<String, String> drugName) {
        Map<String, List<PatientQuestion>> byTopic = new LinkedHashMap<>();
        for (String t : ORDER) byTopic.put(t, new ArrayList<>());
        for (PatientQuestion q : qs) {
            String t = ORDER.contains(q.topic()) ? q.topic() : "general";
            byTopic.get(t).add(q);
        }
        List<ChatSummary.Point> out = new ArrayList<>();
        for (var e : byTopic.entrySet()) {
            List<PatientQuestion> list = e.getValue();
            if (list.isEmpty()) continue;
            LinkedHashSet<String> mentions = new LinkedHashSet<>();
            for (PatientQuestion q : list) {
                String d = drugName.apply(q.text());
                if (d != null && !d.isBlank()) mentions.add(d);
            }
            int emergencies = (int) list.stream().filter(PatientQuestion::emergency).count();
            out.add(new ChatSummary.Point(e.getKey(), WeeklyRules.topicLabel(e.getKey()), list.size(),
                    template(e.getKey(), list.size(), List.copyOf(mentions), emergencies), List.copyOf(mentions)));
        }
        return out;
    }

    static String template(String topic, int n, List<String> mentions, int emergencies) {
        String times = n == 1 ? "еднаш" : n + " пати";
        String s = switch (topic) {
            case "symptom" -> "Опишуваше тегоби и прашуваше што значат и дали се поврзани со терапијата, " + times + ".";
            case "drug" -> mentions.isEmpty()
                    ? "Прашуваше за лековите и терапијата, " + times + "."
                    : "Прашуваше дали смее да зема други лекови заедно со својата терапија.";
            case "record" -> "Прашуваше за своите наоди и терапијата од картонот, " + times + ".";
            case "lifestyle" -> "Прашуваше за исхрана и секојдневни навики, " + times + ".";
            default -> "Општи прашања за прегледи и користење на здравствените услуги, " + times + ".";
        };
        if (emergencies > 0) s += " Асистентот " + (emergencies == 1 ? "еднаш" : emergencies + " пати")
                + " го активираше протоколот за итни состојби.";
        return s;
    }

    /** @param name the patient's full name; "Пациентот" when unknown */
    public static String overview(String name, int questions, List<ChatSummary.Point> points) {
        String who = name == null || name.isBlank() ? "Пациентот" : name.strip();
        if (questions == 0) return who + " не постави ниту едно прашање до асистентот во овој период.";
        ChatSummary.Point top = points.stream().max((a, b) -> Integer.compare(a.count(), b.count())).orElseThrow();
        String n = questions == 1 ? "едно прашање" : questions + " прашања";
        if (points.size() == 1) return who + " постави " + n + ", сите на тема „" + top.label().toLowerCase() + "“.";
        boolean tie = points.stream().filter(p -> p.count() == top.count()).count() > 1;
        if (tie) return who + " постави " + n + " на " + points.size() + " теми: "
                + String.join(", ", points.stream().map(p -> p.label().toLowerCase()).toList()) + ".";
        return who + " постави " + n + " на " + points.size() + " теми, најмногу „" + top.label().toLowerCase() + "“ ("
                + top.count() + ").";
    }

    private static final Pattern LATIN_WORD = Pattern.compile("(?<![\\p{L}\\d])[A-Za-z]+(?![\\p{L}\\d])");
    private static final Pattern OTHER_SCRIPT = Pattern.compile("[\\p{IsHan}\\p{IsHiragana}\\p{IsKatakana}\\p{IsHangul}\\p{IsArabic}\\p{IsGreek}]");

    /**
     * True when model output slipped out of Macedonian: a Latin-script word that is neither an abbreviation in capitals
     * (INR, TSH, HbA1c stays whole because of its digit) nor one of {@code allowed} (e.g. medicine names), or any
     * CJK / Arabic / Greek character. Such a sentence is replaced by the rule template.
     */
    public static boolean foreign(String text, Set<String> allowed) {
        if (text == null) return false;
        if (OTHER_SCRIPT.matcher(text).find()) return true;
        Matcher m = LATIN_WORD.matcher(text);
        while (m.find()) {
            String w = m.group();
            if (w.equals(w.toUpperCase(Locale.ROOT))) continue;
            if (allowed.stream().anyMatch(a -> a.toLowerCase(Locale.ROOT).contains(w.toLowerCase(Locale.ROOT)))) continue;
            return true;
        }
        return false;
    }
}
