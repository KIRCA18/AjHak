package mk.ajhak.zdravje.chat;

/** Receives pipeline events (SSE emitter in production, a list in tests). Must never throw. */
@FunctionalInterface
public interface ChatSink {
    void emit(String event, Object data);

    ChatSink NOOP = (event, data) -> { };
}
