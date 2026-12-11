package mk.ajhak.zdravje.knowledge;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Medication knowledge graph loaded from {@code classpath:data/medications.json}: products → ingredients → classes. */
@Component
public class MedicationGraph {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DrugClass(String id, String name, String parentId) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Ingredient(String id, String name, String latin, List<String> classIds) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Product(String id, String brand, List<String> aliases, List<String> ingredientIds, String form,
                          Boolean otc, String leaflet) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Ref(String kind, String id, String code, String op, Double value) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Rule(String id, String type, Ref subject, Ref target, String severity, String title,
                       String explanation, String leafletSection, String leafletQuote) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Alternative(String forClassId, String productId, String note) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Data(List<DrugClass> classes, List<Ingredient> ingredients, List<Product> products, List<Rule> rules,
                List<Alternative> alternatives) {}

    /** A searchable surface form (brand, alias, ingredient name, class name) → product, ingredient or class. */
    record Name(String targetId, String kind, String surface, List<String> tokens) {
        static final String PRODUCT = "product", INGREDIENT = "ingredient", CLASS = "class";

        boolean product() {
            return PRODUCT.equals(kind);
        }

        int kindRank() {
            return PRODUCT.equals(kind) ? 0 : INGREDIENT.equals(kind) ? 1 : 2;
        }
    }

    /** A name found in a text, with its token span. */
    record Mention(Name name, int pos) {
        int end() {
            return pos + name.tokens().size();
        }
    }

    /**
     * Umbrella classes whose name promises more than the graph holds ("минерални додатоци" would resolve to magnesium
     * only and miss potassium; "аналгетици" would resolve to paracetamol only and miss the NSAIDs; "антихистаминици"
     * or "лекови против кашлица" would vouch for a whole group from one member): not searchable.
     */
    private static final Set<String> UNSEARCHABLE_CLASSES = Set.of("analgesic_antipyretic", "mineral_supplements",
            "antitussives", "antihistamines", "beta_lactamase_inhibitors");

    private final Map<String, DrugClass> classes = new LinkedHashMap<>();
    private final Map<String, Ingredient> ingredients = new LinkedHashMap<>();
    private final Map<String, Product> products = new LinkedHashMap<>();
    private final List<Rule> rules;
    private final List<Alternative> alternatives;
    private final List<Name> names = new ArrayList<>();

    @Autowired
    public MedicationGraph(JsonMapper mapper) {
        this(mapper, new ClassPathResource("data/medications.json"));
    }

