package mk.ajhak.zdravje.ai;

import java.util.function.Consumer;

/**
 * Resolves a {@link Route} to a provider and walks the fallback chain on error/timeout.
 * Never throws for provider failures: the last resort is the scripted fallback (data/demo-fallbacks.json),
 * and if that has nothing, a polite MK "service unavailable" text with provider "none".
 */
public interface ModelRouter {
    LlmResult complete(Route route, LlmRequest request);
    LlmResult stream(Route route, LlmRequest request, Consumer<String> onToken);
    /** Name of the provider currently assigned to the route. */
    String providerFor(Route route);
    /** Model id of the provider currently assigned to the route ("" if unknown). */
    default String modelFor(Route route) { return ""; }
}
