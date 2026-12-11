package mk.ajhak.zdravje.api;

import java.util.List;

public record ValidationReport(String action, List<Violation> violations) {
    public record Violation(String term, String factId, String sourceDocId) {}
    public static ValidationReport ok() { return new ValidationReport("ok", List.of()); }
}
