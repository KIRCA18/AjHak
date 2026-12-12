package mk.ajhak.zdravje.chat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import mk.ajhak.zdravje.ai.LlmMessage;
import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.LlmResult;
import mk.ajhak.zdravje.ai.ModelRouter;
import mk.ajhak.zdravje.ai.Route;
import mk.ajhak.zdravje.api.DrugCheckResult;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.knowledge.DrugCheckService;
import mk.ajhak.zdravje.knowledge.MkText;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Which medicine is the patient asking about, when the deterministic name match finds none?
 *
 * <ul>
 *   <li><b>"Which pills can I take for a headache?"</b>: deterministic. Every pain reliever in the catalogue is checked
 *       against the record; the card shows the riskiest group, the prompt gets every verdict.</li>
 *   <li><b>A typo or a description</b> ("бруфн", "апчето за шеќер што го пијам"): the INTENT model picks one product
 *       id from the closed catalogue, or none. The pick is validated against the catalogue and then checked by the
 *       rules like any named drug: the model only recognises, it never decides.</li>
 * </ul>
 */
final class DrugResolver {

    private static final Logger log = LoggerFactory.getLogger(DrugResolver.class);

    /** How the drug was found, for the prompt and the meta. */
    enum How { NAMED, PAIN_OPTIONS, TYPO, AI }

    record Resolution(String productId, How how, List<DrugCheckResult> options) {
        static Resolution named(String id) { return new Resolution(id, How.NAMED, List.of()); }
    }

    /** Complaints people self-treat with an over-the-counter pain reliever. */
    static final List<String> HEADACHE = List.of("главобол", "глава ме боли", "ме боли глава", "боли главата", "мигрен",
            "забобол", "боли заб", "температур", "треска", "glavobol", "glava me boli");
    static final List<String> PAIN = List.of("болка", "болки", "болат", "боли");
    static final List<String> MEDICINE = List.of("апч", "таблет", "хапч", "пилул", "лекот", "лекови", "лек ", "лек?", "капсул", "сируп", "кесич",
            "шумлив", "капки", "аналгет", "против болк", "tablet", "apce", "apč", "hapce", "lek ");
    /** Asking what to take (not why it hurts). */
    static final List<String> TAKE = List.of("да земам", "да пијам", "земам", "пијам", "смеам", "препорач", "против",
            "da zemam", "smeam", "protiv");
    /** Over-the-counter pain relievers of the catalogue, checked together for "which can I take?". */
    static final List<String> PAIN_RELIEVERS = List.of("nsaid", "brufen", "nurofen", "aspirin", "kafetin", "analgin",
            "panadol", "panosen");

