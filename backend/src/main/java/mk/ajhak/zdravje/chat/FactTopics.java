package mk.ajhak.zdravje.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import mk.ajhak.zdravje.api.Fact;

/**
 * Decides whether an answer is "about" a pinned fact, so the memory rail lights up only the facts an answer really used.
 * Uses lowercase stems: the fact's own label words + everyday Macedonian synonyms per diagnosis code / fact kind.
 */
final class FactTopics {
    private FactTopics() {}

    private static final Map<String, List<String>> BY_CODE = Map.of(
            "E11", List.of("дијабет", "шеќер", "глукоз", "hba1c", "гликира", "метформ", "глукофаж", "инсулин"),
            "I50", List.of("срцев", "срцет", "срце", "ејекц", "probnp", "натриурет", "отоци", "оток"),
            "I10", List.of("притис", "хипертенз"),
            "N18", List.of("бубре", "бубреж", "egfr", "креатин", "филтрац"),
            "E78", List.of("холест", "ldl", "липид", "маснот", "триглиц"),
            "N95", List.of("менопауз", "климакт", "валунз", "несониц", "спијам", "спиење", "ноќно потење", "хормонск"));

    private static final Map<String, List<String>> BY_KIND = Map.of(
            "limit", List.of("сол", "натриум", "солен", "течност", "вода", "пиј", "литр"),
            "allergy", List.of("алерг", "пеницил", "антибиот", "амоксиц"),
            "device", List.of("сензор", "cgm", "мерач"),
            "surgery", List.of("операц", "отстран"));

    /** Stems too generic to tie an answer to a specific fact. */
    private static final java.util.Set<String> GENERIC = java.util.Set.of(
            "хрони", "болес", "стади", "фракц", "покач", "висок", "дневн", "огран", "диета", "малку", "мелит");

    static boolean mentioned(Fact f, String lowerText) {
        for (String k : keys(f)) if (lowerText.contains(k)) return true;
        return false;
    }

    static List<String> keys(Fact f) {
        List<String> keys = new ArrayList<>();
        if (f.code() != null) {
            String code = f.code().toUpperCase(Locale.ROOT);
            BY_CODE.forEach((prefix, words) -> { if (code.startsWith(prefix)) keys.addAll(words); });
        }
        keys.addAll(BY_KIND.getOrDefault(f.kind(), List.of()));
        if (f.excludeTerms() != null) for (String t : f.excludeTerms()) if (t != null && t.length() >= 4) keys.add(t.toLowerCase(Locale.ROOT));
        // label words (diagnosis names, brand / ingredient names) stemmed to 5 letters, minus generic words
        if (f.label() != null) {
            for (String w : f.label().toLowerCase(Locale.ROOT).split("[^\\p{L}]+")) {
                if (w.length() < 5) continue;
                String stem = w.substring(0, 5);
                if (!GENERIC.contains(stem)) keys.add(stem);
            }
        }
        return keys;
    }
}
