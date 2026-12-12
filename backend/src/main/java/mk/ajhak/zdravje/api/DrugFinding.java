package mk.ajhak.zdravje.api;

public record DrugFinding(String ruleId, String type, String severity, String title, String explanation,
                          PatientFactRef patientFact, String leafletSection, String leafletQuote, Source source) {
    public record PatientFactRef(String factId, String kind, String label, String sourceDocId) {}

    public DrugFinding(String ruleId, String type, String severity, String title, String explanation,
                       PatientFactRef patientFact, String leafletSection, String leafletQuote) {
        this(ruleId, type, severity, title, explanation, patientFact, leafletSection, leafletQuote, null);
    }
}
