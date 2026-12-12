package mk.ajhak.zdravje.journal;

import mk.ajhak.zdravje.api.JournalEntry;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.List;

@RestController
@RequestMapping("/api/journal")
public class JournalController {
    public record JournalRequest(String kind, String text, JournalEntry.Measurements measurements) {}

    private final JournalService journal;

    private final JsonMapper json;

    public JournalController(JournalService journal, JsonMapper json) {
        this.journal = journal;
        this.json = json;
    }

    /** Newest first. */
    @GetMapping
    public List<JournalEntry> list() {
        return journal.list();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public JournalService.Result add(@RequestBody JournalRequest req) {
        if (req == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Внесете текст за записот.");
        return journal.addText(req.kind(), req.text(), req.measurements());
    }

    @PostMapping(path = "/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public JournalService.VoiceResult voice(@RequestParam("file") MultipartFile file,
                                            @RequestParam(value = "kind", required = false) String kind) throws IOException {
        return journal.addVoice(file.getBytes(), file.getOriginalFilename(), file.getContentType(), kind);
    }

    @PostMapping(path = "/photo", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public JournalService.Result photo(@RequestParam("file") MultipartFile file,
                                       @RequestParam(value = "caption", required = false) String caption,
                                       @RequestParam(value = "kind", required = false) String kind,
                                       @RequestParam(value = "measurements", required = false) String measurements,
                                       @RequestParam(value = "ocrText", required = false) String ocrText) throws IOException {
        return journal.addPhoto(file.getBytes(), file.getContentType(), caption, kind, parse(measurements), ocrText);
    }

    /** OCR only; nothing is saved. */
    @PostMapping(path = "/photo/read", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public JournalService.PhotoReading readPhoto(@RequestParam("file") MultipartFile file) throws IOException {
        return journal.readPhoto(file.getBytes(), file.getContentType());
    }

    private JournalEntry.Measurements parse(String measurements) {
        if (measurements == null || measurements.isBlank()) return null;
        try {
            return json.readValue(measurements, JournalEntry.Measurements.class);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Мерењата не се во исправен формат.");
        }
    }
}
