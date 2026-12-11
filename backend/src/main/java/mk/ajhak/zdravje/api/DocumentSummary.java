package mk.ajhak.zdravje.api;

public record DocumentSummary(String id, String type, String typeLabel, String title, String date,
                              String institution, String author, String origin) {}
