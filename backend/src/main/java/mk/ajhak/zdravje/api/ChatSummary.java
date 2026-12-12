package mk.ajhak.zdravje.api;

import java.util.List;

/**
 * A summary of what the patient asked the assistant in one week, for the doctor: no verbatim questions.
 * Counts, topics and drug mentions are deterministic; only the wording of {@code overview} and each
 * {@code Point.summary} may come from the LLM ({@code provider}), otherwise from rules ({@code provider = "rules"}).
 */
public record ChatSummary(String patientId, String periodFrom, String periodTo, int questions, int emergencies,
                          String overview, List<Point> points, String provider) {
    /** @param mentions medicines named in this topic's questions (brand names from the medication graph) */
    public record Point(String topic, String label, int count, String summary, List<String> mentions) {}
}
