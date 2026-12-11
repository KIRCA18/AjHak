package mk.ajhak.zdravje.api;

import java.util.List;

/** Pinned hard clinical fact (see docs/DATA.md). */
public record Fact(String id, String kind, String label, String detail, String code, String since,
                   String sourceDocId, List<String> excludes, List<String> excludeTerms,
                   String ingredientId, String classId, String dose, String schedule) {}
