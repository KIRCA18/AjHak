package mk.ajhak.zdravje.chat;

/** Body of POST /api/chat. mode: "grounded" (default) | "baseline". */
public record ChatRequest(String message, String conversationId, String mode) {}
