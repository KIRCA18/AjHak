package mk.ajhak.zdravje.alerts;

import mk.ajhak.zdravje.api.DoctorAlert;
import mk.ajhak.zdravje.api.EmergencyPayload;
import java.util.List;

/**
 * Doctor (матичен лекар) alerts + patient emergencies. Persists alerts, publishes "alert"/"emergency"/"alert_ack"
 * on the EventBus, and composes the clinical summary (facts, therapy, latest glucose, what triggered it).
 */
public interface AlertService {
    /** Red-flag emergency: creates a critical DoctorAlert, publishes "emergency" + "alert", returns the payload. */
    EmergencyPayload raiseEmergency(String ruleId, String severity, String title, List<String> guidance,
                                    String triggeredBy, String matchedText);
    /** Non-emergency alert (glucose insight, brief, journal). priority: critical|high|info, kind: emergency|glucose|brief|journal. */
    DoctorAlert raise(String priority, String kind, String title, String summaryMarkdown, String triggeredBy,
                      String matchedText, String briefId);
    List<DoctorAlert> list();
    DoctorAlert acknowledge(String id);
    void reset();
}
