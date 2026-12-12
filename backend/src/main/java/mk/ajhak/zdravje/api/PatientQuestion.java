package mk.ajhak.zdravje.api;

/** A question the patient asked the assistant. topic: drug | record | symptom | lifestyle | general. */
public record PatientQuestion(String id, String ts, String topic, String text, boolean emergency) {}
