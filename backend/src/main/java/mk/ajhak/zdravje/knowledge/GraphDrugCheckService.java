package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.DrugCheckResult;
import mk.ajhak.zdravje.api.DrugCheckResult.Alternative;
import mk.ajhak.zdravje.api.DrugCheckResult.Graph;
import mk.ajhak.zdravje.api.DrugCheckResult.GraphEdge;
import mk.ajhak.zdravje.api.DrugCheckResult.GraphNode;
import mk.ajhak.zdravje.api.DrugFinding;
import mk.ajhak.zdravje.api.DrugFinding.PatientFactRef;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.Lab;
import mk.ajhak.zdravje.knowledge.MedicationGraph.Ingredient;
import mk.ajhak.zdravje.knowledge.MedicationGraph.Product;
import mk.ajhak.zdravje.knowledge.MedicationGraph.Ref;
import mk.ajhak.zdravje.knowledge.MedicationGraph.Rule;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Deterministic drug check: product → ingredients → classes (+ parents), every rule evaluated against the patient's
 * facts and latest labs. "Vezilka speaks, the rules decide."
 */
@Service
public class GraphDrugCheckService implements DrugCheckService {

    private final MedicationGraph graph;
    private final PatientRecordService patient;

    public GraphDrugCheckService(MedicationGraph graph, PatientRecordService patient) {
        this.graph = graph;
        this.patient = patient;
    }

    /**
     * The drug the card should show. With several drugs in one message the riskiest one wins (avoid → caution → ok,
     * then the first mentioned), so "Бруфен или Панадол?" is never answered with Панадол's "ok" alone.
     */
    @Override
    public Optional<String> detectMention(String text) {
        if (text == null || text.isBlank()) return Optional.empty();
        return riskiestMention(text, true).map(Product::id);
    }

    /**
     * Ingredients that are also lab values: "Колку ми е калиумот?" asks about a lab result, not a supplement, so the
     * bare ingredient name counts as a drug mention only next to a drug cue ("таблети", "додаток", "да земам" …).
     */
    static final Set<String> LAB_ANALYTES = Set.of("potassium", "magnesium");
    private static final List<String> DRUG_CUES = List.of("таблет", "додат", "додаток", "лек", "сируп", "капсул", "шумлив",
            "земам", "земе", "пијам", "пие", "смеам", "смее", "препиш", "аптек", "фармацевт", "суплемент", "ампул", "инјекц");

    static boolean labOnlyMention(MedicationGraph.Mention m, List<String> tokens) {
        if (!MedicationGraph.Name.INGREDIENT.equals(m.name().kind()) || !LAB_ANALYTES.contains(m.name().targetId())) return false;
        for (String t : tokens) {
            if (t.equals("ли")) return false; // "Може ли магнезиум?", "Смеам ли калиум?"
            for (String cue : DRUG_CUES) if (t.startsWith(cue)) return false;
        }
        return true;
    }

    private Optional<Product> riskiestMention(String text, boolean skipLabOnly) {
        Product best = null;
        int bestRank = Integer.MAX_VALUE;
        List<String> tokens = MkText.tokens(text);
        for (MedicationGraph.Mention m : graph.detectAll(text)) {
            if (skipLabOnly && labOnlyMention(m, tokens)) continue;
            Optional<Product> p = byName(m.name());
            if (p.isEmpty()) continue;
            int rank = statusRank(evaluate(p.get()).status);
            if (rank < bestRank) {
                best = p.get();
                bestRank = rank;
            }
        }
        return Optional.ofNullable(best);
    }

    private Optional<Product> byName(MedicationGraph.Name n) {
        return switch (n.kind()) {
            case MedicationGraph.Name.PRODUCT -> graph.product(n.targetId());
            case MedicationGraph.Name.INGREDIENT -> graph.ingredient(n.targetId()).map(GraphDrugCheckService::pseudo);
            default -> byClassId(n.targetId());
        };
    }

    private Optional<Product> byClassId(String classId) {
        return graph.drugClass(classId).flatMap(c -> {
            List<String> members = graph.members(c.id());
            return members.isEmpty() ? Optional.<Product>empty()
                    : Optional.of(new Product(c.id(), MedicationGraph.displayName(c), List.of(), members,
                            "група на лекови", null, null));
        });
    }

