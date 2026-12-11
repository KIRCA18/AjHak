package mk.ajhak.zdravje.api;

import java.util.List;

public record DrugCheckResult(String query, Product product, String status, List<DrugFinding> findings,
                              List<Alternative> alternatives, Graph graph) {
    public record Product(String id, String brand, String form, List<Ingredient> ingredients) {}
    public record Ingredient(String id, String name) {}
    public record Alternative(String productId, String brand, String note) {}
    public record Graph(List<GraphNode> nodes, List<GraphEdge> edges) {}
    public record GraphNode(String id, String label, String kind) {}
    public record GraphEdge(String from, String to, String kind, String label) {}
}
