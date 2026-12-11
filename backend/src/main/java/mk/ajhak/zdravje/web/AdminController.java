package mk.ajhak.zdravje.web;

import mk.ajhak.zdravje.ai.admin.AiAdminService;
import mk.ajhak.zdravje.ai.eval.ModelEvalService;
import mk.ajhak.zdravje.api.ApiError;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;

/** Model administration (see docs/API.md → Admin). Every call needs header {@code X-Admin-Token}. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {
    static final String UNAUTHORIZED = "Неовластен пристап";

    public record RoutesUpdate(Map<String, String> routes, List<String> fallbackChain) {}
    public record EvalRequest(List<String> providers, List<String> promptIds) {}

    private final AiAdminService admin;
    private final ModelEvalService eval;
    private final String adminToken;

    public AdminController(AiAdminService admin, ModelEvalService eval, @Value("${app.admin-token:dev-admin}") String adminToken) {
        this.admin = admin;
        this.eval = eval;
        this.adminToken = adminToken;
    }

    @GetMapping("/providers")
    public ResponseEntity<?> providers(@RequestHeader(value = "X-Admin-Token", required = false) String token) {
        if (!authorized(token)) return unauthorized();
        return ResponseEntity.ok(admin.providers());
    }

    @PostMapping("/providers/{name}/ping")
    public ResponseEntity<?> ping(@RequestHeader(value = "X-Admin-Token", required = false) String token, @PathVariable String name) {
        if (!authorized(token)) return unauthorized();
        return admin.ping(name)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiError("Непознат провајдер.", name)));
    }

    @GetMapping("/routes")
    public ResponseEntity<?> routes(@RequestHeader(value = "X-Admin-Token", required = false) String token) {
        if (!authorized(token)) return unauthorized();
        return ResponseEntity.ok(admin.routes());
    }

    @PutMapping("/routes")
    public ResponseEntity<?> updateRoutes(@RequestHeader(value = "X-Admin-Token", required = false) String token,
                                          @RequestBody(required = false) RoutesUpdate body) {
        if (!authorized(token)) return unauthorized();
        if (body == null) return ResponseEntity.ok(admin.routes());
        try {
            return ResponseEntity.ok(admin.updateRoutes(body.routes(), body.fallbackChain()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new ApiError(e.getMessage(), null));
        }
    }

    @PostMapping("/eval")
    public ResponseEntity<?> eval(@RequestHeader(value = "X-Admin-Token", required = false) String token,
                                  @RequestBody(required = false) EvalRequest body) {
        if (!authorized(token)) return unauthorized();
        if (!eval.available()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new ApiError("Евалуацијата моментално не е достапна.", "ChatEngine is not available"));
        }
        List<String> providers = body == null ? null : body.providers();
        List<String> promptIds = body == null ? null : body.promptIds();
        try {
            return ResponseEntity.ok(eval.run(providers, promptIds));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new ApiError("Евалуацијата моментално не е достапна.", e.getMessage()));
        }
    }

    private boolean authorized(String token) {
        if (token == null || adminToken == null || adminToken.isBlank()) return false;
        return MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), adminToken.getBytes(StandardCharsets.UTF_8));
    }

    private static ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", UNAUTHORIZED));
    }
}
