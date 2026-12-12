package mk.ajhak.zdravje.api;

import java.util.List;

/**
 * One row of the doctor's patient list. status: alert | watch | stable (deterministic, see WeeklyRules).
 * live = the patient whose record, journal and chat are live in this demo; the others are synthetic.
 */
public record PanelPatient(String id, String fullName, String sex, int age, String city, boolean live,
                           List<Diagnosis> diagnoses, List<String> allergies, int therapyCount,
                           List<KeyValue> keyValues, String status, String statusReason, String lastActivity,
                           int weekQuestions, int weekEntries, int openAlerts) {
    public record Diagnosis(String code, String label, String since) {}
    /** flag: high | low | null */
    public record KeyValue(String label, String value, String flag) {}
}
