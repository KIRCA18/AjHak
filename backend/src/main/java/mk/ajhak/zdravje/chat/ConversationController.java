package mk.ajhak.zdravje.chat;

import java.util.List;
import java.util.Map;

import mk.ajhak.zdravje.api.ApiError;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The patient's stored conversations (the server's copy; the browser keeps only a display cache). */
@RestController
public class ConversationController {

    private static final int MAX_LIST = 50;

    private final ChatOrchestrator chat;

    public ConversationController(ChatOrchestrator chat) {
        this.chat = chat;
    }

    @GetMapping("/api/conversations")
    public ResponseEntity<?> list(@RequestParam(defaultValue = "30") int limit) {
        ConversationStore store = chat.memory().store();
        if (store == null) return ResponseEntity.ok(List.of());
        return ResponseEntity.ok(store.list(Math.min(MAX_LIST, Math.max(1, limit))));
    }

    @GetMapping("/api/conversations/{id}")
    public ResponseEntity<?> get(@PathVariable String id) {
        ConversationStore store = chat.memory().store();
        if (store == null || !ConversationMemory.validId(id)) return notFound();
        return store.get(id).<ResponseEntity<?>>map(ResponseEntity::ok).orElseGet(ConversationController::notFound);
    }

    @DeleteMapping("/api/conversations/{id}")
    public Map<String, Boolean> delete(@PathVariable String id) {
        if (ConversationMemory.validId(id)) chat.memory().forget(id);
        return Map.of("ok", true);
    }

    /** "Clear history" in the patient app: forgets every conversation on the server too. */
    @DeleteMapping("/api/conversations")
    public Map<String, Boolean> clear() {
        chat.memory().clear();
        return Map.of("ok", true);
    }

    private static ResponseEntity<?> notFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiError("Разговорот не е пронајден.", null));
    }
}
