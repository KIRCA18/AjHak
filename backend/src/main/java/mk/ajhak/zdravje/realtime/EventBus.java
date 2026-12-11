package mk.ajhak.zdravje.realtime;

/** Fan-out to all GET /api/stream subscribers. event names: see docs/API.md "Live events". */
public interface EventBus {
    void publish(String event, Object payload);
}
