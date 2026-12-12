package mk.ajhak.zdravje.api;

import java.util.List;

/** What the patient asked and entered in the last 7 days, summarised by rules (no LLM). Lists are newest first. */
public record WeeklyActivity(String patientId, String periodFrom, String periodTo, Counts counts, List<Topic> topics,
                             List<String> highlights, Vitals vitals, List<PatientQuestion> questions,
                             List<JournalEntry> entries) {
    public record Counts(int questions, int entries, int symptoms, int measurements, int meals, int notes,
                         int photos, int voice, int emergencies) {}
    public record Topic(String topic, String label, int count) {}
    public record Vitals(Double avgSystolic, Double avgDiastolic, Integer maxSystolic, Integer maxDiastolic,
                         Double avgGlucose, Double maxGlucose, Double minGlucose, Double weightFirst,
                         Double weightLast, int readings) {}
}
