package mk.ajhak.zdravje.ai.llm;

import mk.ajhak.zdravje.ai.LlmProvider;
import mk.ajhak.zdravje.ai.LlmRequest;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Test double: answers with fixed tokens, optionally failing before or after some tokens. */
class FakeProvider implements LlmProvider {
    final String name;
    final boolean configured;
    final List<String> tokens;
    final int failAfterTokens; // -1 = never fail
    final AtomicInteger calls = new AtomicInteger();

    FakeProvider(String name, boolean configured, List<String> tokens, int failAfterTokens) {
        this.name = name;
        this.configured = configured;
        this.tokens = tokens;
        this.failAfterTokens = failAfterTokens;
    }

    static FakeProvider ok(String name, String text) { return new FakeProvider(name, true, List.of(text), -1); }
    static FakeProvider failing(String name) { return new FakeProvider(name, true, List.of("x"), 0); }
    static FakeProvider unconfigured(String name) { return new FakeProvider(name, false, List.of("never"), -1); }

    @Override public String name() { return name; }
    @Override public String type() { return "fake"; }
    @Override public String model() { return name + "-model"; }
    @Override public boolean configured() { return configured; }

    @Override
    public String complete(LlmRequest request) throws Exception {
        return stream(request, t -> { });
    }

    @Override
    public String stream(LlmRequest request, Consumer<String> onToken) throws Exception {
        calls.incrementAndGet();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < tokens.size(); i++) {
            if (i == failAfterTokens) throw new java.io.IOException(name + " boom");
            sb.append(tokens.get(i));
            onToken.accept(tokens.get(i));
        }
        if (failAfterTokens >= tokens.size()) throw new java.io.IOException(name + " boom at end");
        return sb.toString();
    }
}
