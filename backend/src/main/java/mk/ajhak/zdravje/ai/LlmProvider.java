package mk.ajhak.zdravje.ai;

import java.util.function.Consumer;

/** One configured model endpoint (OpenAI-compatible, Anthropic, scripted). */
public interface LlmProvider {
    String name();
    String type();
    String model();
    /** true when it has what it needs (base URL / API key) to be tried. */
    boolean configured();
    String complete(LlmRequest request) throws Exception;
    /** Streams text deltas to onToken and returns the full text. */
    String stream(LlmRequest request, Consumer<String> onToken) throws Exception;
}
