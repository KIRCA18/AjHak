package mk.ajhak.zdravje.api;

public record DoctorAlert(String id, String createdAt, String priority, String kind, String title, String summary,
                          String triggeredBy, String matchedText, Vitals vitals, boolean acknowledged,
                          String acknowledgedAt, String briefId) {
    public record Vitals(Double glucoseMmol, String glucoseTrend) {}
}
