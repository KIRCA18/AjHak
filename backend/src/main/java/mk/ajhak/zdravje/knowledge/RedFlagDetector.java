package mk.ajhak.zdravje.knowledge;

import java.util.List;
import java.util.Optional;

/** Deterministic red-flag triage (data/redflags.json). Runs BEFORE any LLM call. */
public interface RedFlagDetector {
    Optional<Match> detect(String text);
    record Match(String ruleId, String severity, String title, List<String> guidance, String matchedText) {}
}