    private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*\"([a-z0-9_]+)\"");
    private static final int AI_MAX_TOKENS = 60;

    private DrugResolver() {}

    /**
     * "Кои апчиња за главоболка можам да земам?": a pain-relief question without a drug name. Headache or fever with a
     * medicine word or a take-verb; any other pain only with a medicine word. Abdominal and chest pain never: those
     * are symptoms to assess (red flags, excluded diagnoses), not a painkiller choice.
     */
    static boolean asksForPainRelief(String message) {
        String t = Intents.norm(message);
        if (Intents.abdominal(message) || Intents.any(t, Intents.CHEST)) return false;
        boolean medicine = Intents.any(t, MEDICINE);
        if (Intents.any(t, HEADACHE)) return medicine || Intents.any(t, TAKE);
        return Intents.any(t, PAIN) && medicine;
    }

    /**
     * Talks about a medicine ("апчето", "лекот") without a name the graph or the typo match recognised. Take-verbs
     * alone ("колку вода смеам да пијам?") never ask the model: no extra call, and no wait if the model is down.
     */
    static boolean mentionsAMedicine(String message) {
        return Intents.any(Intents.norm(message), MEDICINE);
    }

    /** Every pain reliever checked against the record, riskiest first (avoid → caution → ok). */
    static List<DrugCheckResult> painOptions(DrugCheckService drugs) {
        List<DrugCheckResult> out = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (String id : PAIN_RELIEVERS) {
            DrugCheckResult r = drugs.check(id);
            if (r == null || r.product() == null || !seen.add(r.product().id())) continue;
            out.add(r);
        }
        out.sort(Comparator.comparingInt(r -> rank(r.status())));
        return out;
    }

    /**
     * Deterministic typo match before any model: a word within edit distance 1 (2 for brands of 7+ letters) of exactly
     * one brand, same first letter ("нурофн" → Нурофен, "brufn" → Бруфен). Multi-word brands match on their first
     * word and resolve to the plain product ("панадл" → Панадол, not Панадол Екстра).
     */
    static Optional<String> typoPick(DrugCheckService drugs, String message) {
        java.util.Map<String, DrugCheckService.ProductHit> byWord = new java.util.LinkedHashMap<>();
        for (DrugCheckService.ProductHit p : drugs.catalogue()) {
            List<String> w = MkText.tokens(p.brand());
            if (w.isEmpty() || w.getFirst().length() < 5) continue;
            byWord.merge(w.getFirst(), p, (a, b) -> a.brand().length() <= b.brand().length() ? a : b);
        }
        Set<String> hits = new LinkedHashSet<>();
        for (String t : MkText.tokens(message)) {
            if (t.length() < 4) continue;
            for (var e : byWord.entrySet()) {
                String brand = e.getKey();
                if (t.equals(brand) || t.charAt(0) != brand.charAt(0)) continue;
                int max = brand.length() >= 7 ? 2 : 1;
                if (Math.abs(t.length() - brand.length()) <= max && distance(t, brand) <= max) hits.add(e.getValue().id());
            }
        }
        return hits.size() == 1 ? Optional.of(hits.iterator().next()) : Optional.empty();
    }

    /** Optimal string alignment distance (Levenshtein + adjacent transposition). */
    static int distance(String a, String b) {
        int[][] d = new int[a.length() + 1][b.length() + 1];
        for (int i = 0; i <= a.length(); i++) d[i][0] = i;
        for (int j = 0; j <= b.length(); j++) d[0][j] = j;
        for (int i = 1; i <= a.length(); i++) {
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[a.length()][b.length()];
    }

    /** The model's pick from the closed catalogue, or empty. Never throws. */
    static Optional<String> aiPick(ModelRouter router, DrugCheckService drugs, List<Fact> facts, String message) {
        try {
            List<DrugCheckService.ProductHit> catalogue = drugs.catalogue();
            if (catalogue.isEmpty()) return Optional.empty();
            Set<String> ids = new LinkedHashSet<>();
            StringBuilder list = new StringBuilder();
            for (DrugCheckService.ProductHit p : catalogue) {
                ids.add(p.id());
                list.append("- ").append(p.id()).append(": ").append(p.brand());
                if (p.form() != null && !p.form().isBlank()) list.append(" (").append(p.form()).append(")");
                list.append('\n');
            }
            StringBuilder therapy = new StringBuilder();
            for (Fact f : facts) {
                if (!"therapy".equals(f.kind())) continue;
                therapy.append("- ").append(f.label());
                if (f.dose() != null) therapy.append(", ").append(f.dose());
                if (f.schedule() != null) therapy.append(", ").append(f.schedule());
                if (f.detail() != null) therapy.append(" — ").append(f.detail());
                therapy.append('\n');
            }
            String system = """
                    You map a patient's message to ONE medicine from a closed catalogue. The patient writes Macedonian, \
                    in Cyrillic or Latin, often with typos, or describes the medicine instead of naming it \
                    ("апчето за шеќер", "апчето за притисок што го пијам наутро").
                    Rules:
                    - Answer only with JSON: {"id": "<catalogue id>"} or {"id": "none"}.
                    - Misspellings and Latin script are expected: "нурофн", "nurofn", "нурофем" → nurofen;                     "brufn", "бруфенот" → brufen; "панадолот" → panadol.
                    - Choose an id only when the message clearly names (even misspelled) or clearly describes exactly one \
                    catalogue medicine. A description by purpose or timing matches the patient's own therapy listed below.
                    - Colour, shape or size alone is never enough: there is no appearance data. Answer none.
                    - If two or more medicines fit, or none does, answer none. Never guess.

                    CATALOGUE (id: brand):
                    """ + list + "\nPATIENT'S THERAPY:\n" + (therapy.isEmpty() ? "none\n" : therapy);
            LlmResult res = router.complete(Route.INTENT, new LlmRequest(system, List.of(LlmMessage.user(message)),
                    AI_MAX_TOKENS, true, null, null));
            if (res == null || res.text() == null || "scripted".equals(res.provider()) || "none".equals(res.provider())) {
                return Optional.empty();
            }
            Matcher m = ID.matcher(res.text().toLowerCase(Locale.ROOT));
            String id = m.find() ? m.group(1) : null;
            if (id == null || !ids.contains(id)) {             // the closed list is the rule: no invented drugs
                log.info("Drug mention not resolved ({}): {}", res.provider(), abbreviate(res.text()));
                return Optional.empty();
            }
            log.info("Drug mention resolved by {} → {}", res.provider(), id);
            return Optional.of(id);
        } catch (RuntimeException e) {
            log.warn("AI drug resolution failed: {}", e.toString());
            return Optional.empty();
        }
    }

    /** Prompt section: every pain reliever's verdict, so the answer can say which to avoid and which is safer. */
    static String optionsSection(List<DrugCheckResult> options) {
        StringBuilder sb = new StringBuilder("## ЛЕКОВИ ПРОТИВ БОЛКА, ПРОВЕРЕНИ ЗА ПАЦИЕНТОТ (конечно — не противречете)\n");
        for (DrugCheckResult r : options) {
            sb.append("- ").append(r.product().brand()).append(": ").append(ChatOrchestrator.statusLabel(r.status()));
            if (r.findings() != null && !r.findings().isEmpty() && r.findings().getFirst().title() != null) {
                sb.append(" — ").append(r.findings().getFirst().title());
            }
            sb.append('\n');
        }
        sb.append("""
                Пациентот прашува кој лек против болка смее да го земе. Кажете кои да ги избегнува и зошто (најважната \
                причина), и која е побезбедната опција. Не давајте доза. Кажете еднаш дека изборот треба да го потврди \
                фармацевт или матичниот лекар, а при силна, ненадејна или поинаква главоболка веднаш да се јави кај лекар.
                """);
        return sb.toString();
    }

    static String aiNote(DrugCheckResult drug) {
        return "Пациентот не го напиша точното име на лекот; системот го препозна како „" + drug.product().brand()
                + "“. Почнете со „Претпоставувам дека мислите на " + drug.product().brand()
                + "“ и замолете да ве поправи ако не е тоа.\n";
    }

    private static String abbreviate(String s) {
        String t = s.replaceAll("\\s+", " ").strip();
        return t.length() > 120 ? t.substring(0, 120) + "…" : t;
    }

    static int rank(String status) {
        return switch (status == null ? "" : status) {
            case "avoid" -> 0;
            case "caution" -> 1;
            case "ok" -> 2;
            default -> 3;
        };
    }
}
