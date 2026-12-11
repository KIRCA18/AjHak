package mk.ajhak.zdravje.web;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

import mk.ajhak.zdravje.ai.ModelRouter;
import mk.ajhak.zdravje.ai.Route;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Keep-alive target. Must not touch the DB or any model. */
@RestController
public class HealthController {

    private static final ZoneId ZONE = ZoneId.of("Europe/Skopje");
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    private final ObjectProvider<ModelRouter> router;

    public HealthController(ObjectProvider<ModelRouter> router) {
        this.router = router;
    }

    @GetMapping("/api/health")
    public Map<String, Object> health() {
        String chat;
        try {
            ModelRouter r = router.getIfAvailable();
            chat = r == null ? "unknown" : r.providerFor(Route.CHAT);
        } catch (RuntimeException e) {
            chat = "unknown";
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "ok");
        body.put("time", OffsetDateTime.now(ZONE).format(ISO));
        body.put("providers", Map.of("chat", chat == null ? "unknown" : chat));
        return body;
    }
}
