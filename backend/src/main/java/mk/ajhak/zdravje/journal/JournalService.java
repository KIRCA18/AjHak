package mk.ajhak.zdravje.journal;

import mk.ajhak.zdravje.ai.OcrService;
import mk.ajhak.zdravje.ai.SpeechToTextService;
import mk.ajhak.zdravje.alerts.AlertService;
import mk.ajhak.zdravje.api.EmergencyPayload;
import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.knowledge.RedFlagDetector;
import mk.ajhak.zdravje.realtime.EventBus;
import mk.ajhak.zdravje.telemetry.GlucoseThresholds;
import mk.ajhak.zdravje.telemetry.SkopjeTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Patient journal (meals, symptoms, measurements, notes). New entries run deterministic red-flag triage first
 * ({@link RedFlagDetector}) and then the measurement rules ({@link JournalAlertRules}); no LLM is involved.
 */
@Service
public class JournalService {
    private static final Logger log = LoggerFactory.getLogger(JournalService.class);
    public static final Set<String> KINDS = Set.of("meal", "symptom", "measurement", "note");
    public static final int MAX_TEXT = 2000;
    public static final String VOICE_UNAVAILABLE = "Гласовниот запис не е достапен. Напишете го текстот.";

    public record Result(JournalEntry entry, EmergencyPayload emergency) {}
    public record VoiceResult(String transcript, JournalEntry entry, EmergencyPayload emergency) {}

    /** What OCR saw in a photo, for the patient to check before saving. */
    public record PhotoReading(String text, JournalEntry.Measurements measurements) {}

    private final JournalRepository repo;
    private final JournalSeedLoader seed;
    private final UploadStore uploads;
    private final ObjectProvider<RedFlagDetector> redFlags;
    private final ObjectProvider<AlertService> alerts;
    private final ObjectProvider<EventBus> bus;
    private final ObjectProvider<SpeechToTextService> stt;
    private final ObjectProvider<OcrService> ocr;
    private final AtomicLong version = new AtomicLong();

    public JournalService(JournalRepository repo, JournalSeedLoader seed, UploadStore uploads,
                          ObjectProvider<RedFlagDetector> redFlags, ObjectProvider<AlertService> alerts,
                          ObjectProvider<EventBus> bus, ObjectProvider<SpeechToTextService> stt,
                          ObjectProvider<OcrService> ocr) {
        this.repo = repo;
        this.seed = seed;
        this.uploads = uploads;
        this.redFlags = redFlags;
        this.alerts = alerts;
        this.bus = bus;
        this.stt = stt;
        this.ocr = ocr;
    }

    /** Seeds on startup when the table is empty or holds only (possibly stale-dated) seed rows. */
    @EventListener(ApplicationReadyEvent.class)
    public void seedOnStartup() {
        try {
            if (repo.count() == 0 || repo.countUserEntries() == 0) reseed();
        } catch (Exception e) {
            log.warn("Journal seeding skipped: {}", e.toString());
        }
    }

    /** Demo reset: delete everything, re-insert the seed. */
    public synchronized void reseed() {
        repo.deleteAll();
        List<JournalEntry> entries = seed.load();
        for (JournalEntry e : entries) repo.insert(e, true);
        version.incrementAndGet();
        log.info("Journal seeded with {} entries", entries.size());
    }

    public List<JournalEntry> list() {
        return repo.list();
    }

    public List<JournalEntry> between(Instant from, Instant to) {
        return repo.between(from, to);
    }

    /** Increments on every change (brief cache key). */
    public long version() {
        return version.get();
    }

    public Result addText(String kind, String text, JournalEntry.Measurements measurements) {
        return add(kind, text, "text", List.of(), measurements);
    }

