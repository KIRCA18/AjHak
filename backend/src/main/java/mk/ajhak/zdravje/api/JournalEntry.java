package mk.ajhak.zdravje.api;

import java.util.List;

public record JournalEntry(String id, String ts, String kind, String text, String source,
                           List<Attachment> attachments, Measurements measurements) {
    /** {@code text} is what OCR read from an image (null otherwise). */
    public record Attachment(String url, String kind, String text) {
        public Attachment(String url, String kind) { this(url, kind, null); }
    }
    public record Measurements(Integer systolic, Integer diastolic, Integer pulse, Double weightKg, Double glucoseMmol) {}
}
