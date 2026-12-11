package mk.ajhak.zdravje.api;

import java.util.List;

public record ChatAnswer(String messageId, String conversationId, String mode, String text, List<Citation> citations,
                         List<String> usedFactIds, DrugCheckResult drugCheck, EmergencyPayload emergency,
                         ValidationReport validation, String provider, String model, boolean fallback, long latencyMs) {}
