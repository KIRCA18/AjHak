package mk.ajhak.zdravje.api;

import java.util.List;

public record JournalEntry(String id, String ts, String kind, String text, String source,
                           List<Attachment> attachments, Measurements measurements) {
    public record Attachment(String url, String kind) {}
    public record Measurements(Integer systolic, Integer diastolic, Integer pulse, Double weightKg, Double glucoseMmol) {}
}
