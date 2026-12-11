package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.ValidationReport;
import mk.ajhak.zdravje.api.ValidationReport.Violation;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Flags sentences that present a condition excluded by a hard fact (e.g. appendicitis after an appendectomy) as
 * possible. A sentence that mentions the term while ruling it out ("апендицитис е исклучен …", "апендиксот ви е
 * отстранет") is fine, unless it also hedges it back in ("не може да се исклучи", "можно е").
 */
@Service
public class FactExclusionValidator implements ExclusionValidator {

    record Term(String surface, List<String> tokens, Fact fact) {}

    record Span(int start, int end) {}

    /** Cues anywhere in the sentence that say the condition is ruled out / impossible. Normalized token phrases. */
    private static final List<List<String>> RULED_OUT = phrases(
            "исклучен", "исклучена", "исклучено", "исклучени", "исклучува",
            "отстранет", "отстранета", "отстрането", "отстранување", "извадено", "изваден", "извадена",
            "оперира", "оперирано", "опериран", "операција", "операцијата",
            "апендектомија", "апендектомијата", "appendectomia", "appendectomy",
            "не е можно", "не е можен", "не е можна", "не е возможно", "невозможно", "невозможен", "не е веројатно",
            "не може", "не можете", "не би можело", "не постои", "веќе немате", "веќе го немате", "веќе нема",
            "немате апендикс", "немате слепо црево", "не е причина", "не е причината", "не доаѓа предвид",
            "не доаѓа во предвид", "ruled out", "excluded");

    /** Hedges that put the condition back on the table even when a ruled-out cue is present. */
    private static final List<List<String>> POSITIVE = phrases(
            "не може да се исклучи", "не може да се исклучува", "не се исклучува", "не е исклучен", "не е исклучено",
            "не е исклучена", "да се исклучи", "треба да се исклучи", "можно е", "можеби", "веројатно",
            "сомнение", "сомневам", "постои можност", "би можело да биде", "може да биде", "може да е",
            "може да станува", "знаци на", "симптоми на", "сличен на", "провери за",
            // "е можна причина, иако сте оперирани"; single words are skipped when "не" precedes ("не е можно")
            "можна", "можен", "можно", "возможна", "возможен", "возможно", "веројатен", "веројатна",
            // double negation: "апендицитис не е невозможен"
            "не е невозможен", "не е невозможно", "не е невозможна",
            // "слепото црево може да се воспали и по операција"
            "да се воспали", "се воспалува", "повторно се воспали");

    /** Short negators that rule out the term when they appear right before it ("немате апендикс"). */
    private static final Set<String> NEGATORS = Set.of("не", "нема", "немате", "немаш", "без", "ниту", "веќе");

    private final PatientRecordService patient;
    private final List<Term> terms = new ArrayList<>();

    public FactExclusionValidator(PatientRecordService patient) {
        this.patient = patient;
        for (Fact f : patient.facts()) {
            if (!"surgery".equals(f.kind())) continue;
            Set<String> surfaces = new LinkedHashSet<>();
            surfaces.addAll(f.excludeTerms());
            surfaces.addAll(f.excludes());
            for (String s : surfaces) {
                List<String> toks = MkText.tokens(s);
                if (!toks.isEmpty()) terms.add(new Term(s, toks, f));
            }
        }
    }

    private static List<List<String>> phrases(String... ps) {
        List<List<String>> out = new ArrayList<>();
        for (String p : ps) out.add(MkText.tokens(p));
        return out;
    }

    @Override
    public ValidationReport check(String answer) {
        Map<String, Violation> found = new LinkedHashMap<>();
        for (Span s : sentences(answer)) {
            for (Violation v : violations(answer.substring(s.start(), s.end()))) {
                found.putIfAbsent(v.factId() + "|" + v.term(), v);
            }
        }
        if (found.isEmpty()) return ValidationReport.ok();
        // action describes the default remedy; the chat layer replaces it with what it actually did
        return new ValidationReport("stripped", List.copyOf(found.values()));
    }

    @Override
    public String strip(String answer) {
        if (answer == null || answer.isEmpty()) return answer == null ? "" : answer;
        StringBuilder out = new StringBuilder();
        int last = 0;
        for (Span s : sentences(answer)) {
            if (!violations(answer.substring(s.start(), s.end())).isEmpty()) {
                out.append(answer, last, s.start());
                last = s.end();
                // swallow following horizontal whitespace
                while (last < answer.length() && (answer.charAt(last) == ' ' || answer.charAt(last) == '\t')) last++;
            }
        }
        out.append(answer.substring(last));
        return out.toString().replaceAll("[ \\t]{2,}", " ").replaceAll("\\n{3,}", "\n\n").trim();
    }

    @Override
    public String correctionPrompt(ValidationReport report) {
        if (report == null || report.violations().isEmpty()) return "";
        Map<String, Set<String>> byFact = new LinkedHashMap<>();
        for (Violation v : report.violations()) byFact.computeIfAbsent(v.factId(), k -> new LinkedHashSet<>()).add(v.term());
        StringBuilder sb = new StringBuilder();
        for (var e : byFact.entrySet()) {
            Optional<Fact> f = patient.fact(e.getKey());
            String label = f.map(Fact::label).orElse(e.getKey());
            String src = f.map(Fact::sourceDocId).map(d -> " [" + d + "]").orElse("");
            String excluded = f.filter(x -> !x.excludes().isEmpty()).map(x -> String.join(", ", x.excludes()))
                    .orElse(String.join(", ", e.getValue()));
            sb.append("Важно: пациентот има „").append(label).append("“").append(src).append(". Состојбата „")
                    .append(excluded).append("“ е исклучена и не смее да се спомне како можна причина (не ги користи ни зборовите: ")
                    .append(String.join(", ", e.getValue())).append("). ");
        }
        sb.append("Напиши го одговорот повторно без неа.");
        return sb.toString();
    }

    /** Violations in one sentence. */
    List<Violation> violations(String sentence) {
        List<String> toks = MkText.tokens(sentence);
        if (toks.isEmpty()) return List.of();
        List<Violation> out = new ArrayList<>();
        boolean ruledOut = containsAny(toks, RULED_OUT, false);
        boolean positive = containsAny(toks, POSITIVE, true);
        Set<String> seenFacts = new LinkedHashSet<>();
        for (Term t : terms) {
            int pos = MkText.findPhrase(toks, t.tokens());
            if (pos < 0) continue;
            boolean negatedNearby = false;
            for (int i = Math.max(0, pos - 3); i < pos; i++) {
                if (NEGATORS.contains(toks.get(i))) negatedNearby = true;
            }
            boolean ok = (ruledOut || negatedNearby) && !positive;
            if (ok) continue;
            if (seenFacts.add(t.fact().id() + "|" + t.surface())) {
                out.add(new Violation(t.surface(), t.fact().id(), t.fact().sourceDocId()));
            }
        }
        return dedupeOverlapping(out);
    }

    /** Keep the longest surface per fact when several terms hit the same sentence (слепо црево ⊂ воспаление на слепото црево). */
    private static List<Violation> dedupeOverlapping(List<Violation> in) {
        if (in.size() <= 1) return in;
        Map<String, Violation> best = new LinkedHashMap<>();
        for (Violation v : in) {
            best.merge(v.factId(), v, (a, b) -> b.term().length() > a.term().length() ? b : a);
        }
        return List.copyOf(best.values());
    }

    /**
     * @param skipNegated ignore an occurrence preceded (within 2 tokens) by "не"/"нема", unless the phrase itself
     *                    starts with "не" — so "не може да биде" does not count as the hedge "може да биде".
     */
    private static boolean containsAny(List<String> toks, List<List<String>> phrases, boolean skipNegated) {
        for (List<String> p : phrases) {
            if (p.isEmpty()) continue;
            int from = 0;
            int i;
            while ((i = indexOfExact(toks, p, from)) >= 0) {
                boolean negated = false;
                if (skipNegated && !p.get(0).equals("не")) {
                    for (int k = Math.max(0, i - 2); k < i; k++) {
                        if (toks.get(k).equals("не") || toks.get(k).equals("нема")) negated = true;
                    }
                }
                if (!negated) return true;
                from = i + 1;
            }
        }
        return false;
    }

    /** Exact consecutive token match, except that single long cue words also match inflections (prefix ≤ 4 extra chars). */
    private static int indexOfExact(List<String> toks, List<String> phrase, int from) {
        outer:
        for (int i = from; i + phrase.size() <= toks.size(); i++) {
            for (int j = 0; j < phrase.size(); j++) {
                String t = toks.get(i + j), p = phrase.get(j);
                boolean eq = p.length() >= 6 ? MkText.tokenMatches(t, p) : t.equals(p);
                if (!eq) continue outer;
            }
            return i;
        }
        return -1;
    }

    /** Sentence spans: split after . ! ? … (followed by whitespace/end) and at line breaks. */
    static List<Span> sentences(String text) {
        List<Span> out = new ArrayList<>();
        if (text == null) return out;
        int start = 0;
        int n = text.length();
        for (int i = 0; i < n; i++) {
            char c = text.charAt(i);
            boolean end = false;
            int cut = i + 1;
            if (c == '\n') {
                end = true;
                cut = i;
            } else if (c == '.' || c == '!' || c == '?' || c == '…') {
                end = i + 1 >= n || Character.isWhitespace(text.charAt(i + 1));
            }
            if (end) {
                addSpan(out, text, start, cut);
                start = i + 1;
            }
        }
        addSpan(out, text, start, n);
        return out;
    }

    private static void addSpan(List<Span> out, String text, int start, int end) {
        while (start < end && Character.isWhitespace(text.charAt(start))) start++;
        if (start < end) out.add(new Span(start, end));
    }
}
