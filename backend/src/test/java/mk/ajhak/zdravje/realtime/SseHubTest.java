package mk.ajhak.zdravje.realtime;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import mk.ajhak.zdravje.api.GlucoseReading;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class SseHubTest {

    record Sent(String event, String json) {}

    static final class ListClient implements SseHub.Client {
        final List<Sent> sent = new ArrayList<>();
        boolean fail;
        boolean closed;
        @Override public void send(String event, String json) throws Exception {
            if (fail) throw new java.io.IOException("broken pipe");
            sent.add(new Sent(event, json));
        }
        @Override public void close() { closed = true; }
    }

    final SseHub hub = new SseHub(JsonMapper.builder().build(), false);

    @Test
    void initialPingOnConnect() {
        ListClient c = new ListClient();
        hub.register(c);
        assertEquals(List.of(new Sent("ping", "{}")), c.sent);
    }

    @Test
    void publishSerializesRecordsAsCamelCaseJsonWithEventName() {
        ListClient c = new ListClient();
        hub.register(c);
        hub.publish("glucose", new GlucoseReading("2026-12-11T10:15:00+01:00", 7.4, "flat"));
        hub.publish("alert_ack", Map.of("id", "a-1"));
        hub.publish("reset", null);

        Sent g = c.sent.get(1);
        assertEquals("glucose", g.event());
        assertTrue(g.json().contains("\"ts\":\"2026-12-11T10:15:00+01:00\""), g.json());
        assertTrue(g.json().contains("\"mmol\":7.4"));
        assertTrue(g.json().contains("\"trend\":\"flat\""));
        assertFalse(g.json().contains("\n"), "single-line data");
        assertEquals(new Sent("alert_ack", "{\"id\":\"a-1\"}"), c.sent.get(2));
        assertEquals(new Sent("reset", "{}"), c.sent.get(3));
    }

    @Test
    void cyrillicSurvivesSerialization() {
        ListClient c = new ListClient();
        hub.register(c);
        hub.publish("alert", Map.of("title", "Можен срцев удар"));
        assertTrue(c.sent.get(1).json().contains("Можен срцев удар"));
    }

    @Test
    void deadClientsAreDropped() {
        ListClient ok = new ListClient();
        ListClient dead = new ListClient();
        hub.register(ok);
        hub.register(dead);
        assertEquals(2, hub.clientCount());
        dead.fail = true;
        hub.ping();
        assertEquals(1, hub.clientCount());
        assertTrue(dead.closed);
        hub.publish("document", Map.of("id", "U1"));
        assertEquals(3, ok.sent.size());
    }
}
