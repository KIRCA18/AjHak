package mk.ajhak.zdravje.ai;

import java.util.List;

/**
 * Provider-neutral chat request.
 * @param system        system prompt (may be null)
 * @param messages      conversation, last one is the user turn
 * @param maxTokens     output cap
 * @param jsonOutput    ask the model for a single JSON object; providers do best effort
 * @param fallbackKey   optional hint for ScriptedFallback (an id in data/demo-fallbacks.json) when every provider fails
 * @param forceProvider when non-null, use ONLY this provider (no fallback chain, no scripted) — used by the model eval
 */
public record LlmRequest(String system, List<LlmMessage> messages, int maxTokens, boolean jsonOutput,
                         String fallbackKey, String forceProvider) {
    public static LlmRequest of(String system, String user, int maxTokens) {
        return new LlmRequest(system, List.of(LlmMessage.user(user)), maxTokens, false, null, null);
    }
    public LlmRequest withFallbackKey(String key) { return new LlmRequest(system, messages, maxTokens, jsonOutput, key, forceProvider); }
    public LlmRequest withForceProvider(String p) { return new LlmRequest(system, messages, maxTokens, jsonOutput, fallbackKey, p); }
    /** Text of the last user message ("" if none). */
    public String lastUserText() {
        for (int i = messages.size() - 1; i >= 0; i--) if ("user".equals(messages.get(i).role())) return messages.get(i).content();
        return "";
    }
}