    static int statusRank(String status) {
        return switch (status == null ? "" : status) {
            case "avoid" -> 0;
            case "caution" -> 1;
            case "ok" -> 2;
            default -> 3;
        };
    }

    @Override
    public List<ProductHit> search(String prefix) {
        return graph.search(prefix, 8).stream().map(p -> new ProductHit(p.id(), p.brand(), p.form())).toList();
    }

    @Override
    public DrugCheckResult check(String query) {
        String q = query == null ? "" : query.trim();
        Optional<Product> product = resolve(q);
        if (product.isEmpty()) {
            return new DrugCheckResult(q, null, "unknown", List.of(), List.of(), new Graph(List.of(), List.of()));
        }
        Evaluation ev = evaluate(product.get());
        List<Alternative> alts = ("avoid".equals(ev.status) || "caution".equals(ev.status))
                ? alternatives(product.get(), ev) : List.of();
        return new DrugCheckResult(q, toDto(product.get()), ev.status, ev.findings, alts,
                new Graph(List.copyOf(ev.nodes.values()), ev.edges));
    }

    // ---------------------------------------------------------------- resolution

    Optional<Product> resolve(String q) {
        if (q.isEmpty()) return Optional.empty();
        String lower = q.toLowerCase(Locale.ROOT);
        Optional<Product> byId = graph.product(lower);
        if (byId.isPresent()) return byId;
        Optional<Ingredient> ingById = graph.ingredient(lower);
        if (ingById.isPresent()) return Optional.of(pseudo(ingById.get()));
        Optional<Product> classById = byClassId(lower);
        if (classById.isPresent()) return classById;
        return riskiestMention(q, false); // an explicit drug check: "калиум" means the supplement
    }

    /** An ingredient asked about directly ("ибупрофен") is checked as a single-ingredient pseudo-product. */
    static Product pseudo(Ingredient i) {
        String name = MedicationGraph.displayName(i);
        String brand = name.isEmpty() ? i.id() : Character.toUpperCase(name.charAt(0)) + name.substring(1);
        return new Product(i.id(), brand, List.of(), List.of(i.id()), "активна супстанција", null, null);
    }

    private DrugCheckResult.Product toDto(Product p) {
        List<DrugCheckResult.Ingredient> ings = p.ingredientIds().stream()
                .map(id -> new DrugCheckResult.Ingredient(id,
                        graph.ingredient(id).map(MedicationGraph::displayName).orElse(id)))
                .toList();
        return new DrugCheckResult.Product(p.id(), p.brand(), p.form(), ings);
    }

    // ---------------------------------------------------------------- evaluation

    static final class Evaluation {
        String status;
        final List<DrugFinding> findings = new ArrayList<>();
        final Map<String, GraphNode> nodes = new LinkedHashMap<>();
        final List<GraphEdge> edges = new ArrayList<>();
        final Set<String> edgeKeys = new HashSet<>();
        Set<String> ingredientIds;
        Set<String> classIds;

        void node(String id, String label, String kind) {
            nodes.putIfAbsent(id, new GraphNode(id, label, kind));
        }

        void edge(String from, String to, String kind, String label) {
            if (edgeKeys.add(from + "|" + to + "|" + kind + "|" + label)) edges.add(new GraphEdge(from, to, kind, label));
        }
    }

