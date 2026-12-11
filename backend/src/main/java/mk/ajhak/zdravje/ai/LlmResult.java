package mk.ajhak.zdravje.ai;

/**
 * @param provider name of the provider that actually answered ("qwen", "claude", "scripted")
 * @param fallback true when the routed provider failed and a later chain entry answered
 */
public record LlmResult(String text, String provider, String model, long latencyMs, boolean fallback) {}
