package mk.ajhak.zdravje.chat;

import mk.ajhak.zdravje.api.ChatAnswer;

/** Non-streaming entry point into the chat pipeline (used by the model eval and the demo). */
public interface ChatEngine {
    /**
     * @param mode          "grounded" or "baseline"
     * @param forceProvider null = normal routing; otherwise every LLM call uses only this provider
     */
    ChatAnswer answer(String message, String conversationId, String mode, String forceProvider);
    /** Clears conversation memory (demo reset). */
    void reset();
}
