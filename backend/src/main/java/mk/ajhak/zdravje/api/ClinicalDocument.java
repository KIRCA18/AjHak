package mk.ajhak.zdravje.api;

public record ClinicalDocument(String id, String type, String typeLabel, String title, String date,
                               String institution, String author, String origin, String content) {
    public DocumentSummary summary() {
        return new DocumentSummary(id, type, typeLabel, title, date, institution, author, origin);
    }
}
