package mk.ajhak.zdravje.ai;

/** role: "user" | "assistant". The system prompt goes in {@link LlmRequest#system()}. */
public record LlmMessage(String role, String content) {
    public static LlmMessage user(String c) { return new LlmMessage("user", c); }
    public static LlmMessage assistant(String c) { return new LlmMessage("assistant", c); }
}