    Evaluation evaluate(Product p) {
        Evaluation ev = new Evaluation();
        String productNode = "product:" + p.id();
        ev.node(productNode, p.brand(), "product");

        ev.ingredientIds = new LinkedHashSet<>(p.ingredientIds());
        ev.classIds = new LinkedHashSet<>();
        for (String ingId : p.ingredientIds()) {
            String ingNode = "ing:" + ingId;
            ev.node(ingNode, graph.ingredient(ingId).map(MedicationGraph::displayName).orElse(ingId), "ingredient");
            ev.edge(productNode, ingNode, "contains", "содржи");
            Ingredient ing = graph.ingredient(ingId).orElse(null);
            if (ing == null) continue;
            for (String c : ing.classIds()) {
                Set<String> chain = new LinkedHashSet<>();
                graph.addWithParents(c, chain);
                String prev = ingNode;
                for (String cls : chain) {
                    ev.node("class:" + cls, graph.drugClass(cls).map(MedicationGraph.DrugClass::name).orElse(cls), "class");
                    ev.edge(prev, "class:" + cls, "is_a", "припаѓа на");
                    prev = "class:" + cls;
                }
                ev.classIds.addAll(chain);
            }
        }

        List<Fact> facts = patient.facts();
        Set<String> seen = new HashSet<>();
        for (Rule r : graph.rules()) {
            if (r.subject() == null || r.target() == null) continue;
            String subjectNode = subjectNode(r.subject(), ev);
            if (subjectNode == null) continue;
            String type = r.type() == null ? "" : r.type();
            Ref t = r.target();
            String tk = t.kind() == null ? "" : t.kind();

            if ("lab".equals(tk)) {
                latestLab(t.code()).filter(l -> compare(l.value(), t.op(), t.value())).ifPresent(l -> {
                    String labNode = "lab:" + l.code();
                    ev.node(labNode, labLabel(l), "lab");
                    addFinding(ev, seen, r, new PatientFactRef(null, "lab", labLabel(l), l.sourceDocId()), subjectNode, labNode);
                });
                continue;
            }
            for (Fact f : facts) {
                if (!targetMatches(type, t, tk, f, ev)) continue;
                String factNode = "fact:" + f.id();
                ev.node(factNode, f.label(), nodeKind(f.kind()));
                addFinding(ev, seen, r, ref(f), subjectNode, factNode);
            }
        }

        // implicit allergy check: any ingredient/class of the product matching an allergy fact
        for (Fact f : facts) {
            if (!"allergy".equals(f.kind())) continue;
            boolean hit = (f.classId() != null && ev.classIds.contains(f.classId()))
                    || (f.ingredientId() != null && ev.ingredientIds.contains(f.ingredientId()));
            if (!hit) continue;
            boolean already = ev.findings.stream().anyMatch(x -> "allergy".equals(x.type())
                    && f.id().equals(x.patientFact().factId()));
            if (already) continue;
            String subj = f.classId() != null && ev.classIds.contains(f.classId()) ? "class:" + f.classId() : "ing:" + f.ingredientId();
            String factNode = "fact:" + f.id();
            ev.node(factNode, f.label(), "allergy");
            Rule implicit = new Rule("ALLERGY-" + f.id(), "allergy", null, null, "high",
                    "Забележана алергија: " + f.label(),
                    "Во вашиот картон е запишана алергија („" + f.label() + "“). Овој лек содржи супстанција од истата група "
                            + "и може да предизвика алергиска реакција. Не го земајте и кажете му на лекарот или фармацевтот за алергијата.",
                    "Не смеете да го земате овој лек",
                    "Не смеете да го земате лекот ако сте алергични на некоја од состојките или на сродни лекови.");
            addFinding(ev, seen, implicit, ref(f), subj, factNode);
        }

        // the patient's own therapy: show it as such
        for (Fact f : facts) {
            if ("therapy".equals(f.kind()) && f.ingredientId() != null && ev.ingredientIds.contains(f.ingredientId())) {
                String factNode = "fact:" + f.id();
                ev.node(factNode, f.label(), "therapy");
                ev.edge(productNode, factNode, "ok", "ваша тековна терапија");
            }
        }

        ev.findings.sort(Comparator.comparingInt(x -> severityRank(x.severity())));
        boolean high = ev.findings.stream().anyMatch(x -> "high".equals(x.severity()));
        boolean moderate = ev.findings.stream().anyMatch(x -> "moderate".equals(x.severity()));
        ev.status = high ? "avoid" : moderate ? "caution" : "ok";

        if (ev.findings.isEmpty()) {
            for (Fact f : facts) {
                if (!"diagnosis".equals(f.kind())) continue;
                String factNode = "fact:" + f.id();
                ev.node(factNode, f.label(), "diagnosis");
                ev.edge(productNode, factNode, "ok", "без познат конфликт");
            }
        }
        return ev;
    }

    private String subjectNode(Ref s, Evaluation ev) {
        if ("ingredient".equals(s.kind()) && ev.ingredientIds.contains(s.id())) return "ing:" + s.id();
        if ("class".equals(s.kind()) && ev.classIds.contains(s.id())) return "class:" + s.id();
        return null;
    }