    public MedicationGraph(JsonMapper mapper, Resource resource) {
        Data d;
        try (InputStream in = resource.getInputStream()) {
            d = mapper.readValue(in, Data.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read medications " + resource, e);
        }
        nz(d.classes()).forEach(c -> classes.put(c.id(), c));
        nz(d.ingredients()).forEach(i -> ingredients.put(i.id(), new Ingredient(i.id(), i.name(), i.latin(), nz(i.classIds()))));
        nz(d.products()).forEach(p -> products.put(p.id(), new Product(p.id(), p.brand(), nz(p.aliases()),
                nz(p.ingredientIds()), p.form(), p.otc(), p.leaflet())));
        this.rules = List.copyOf(nz(d.rules()));
        this.alternatives = List.copyOf(nz(d.alternatives()));

        for (Product p : products.values()) {
            addName(p.id(), Name.PRODUCT, p.brand());
            p.aliases().forEach(a -> addName(p.id(), Name.PRODUCT, a));
        }
        for (Ingredient i : ingredients.values()) {
            addName(i.id(), Name.INGREDIENT, displayName(i));
            if (i.latin() != null) addName(i.id(), Name.INGREDIENT, i.latin());
        }
        // class names ("пеницилин" → Пеницилини, "НСАИЛ", "кортикостероиди"), checked as a group of their members
        for (DrugClass c : classes.values()) {
            if (!UNSEARCHABLE_CLASSES.contains(c.id()) && !members(c.id()).isEmpty()) {
                addName(c.id(), Name.CLASS, displayName(c));
            }
        }
    }

    private static <T> List<T> nz(List<T> l) {
        return l == null ? List.of() : l;
    }

    private void addName(String id, String kind, String surface) {
        if (surface == null || surface.isBlank()) return;
        List<String> toks = MkText.tokens(surface);
        if (toks.isEmpty()) return;
        names.add(new Name(id, kind, surface, toks));
    }

    /** Class name without the parenthesised remark: "Пеницилини (бета-лактамски антибиотици)" → "Пеницилини". */
    public static String displayName(DrugClass c) {
        String n = c.name() == null ? c.id() : c.name();
        int p = n.indexOf('(');
        return (p > 0 ? n.substring(0, p) : n).trim();
    }

    /** Ingredients that belong to a class (directly or through a child class). */
    public List<String> members(String classId) {
        List<String> out = new ArrayList<>();
        for (Ingredient i : ingredients.values()) if (classClosure(i.id()).contains(classId)) out.add(i.id());
        return out;
    }

    /** Ingredient name without the parenthesised remark: "калиум (калиум хлорид …)" → "калиум". */
    public static String displayName(Ingredient i) {
        String n = i.name() == null ? i.id() : i.name();
        int p = n.indexOf('(');
        return (p > 0 ? n.substring(0, p) : n).trim();
    }

    public Optional<Product> product(String id) {
        return Optional.ofNullable(products.get(id));
    }

    public Optional<Ingredient> ingredient(String id) {
        return Optional.ofNullable(ingredients.get(id));
    }

    public Optional<DrugClass> drugClass(String id) {
        return Optional.ofNullable(classes.get(id));
    }

    public List<Product> products() {
        return List.copyOf(products.values());
    }

    public List<Rule> rules() {
        return rules;
    }

    public List<Alternative> alternatives() {
        return alternatives;
    }

    /** Classes of an ingredient including all ancestor classes (follows parentId, cycle-safe). */
    public Set<String> classClosure(String ingredientId) {
        Set<String> out = new LinkedHashSet<>();
        Ingredient ing = ingredients.get(ingredientId);
        if (ing == null) return out;
        for (String c : ing.classIds()) addWithParents(c, out);
        return out;
    }

    void addWithParents(String classId, Set<String> out) {
        String c = classId;
        while (c != null && out.add(c)) {
            DrugClass dc = classes.get(c);
            c = dc == null ? null : dc.parentId();
        }
    }

    /**
     * Finds a product (preferred) or ingredient mentioned in free text. The longest match wins (most tokens, then
     * longest surface), products beat ingredients on ties, then the earliest position.
     */
    public Optional<Name> detect(String text) {
        List<String> toks = MkText.tokens(text);
        if (toks.isEmpty()) return Optional.empty();
        Name best = null;
        int bestPos = Integer.MAX_VALUE;
        for (Name n : names) {
            int pos = MkText.findPhrase(toks, n.tokens());
            if (pos < 0) continue;
            if (best == null || better(n, pos, best, bestPos)) {
                best = n;
                bestPos = pos;
            }
        }
        return Optional.ofNullable(best);
    }

    private static boolean better(Name n, int pos, Name best, int bestPos) {
        if (n.tokens().size() != best.tokens().size()) return n.tokens().size() > best.tokens().size();
        int nl = String.join(" ", n.tokens()).length(), bl = String.join(" ", best.tokens()).length();
        if (nl != bl) return nl > bl;
        if (n.kindRank() != best.kindRank()) return n.kindRank() < best.kindRank();
        return pos < bestPos;
    }

    /**
     * Every distinct drug mentioned in a text ("Бруфен или Панадол?" → both), in order of appearance. A name inside a
     * longer match is dropped ("Кафетин" inside "Кафетин Колд"); one entry per target.
     */
    public List<Mention> detectAll(String text) {
        List<String> toks = MkText.tokens(text);
        if (toks.isEmpty()) return List.of();
        List<Mention> found = new ArrayList<>();
        for (Name n : names) {
            int pos = MkText.findPhrase(toks, n.tokens());
            if (pos >= 0) found.add(new Mention(n, pos));
        }
        // longest (then most specific kind) first, so contained shorter names can be dropped
        found.sort(Comparator.comparingInt((Mention m) -> -m.name().tokens().size())
                .thenComparingInt(m -> -String.join(" ", m.name().tokens()).length())
                .thenComparingInt(m -> m.name().kindRank()));
        List<Mention> kept = new ArrayList<>();
        Set<String> targets = new LinkedHashSet<>();
        for (Mention m : found) {
            boolean inside = kept.stream().anyMatch(k -> m.pos() >= k.pos() && m.end() <= k.end());
            if (inside || !targets.add(m.name().kind() + ":" + m.name().targetId())) continue;
            kept.add(m);
        }
        kept.sort(Comparator.comparingInt(Mention::pos));
        return kept;
    }

    /** Autocomplete: products whose brand or alias (or any word of it) starts with the normalized prefix. */
    public List<Product> search(String prefix, int limit) {
        String q = MkText.normalize(prefix == null ? "" : prefix);
        if (q.isEmpty()) return products.values().stream().limit(limit).toList();
        Map<String, Integer> rank = new LinkedHashMap<>();
        for (Name n : names) {
            if (!n.product()) continue;
            String norm = String.join(" ", n.tokens());
            int r;
            if (norm.startsWith(q)) r = n.surface().equals(products.get(n.targetId()).brand()) ? 0 : 1;
            else if (n.tokens().stream().anyMatch(t -> t.startsWith(q)) || norm.contains(" " + q)) r = 2;
            else continue;
            rank.merge(n.targetId(), r, Math::min);
        }
        return rank.entrySet().stream()
                .sorted(Comparator.comparingInt(Map.Entry<String, Integer>::getValue))
                .limit(limit)
                .map(e -> products.get(e.getKey()))
                .toList();
    }
}
