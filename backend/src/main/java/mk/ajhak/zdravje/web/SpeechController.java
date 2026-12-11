package mk.ajhak.zdravje.web;

import mk.ajhak.zdravje.ai.SpeechToTextService;
import mk.ajhak.zdravje.ai.TextToSpeechService;
import mk.ajhak.zdravje.api.ApiError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

/** Speech in/out (docs/API.md → Speech). TTS failures answer 503 {fallback:"browser"} so the UI uses speechSynthesis. */
@RestController
public class SpeechController {
    static final String STT_UNAVAILABLE = "Препознавањето говор не е достапно";
    static final int MAX_TTS_CHARS = 3000;
    private static final Logger log = LoggerFactory.getLogger(SpeechController.class);

    public record TtsRequest(String text) {}

    private final SpeechToTextService stt;
    private final TextToSpeechService tts;

    public SpeechController(SpeechToTextService stt, TextToSpeechService tts) {
        this.stt = stt;
        this.tts = tts;
    }

    @PostMapping(value = "/api/stt", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> stt(@RequestParam("file") MultipartFile file) {
        if (!stt.available()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ApiError(STT_UNAVAILABLE, null));
        }
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(new ApiError("Нема снимен звук.", null));
        }
        try {
            String text = stt.transcribe(file.getBytes(), file.getOriginalFilename(), file.getContentType());
            return ResponseEntity.ok(Map.of("text", text == null ? "" : text, "provider", stt.providerName()));
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warn("STT failed: {}", e.toString());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(new ApiError(STT_UNAVAILABLE, e.getClass().getSimpleName()));
        }
    }

    @PostMapping(value = "/api/tts", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> tts(@RequestBody(required = false) TtsRequest body) {
        String text = body == null || body.text() == null ? "" : body.text().strip();
        if (text.isEmpty()) return ResponseEntity.badRequest().body(new ApiError("Нема текст за читање.", null));
        if (!tts.available()) return browserFallback();
        if (text.length() > MAX_TTS_CHARS) text = text.substring(0, MAX_TTS_CHARS);
        try {
            TextToSpeechService.Audio audio = tts.synthesize(text);
            return ResponseEntity.ok().contentType(MediaType.parseMediaType(audio.contentType())).body(audio.bytes());
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            log.warn("TTS failed, browser fallback: {}", e.toString());
            return browserFallback();
        }
    }

    private static ResponseEntity<?> browserFallback() {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("fallback", "browser"));
    }
}
