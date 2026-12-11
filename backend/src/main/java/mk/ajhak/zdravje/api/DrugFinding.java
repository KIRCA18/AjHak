package mk.ajhak.zdravje.api;

public record DrugFinding(String ruleId, String type, String severity, String title, String explanation,
                          PatientFactRef patientFact, String leafletSection, String leafletQuote) {
    public record PatientFactRef(String factId, String kind, String label, String sourceDocId) {}
}
