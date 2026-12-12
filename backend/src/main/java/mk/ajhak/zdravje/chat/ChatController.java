package mk.ajhak.zdravje.chat;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import jakarta.annotation.PreDestroy;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import mk.ajhak.zdravje.api.ChatAnswer;
import mk.ajhak.zdravje.api.PatientQuestion;
import mk.ajhak.zdravje.telemetry.SkopjeTime;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;

/** POST /api/chat → text/event-stream (meta, emergency, drug_check, citations, token, validation, final, error, done). */
@RestController
public class ChatController {

    private static final Logger log = LoggerFactory.getLogger(ChatController.class);
    private static final MediaType JSON_UTF8 = new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8);
    private static final long TIMEOUT_MS = 300_000;

    private final ChatOrchestrator chat;
    private final JsonMapper mapper;
    private final ObjectProvider<ChatLog> chatLog;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public ChatController(ChatOrchestrator chat, ObjectProvider<JsonMapper> mapper, ObjectProvider<ChatLog> chatLog) {
        this.chat = chat;
        this.chatLog = chatLog;
        this.mapper = mapper.getIfAvailable(() -> JsonMapper.builder().build());
    }

    @PostMapping("/api/chat")
    public SseEmitter chat(@RequestBody ChatRequest body, HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-cache, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
        EmitterSink sink = new EmitterSink(emitter, mapper);
        emitter.onCompletion(sink::markClosed);
        emitter.onTimeout(sink::markClosed);
        emitter.onError(e -> sink.markClosed());
        executor.execute(() -> {
            try {
                ChatAnswer a = chat.stream(body == null ? null : body.message(), body == null ? null : body.conversationId(),
                        body == null ? null : body.mode(), sink);
                remember(body == null ? null : body.message(), a);
            } catch (Exception e) {
                log.error("chat stream failed", e);
                sink.emit("error", Map.of("message", ChatOrchestrator.ERROR_MK));
                sink.emit("done", Map.of());
            } finally {
                sink.complete();
            }
        });
        return emitter;
    }

    /** Grounded questions go to the doctor's weekly view; baseline (comparison) runs do not. */
    private void remember(String message, ChatAnswer a) {
        ChatLog log = chatLog.getIfAvailable();
        if (log == null || a == null || message == null || message.isBlank() || !"grounded".equals(a.mode())) return;
        try {
            boolean emergency = a.emergency() != null;
            String topic = emergency ? "symptom" : Intents.classify(message, a.drugCheck() != null);
            log.insert(new PatientQuestion(a.messageId(), SkopjeTime.format(Instant.now()), topic, message.strip(), emergency), false);
        } catch (Exception e) {
            ChatController.log.warn("Could not log the question: {}", e.toString());
        }
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdownNow();
    }

    /** Thread-safe sink over an SseEmitter; swallows send failures (client gone). */
    static final class EmitterSink implements ChatSink {
        private final SseEmitter emitter;
        private final JsonMapper mapper;
        private volatile boolean closed;

        EmitterSink(SseEmitter emitter, JsonMapper mapper) {
            this.emitter = emitter;
            this.mapper = mapper;
        }

        @Override
        public synchronized void emit(String event, Object data) {
            if (closed) return;
            try {
                String json = data == null ? "{}" : mapper.writeValueAsString(data);
                emitter.send(SseEmitter.event().name(event).data(json, JSON_UTF8));
            } catch (Exception e) {
                log.debug("chat SSE send failed ({}): {}", event, e.toString());
                closed = true;
            }
        }

        void markClosed() {
            closed = true;
        }

        synchronized void complete() {
            if (closed) return;
            closed = true;
            try {
                emitter.complete();
            } catch (Exception ignored) {
                // already completed
            }
        }
    }
}