    public VoiceResult addVoice(byte[] audio, String filename, String contentType, String kind) {
        SpeechToTextService s = stt.getIfAvailable();
        if (s == null || !s.available()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, VOICE_UNAVAILABLE);
        if (audio == null || audio.length == 0) throw bad("Снимката е празна.");
        if (audio.length > UploadStore.MAX_AUDIO_BYTES) throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Снимката е преголема (најмногу 10 MB).");
        String ext = UploadStore.audioExt(audio, contentType);
        if (ext == null) throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Форматот на снимката не е поддржан (webm, ogg, wav).");
        String transcript;
        try {
            transcript = s.transcribe(audio, filename == null ? "journal." + ext : filename,
                    contentType == null ? UploadStore.audioContentType(ext) : contentType);
        } catch (Exception e) {
            log.warn("STT failed: {}", e.toString());
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, VOICE_UNAVAILABLE);
        }
        if (transcript == null || transcript.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "Не успеавме да го препознаеме говорот. Обидете се повторно или напишете го текстот.");
        }
        String url = store(audio, ext);
        Result r = add(kind, transcript.trim(), "voice", List.of(new JournalEntry.Attachment(url, "audio")), null);
        return new VoiceResult(transcript.trim(), r.entry(), r.emergency());
    }

    /** Reads a photo without saving anything. */
    public PhotoReading readPhoto(byte[] image, String contentType) {
        String ext = checkImage(image, contentType);
        String text = ocrText(image, ext, contentType);
        return new PhotoReading(text, PhotoMeasurements.read(text, null));
    }

    private static String checkImage(byte[] image, String contentType) {
        if (image == null || image.length == 0) throw bad("Фотографијата е празна.");
        if (image.length > UploadStore.MAX_IMAGE_BYTES) throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Фотографијата е преголема (најмногу 10 MB).");
        String ext = UploadStore.imageExt(image, contentType);
        if (ext == null) throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Форматот на сликата не е поддржан (JPG, PNG, WEBP).");
        return ext;
    }

    /**
     * @param reviewed values the patient saw and confirmed in the form; null means "read them from the photo"
     * @param readText OCR text from an earlier {@link #readPhoto}; null means "run OCR now"
     */
    public Result addPhoto(byte[] image, String contentType, String caption, String kind,
                           JournalEntry.Measurements reviewed, String readText) {
        String ext = checkImage(image, contentType);
        String k = normalizeKind(kind == null || kind.isBlank() ? "meal" : kind);
        String seen = readText == null ? ocrText(image, ext, contentType) : limit(readText);
        JournalEntry.Measurements m = reviewed != null ? reviewed : PhotoMeasurements.read(seen, caption);
        validate(m);
        // a photo of a monitor is a measurement, whatever kind was preselected
        if (reviewed == null && !PhotoMeasurements.isEmpty(m)) k = "measurement";
        String url = store(image, ext);
        String text = caption == null || caption.isBlank() ? defaultCaption(k) : caption.trim();
        return add(k, text, "photo", List.of(new JournalEntry.Attachment(url, "image", seen)), m);
    }

    /** OCR text of the photo, or null. The photo is saved even when OCR is unavailable or fails. */
    private String ocrText(byte[] image, String ext, String contentType) {
        OcrService o = ocr.getIfAvailable();
        if (o == null || !o.available()) return null;
        try {
            String raw = o.readDevice(image, "journal." + ext, contentType);
            if (raw == null) return null;
            return limit(PhotoMeasurements.plain(raw));
        } catch (Exception e) {
            log.warn("Photo OCR failed: {}", e.toString());
            return null;
        }
    }

    private static String limit(String text) {
        String t = text.strip();
        if (t.isEmpty()) return null;
        return t.length() > MAX_TEXT ? t.substring(0, MAX_TEXT) : t;
    }

    // ---------------------------------------------------------------------------------------------------------

    private Result add(String kind, String text, String source, List<JournalEntry.Attachment> atts,
                       JournalEntry.Measurements measurements) {
        String k = normalizeKind(kind);
        if (text == null || text.isBlank()) throw bad("Внесете текст за записот.");
        String body = text.trim();
        if (body.length() > MAX_TEXT) throw bad("Текстот е предолг (најмногу " + MAX_TEXT + " знаци).");
        JournalEntry.Measurements m = measurements == null
                ? new JournalEntry.Measurements(null, null, null, null, null) : measurements;
        validate(m);
        Instant now = Instant.now();
        JournalEntry entry = new JournalEntry("j-" + UUID.randomUUID().toString().substring(0, 8),
                SkopjeTime.format(now), k, body, source, atts, m);

        List<JournalEntry> recent = repo.between(now.minus(Duration.ofDays(4)), now);
        repo.insert(entry, false);
        version.incrementAndGet();
        EventBus b = bus.getIfAvailable();
        if (b != null) b.publish("journal", entry);

        EmergencyPayload emergency = triage(entry, now, recent);
        return new Result(entry, emergency);
    }

    /** Red flags first (deterministic), then the measurement rules. */
    private EmergencyPayload triage(JournalEntry entry, Instant now, List<JournalEntry> recent) {
        AlertService a = alerts.getIfAvailable();
        RedFlagDetector rf = redFlags.getIfAvailable();
        try {
            Optional<RedFlagDetector.Match> match = rf == null ? Optional.empty() : rf.detect(entry.text());
            if (match.isPresent()) {
                RedFlagDetector.Match mm = match.get();
                return a == null ? null : a.raiseEmergency(mm.ruleId(), mm.severity(), mm.title(), mm.guidance(), "journal", mm.matchedText());
            }
            JournalEntry.Measurements m = entry.measurements();
            if (JournalAlertRules.glucoseEmergency(m)) {
                boolean low = m.glucoseMmol() < GlucoseThresholds.EMERGENCY_LOW;
                return a == null ? null : a.raiseEmergency("glucose_extreme", "emergency",
                        low ? "Опасно низок шеќер во крвта" : "Опасно висок шеќер во крвта",
                        low ? List.of("Ако можете да голтате: веднаш земете 15–20 g брз шеќер.",
                                "Не останувајте сами.", "Ако сте збунети или многу поспани – веднаш 194 или 112.")
                            : List.of("Ако имате повраќање, силна жед или збунетост – веднаш 194 или 112.",
                                "Не менувајте сами ја дозата на лековите.", "Известете го матичниот лекар."),
                        "journal", "Глукоза " + SkopjeTime.mk(m.glucoseMmol()) + " mmol/L");
            }
            Optional<JournalAlertRules.Outcome> outcome = JournalAlertRules.evaluate(now, m, recent);
            if (outcome.isPresent() && a != null) {
                JournalAlertRules.Outcome o = outcome.get();
                a.raise(o.priority(), "journal", o.title(), o.summaryMarkdown(entry.text()), "journal", entry.text(), null);
            }
        } catch (Exception e) {
            log.warn("Journal triage failed: {}", e.toString());
        }
        return null;
    }

    private String store(byte[] bytes, String ext) {
        try {
            return uploads.save(bytes, ext);
        } catch (IOException e) {
            log.warn("Could not store upload: {}", e.toString());
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Датотеката не може да се зачува. Обидете се повторно.");
        }
    }

    static String normalizeKind(String kind) {
        String k = kind == null || kind.isBlank() ? "note" : kind.trim().toLowerCase();
        if (!KINDS.contains(k)) throw bad("Непознат вид запис: " + kind);
        return k;
    }

    static void validate(JournalEntry.Measurements m) {
        if (m.systolic() != null && (m.systolic() < 40 || m.systolic() > 300)) throw bad("Систолниот притисок е надвор од можниот опсег.");
        if (m.diastolic() != null && (m.diastolic() < 20 || m.diastolic() > 200)) throw bad("Дијастолниот притисок е надвор од можниот опсег.");
        if (m.pulse() != null && (m.pulse() < 20 || m.pulse() > 250)) throw bad("Пулсот е надвор од можниот опсег.");
        if (m.weightKg() != null && (m.weightKg() < 20 || m.weightKg() > 300)) throw bad("Тежината е надвор од можниот опсег.");
        if (m.glucoseMmol() != null && (m.glucoseMmol() < 0.5 || m.glucoseMmol() > 40)) throw bad("Шеќерот е надвор од можниот опсег.");
    }

    private static String defaultCaption(String kind) {
        return switch (kind) {
            case "meal" -> "Фотографија од оброк";
            case "symptom" -> "Фотографија од симптом";
            case "measurement" -> "Фотографија од мерење";
            default -> "Фотографија";
        };
    }

    private static ResponseStatusException bad(String msg) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, msg);
    }
}
