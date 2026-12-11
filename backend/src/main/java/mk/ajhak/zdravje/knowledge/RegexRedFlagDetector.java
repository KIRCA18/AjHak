package mk.ajhak.zdravje.knowledge;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Deterministic triage from {@code classpath:data/redflags.json}. Patterns run on the lowercase text and on its
 * Latin→Cyrillic transliteration, then (as folded patterns) on the diacritic-folded transliteration. A positive
 * match is ignored when one of the rule's negativePatterns matches an overlapping region of the same sentence ("немам болка во градите"); other matches in the text still count.
 * Emergency-severity rules win over urgent ones.
 */
@Service
public class RegexRedFlagDetector implements RedFlagDetector {

    private static final Logger log = LoggerFactory.getLogger(RegexRedFlagDetector.class);
    private static final int FLAGS = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.UNICODE_CHARACTER_CLASS;
    private static final Pattern SENTENCE_END = Pattern.compile("[.!?;\\n]+");

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RuleData(String id, String severity, String title, List<String> patterns, List<String> negativePatterns,
                    List<String> guidance) {}

    /** {@code folded*}: the same regexes with Cyrillic diacritics folded ({@link MkText#fold}), run on the folded text. */
    record CompiledRule(RuleData data, List<Pattern> patterns, List<Pattern> negatives, List<Pattern> foldedPatterns,
                        List<Pattern> foldedNegatives) {}

    private final List<CompiledRule> rules = new ArrayList<>();

    @Autowired
    public RegexRedFlagDetector(JsonMapper mapper) {
        this(mapper, new ClassPathResource("data/redflags.json"));
    }

    public RegexRedFlagDetector(JsonMapper mapper, Resource resource) {
        List<RuleData> data;
        try (InputStream in = resource.getInputStream()) {
            data = mapper.readValue(in, new TypeReference<List<RuleData>>() {});
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read red flags " + resource, e);
        }
        for (RuleData r : data) {
            rules.add(new CompiledRule(r, compile(r.id(), r.patterns()), compile(r.id(), r.negativePatterns()),
                    compile(r.id(), folded(r.patterns())), compile(r.id(), folded(r.negativePatterns()))));
        }
    }

    /** Folding only touches Cyrillic letters, never regex syntax, so a folded pattern is still a valid regex. */
    private static List<String> folded(List<String> src) {
        return src == null ? null : src.stream().map(MkText::fold).toList();
    }

    private static List<Pattern> compile(String id, List<String> src) {
        List<Pattern> out = new ArrayList<>();
        if (src == null) return out;
        for (String p : src) {
            try {
                out.add(Pattern.compile(p, FLAGS));
            } catch (PatternSyntaxException e) {
                log.error("Red flag {}: invalid pattern {}: {}", id, p, e.getMessage());
            }
        }
        return out;
    }

    @Override
    public Optional<Match> detect(String text) {
        if (text == null || text.isBlank()) return Optional.empty();
        String lower = text.toLowerCase(Locale.ROOT);
        String translit = MkText.translit(text);
        List<String> variants = translit.equals(lower) ? List.of(lower) : List.of(lower, translit);
        // Latin typed without diacritics ("ne mozam da disam" → "не мозам да дисам"): folded patterns on folded text.
        // fold() is 1:1 per char, so the snippet is cut from the transliterated text at the same offsets.
        String folded = MkText.fold(translit);

        Match urgent = null;
        Match other = null;
        for (CompiledRule rule : rules) {
            String snippet = firstMatch(rule.patterns(), rule.negatives(), variants, null);
            if (snippet == null) snippet = firstMatch(rule.foldedPatterns(), rule.foldedNegatives(), List.of(folded), translit);
            if (snippet == null) continue;
            RuleData d = rule.data();
            Match m = new Match(d.id(), d.severity(), d.title(), d.guidance() == null ? List.of() : d.guidance(), snippet);
            if ("emergency".equals(d.severity())) return Optional.of(m);
            if ("urgent".equals(d.severity())) {
                if (urgent == null) urgent = m;
            } else if (other == null) {
                other = m;
            }
        }
        return Optional.ofNullable(urgent != null ? urgent : other);
    }

    /** @param display when non-null, the snippet is cut from this text (same length as the matched one) instead. */
    private static String firstMatch(List<Pattern> patterns, List<Pattern> negatives, List<String> variants, String display) {
        for (String text : variants) {
            for (Pattern p : patterns) {
                Matcher m = p.matcher(text);
                while (m.find()) {
                    if (m.end() == m.start()) continue;
                    if (negated(negatives, text, m.start(), m.end())) continue;
                    boolean sameLength = display != null && display.length() == text.length();
                    return (sameLength ? display.substring(m.start(), m.end()) : m.group()).trim();
                }
            }
        }
        return null;
    }

    /** True when a negative pattern matches a region overlapping [start,end) within the same sentence. */
    private static boolean negated(List<Pattern> negatives, String text, int start, int end) {
        if (negatives.isEmpty()) return false;
        int sStart = 0, sEnd = text.length();
        Matcher b = SENTENCE_END.matcher(text);
        while (b.find()) {
            if (b.end() <= start) sStart = b.end();
            else if (b.start() >= end) { sEnd = b.start(); break; }
        }
        String sentence = text.substring(sStart, sEnd);
        int relStart = start - sStart, relEnd = end - sStart;
        for (Pattern n : negatives) {
            Matcher nm = n.matcher(sentence);
            while (nm.find()) {
                if (nm.start() < relEnd && nm.end() > relStart) return true;
            }
        }
        return false;
    }
}
