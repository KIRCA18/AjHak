package mk.ajhak.zdravje.web;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import mk.ajhak.zdravje.ai.OcrService;
import mk.ajhak.zdravje.api.ApiError;
import mk.ajhak.zdravje.api.ClinicalDocument;
import mk.ajhak.zdravje.api.DocumentSummary;
import mk.ajhak.zdravje.knowledge.DocumentService;
import mk.ajhak.zdravje.knowledge.MarkdownDocs;
import mk.ajhak.zdravje.realtime.EventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Clinical documents: list, read, and OCR upload of a photographed finding. */
@RestController
public class DocumentController {

    private static final Logger log = LoggerFactory.getLogger(DocumentController.class);

    private final DocumentService documents;
    private final ObjectProvider<OcrService> ocr;
    private final ObjectProvider<EventBus> events;

    public DocumentController(DocumentService documents, ObjectProvider<OcrService> ocr, ObjectProvider<EventBus> events) {
        this.documents = documents;
        this.ocr = ocr;
        this.events = events;
    }

    @GetMapping("/api/documents")
    public List<DocumentSummary> list() {
        return documents.list();
    }

    @GetMapping("/api/documents/{id}")
    public ResponseEntity<?> get(@PathVariable String id) {
        return documents.get(id).<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ApiError("Документот не е пронајден", null)));
    }

    @PostMapping("/api/documents/ocr")
    public ResponseEntity<?> ocr(@RequestParam("file") MultipartFile file) {
        OcrService service = ocr.getIfAvailable();
        if (service == null || !service.available()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(new ApiError("Препознавањето текст не е достапно", null));
        }
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(new ApiError("Прикачете слика од документот.", null));
        }
        String text;
        try {
            text = service.extract(file.getBytes(), file.getOriginalFilename(), file.getContentType());
        } catch (Exception e) {
            log.warn("OCR failed: {}", e.toString());
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(new ApiError("Препознавањето текст не успеа. Обидете се повторно со појасна слика.", e.getMessage()));
        }
        if (text == null || text.isBlank()) {
            return ResponseEntity.unprocessableEntity()
                    .body(new ApiError("Не беше препознаен текст на сликата.", null));
        }
        String title = MarkdownDocs.firstHeading(text);
        if (title == null || title.isBlank()) title = "Скениран документ";
        if (title.length() > 120) title = title.substring(0, 120).trim() + "…";
        ClinicalDocument doc = documents.addOcrDocument(title, "Скениран наод", LocalDate.now(java.time.ZoneId.of("Europe/Skopje")).toString(), text.trim());
        try {
            EventBus bus = events.getIfAvailable();
            if (bus != null) bus.publish("document", doc.summary());
        } catch (Exception e) {
            log.warn("Could not publish document event: {}", e.toString());
        }
        return ResponseEntity.ok(Map.of("document", doc, "extractedText", text,
                "provider", java.util.Objects.requireNonNullElse(service.providerName(), "ocr")));
    }
}
