package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.ValidationReport;

/** Scans generated answers for conditions excluded by hard facts (e.g. appendicitis after appendectomy). */
public interface ExclusionValidator {
    /** Violations found in the text (action "ok" if none). */
    ValidationReport check(String answer);
    /** Removes sentences containing violations; returns cleaned text. */
    String strip(String answer);
    /** Correction instruction (MK) to append when regenerating. */
    String correctionPrompt(ValidationReport report);
}