    private boolean targetMatches(String ruleType, Ref t, String tk, Fact f, Evaluation ev) {
        if ("allergy".equals(ruleType)) {
            if (!"allergy".equals(f.kind())) return false;
            if ("class".equals(tk)) return t.id() != null && t.id().equals(f.classId());
            if ("ingredient".equals(tk)) return t.id() != null && t.id().equals(f.ingredientId());
            return false;
        }
        switch (tk) {
            case "diagnosis" -> {
                return "diagnosis".equals(f.kind()) && f.code() != null && t.code() != null
                        && f.code().toUpperCase(Locale.ROOT).startsWith(t.code().toUpperCase(Locale.ROOT));
            }
            case "ingredient" -> {
                return "therapy".equals(f.kind()) && t.id() != null && t.id().equals(f.ingredientId())
                        && !ev.ingredientIds.contains(f.ingredientId()); // no self-interaction
            }
            case "class" -> {
                return "therapy".equals(f.kind()) && f.ingredientId() != null && t.id() != null
                        && !ev.ingredientIds.contains(f.ingredientId())
                        && graph.classClosure(f.ingredientId()).contains(t.id());
            }
            default -> {
                return false;
            }
        }
    }

    private void addFinding(Evaluation ev, Set<String> seen, Rule r, PatientFactRef ref, String from, String to) {
        if (!seen.add(r.id() + "|" + (ref.factId() != null ? ref.factId() : ref.label()))) return;
        String severity = r.severity() == null ? "moderate" : r.severity();
        ev.findings.add(new DrugFinding(r.id(), r.type(), severity, r.title(), r.explanation(), ref,
                r.leafletSection(), r.leafletQuote()));
        String kind = switch (severity) {
            case "high" -> "conflicts";
            case "moderate" -> "caution";
            default -> "ok";
        };
        ev.edge(from, to, kind, r.title());
    }

    private Optional<Lab> latestLab(String code) {
        if (code == null) return Optional.empty();
        return patient.profile().labs().stream().filter(l -> code.equalsIgnoreCase(l.code()))
                .max(Comparator.comparing(Lab::date));
    }

    static boolean compare(double v, String op, Double ref) {
        if (ref == null || op == null) return false;
        return switch (op.trim()) {
            case "<" -> v < ref;
            case "<=" -> v <= ref;
            case ">" -> v > ref;
            case ">=" -> v >= ref;
            case "=", "==" -> v == ref;
            default -> false;
        };
    }

    private static String labLabel(Lab l) {
        return l.name() + ": " + JsonPatientRecordService.num(l.value()) + " " + l.unit() + " (" + l.date() + ")";
    }

    private static PatientFactRef ref(Fact f) {
        return new PatientFactRef(f.id(), f.kind(), f.label(), f.sourceDocId());
    }

    private static String nodeKind(String factKind) {
        return switch (factKind == null ? "" : factKind) {
            case "diagnosis", "therapy", "allergy" -> factKind;
            default -> "diagnosis";
        };
    }

    static int severityRank(String s) {
        return switch (s == null ? "" : s) {
            case "high" -> 0;
            case "moderate" -> 1;
            default -> 2;
        };
    }

    // ---------------------------------------------------------------- alternatives

    private List<Alternative> alternatives(Product queried, Evaluation ev) {
        List<Alternative> out = new ArrayList<>();
        Set<String> used = new HashSet<>();
        used.add(queried.id());
        for (MedicationGraph.Alternative a : graph.alternatives()) {
            if (a.forClassId() == null || !ev.classIds.contains(a.forClassId()) || !used.add(a.productId())) continue;
            Optional<Product> alt = graph.product(a.productId());
            if (alt.isEmpty()) continue;
            Evaluation altEv = evaluate(alt.get());
            if ("avoid".equals(altEv.status)) continue;
            String note = a.note() == null ? "" : a.note();
            if ("caution".equals(altEv.status)) {
                String why = altEv.findings.stream().filter(x -> !"low".equals(x.severity())).map(DrugFinding::title)
                        .findFirst().orElse("");
                note = (note + " Внимание: и за овој лек постои претпазливост" + (why.isEmpty() ? "" : " – " + why) + ".").trim();
            }
            out.add(new Alternative(alt.get().id(), alt.get().brand(), note));
        }
        return out;
    }
}
