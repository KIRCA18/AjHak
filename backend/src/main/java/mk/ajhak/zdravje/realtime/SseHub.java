package mk.ajhak.zdravje.realtime;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import tools.jackson.databind.json.JsonMapper;

/**
 * Multiplexed live stream (GET /api/stream). Every published event is serialized once to JSON and fanned out to all
 * subscribers; a subscriber whose send fails is dropped. A {@code ping} is sent on connect and every 20 s.
 */
@Component
public class SseHub implements EventBus {

    private static final Logger log = LoggerFactory.getLogger(SseHub.class);
    static final MediaType JSON_UTF8 = new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8);
    static final long PING_SECONDS = 20;

    /** One connected client. Implementations must be safe to call from any thread (the hub synchronizes per client). */
    public interface Client {
        void send(String event, String json) throws Exception;
        default void close() {}
    }

    private final JsonMapper mapper;
    private final CopyOnWriteArrayList<Client> clients = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService pinger;

    @Autowired
    public SseHub(ObjectProvider<JsonMapper> mapper) {
        this(mapper.getIfAvailable(() -> JsonMapper.builder().build()), true);
    }

    /** For tests: {@code schedulePings=false} disables the background pinger. */
    public SseHub(JsonMapper mapper, boolean schedulePings) {
        this.mapper = mapper;
        if (schedulePings) {
            this.pinger = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "sse-ping");
                t.setDaemon(true);
                return t;
            });
            pinger.scheduleAtFixedRate(this::ping, PING_SECONDS, PING_SECONDS, TimeUnit.SECONDS);
        } else {
            this.pinger = null;
        }
    }

    /** Creates an SSE emitter with no timeout, registers it and sends an initial ping. */
    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(0L);
        Client client = new EmitterClient(emitter);
        emitter.onCompletion(() -> clients.remove(client));
        emitter.onTimeout(() -> clients.remove(client));
        emitter.onError(e -> clients.remove(client));
        register(client);
        return emitter;
    }

    /** Registers a client and sends it the initial ping (so proxies flush headers). */
    public void register(Client client) {
        clients.add(client);
        deliver(client, "ping", "{}");
    }

    @Override
    public void publish(String event, Object payload) {
        String json;
        try {
            json = toJson(payload);
        } catch (RuntimeException e) {
            log.warn("SSE: cannot serialize '{}' payload: {}", event, e.toString());
            return;
        }
        for (Client c : clients) deliver(c, event, json);
    }

    public void ping() {
        for (Client c : clients) deliver(c, "ping", "{}");
    }

    public int clientCount() {
        return clients.size();
    }

    String toJson(Object payload) {
        if (payload == null) return "{}";
        if (payload instanceof String s) return mapper.writeValueAsString(Map.of("text", s));
        return mapper.writeValueAsString(payload);
    }

    private void deliver(Client c, String event, String json) {
        try {
            synchronized (c) {
                c.send(event, json);
            }
        } catch (Exception e) {
            log.debug("SSE: dropping client after failed send: {}", e.toString());
            clients.remove(c);
            try { c.close(); } catch (Exception ignored) { }
        }
    }

    @PreDestroy
    public void shutdown() {
        if (pinger != null) pinger.shutdownNow();
        for (Client c : clients) {
            try { c.close(); } catch (Exception ignored) { }
        }
        clients.clear();
    }

    /** Adapts a Spring {@link SseEmitter}. */
    static final class EmitterClient implements Client {
        private final SseEmitter emitter;

        EmitterClient(SseEmitter emitter) { this.emitter = emitter; }

        @Override
        public void send(String event, String json) throws IOException {
            emitter.send(SseEmitter.event().name(event).data(json, JSON_UTF8));
        }

        @Override
        public void close() {
            emitter.complete();
        }
    }
}
