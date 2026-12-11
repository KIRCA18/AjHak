package mk.ajhak.zdravje.api;

import java.util.List;

public record EmergencyPayload(String alertId, String ruleId, String severity, String title, List<String> guidance,
                               List<CallNumber> callNumbers, boolean doctorNotified, String doctorName,
                               String triggeredBy, String matchedText, String createdAt) {
    public record CallNumber(String number, String label) {}
}
