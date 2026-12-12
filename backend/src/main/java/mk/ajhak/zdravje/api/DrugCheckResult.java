package mk.ajhak.zdravje.api;

import java.util.List;

/**
 * {@code sexNotes}: how the drug is known to act differently for the patient's sex (openFDA label statements, share of
 * women in the label's trials, AwareDX adverse-event signals). Informational: they never change {@code status}.
 */
public record DrugCheckResult(String query, Product product, String status, List<DrugFinding> findings,
                              List<Alternative> alternatives, Graph graph, List<SexNote> sexNotes) {
    public record Product(String id, String brand, String form, List<Ingredient> ingredients) {}
    public record Ingredient(String id, String name) {}
    public record Alternative(String productId, String brand, String note) {}
    public record Graph(List<GraphNode> nodes, List<GraphEdge> edges) {}
    public record GraphNode(String id, String label, String kind) {}
    public record GraphEdge(String from, String to, String kind, String label) {}
    public record SexNote(String text, Source source) {}

    public DrugCheckResult(String query, Product product, String status, List<DrugFinding> findings,
                           List<Alternative> alternatives, Graph graph) {
        this(query, product, status, findings, alternatives, graph, List.of());
    }
}
