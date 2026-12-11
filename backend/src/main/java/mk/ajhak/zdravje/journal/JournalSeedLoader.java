package mk.ajhak.zdravje.journal;

import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.telemetry.SkopjeTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Reads {@code classpath:data/journal-seed.json}. The seed is written for "today = 2026-12-11"; entries are shifted
 * by whole days so the newest seed day is always today (Europe/Skopje) — keeps briefs and the CGM history aligned
 * when the demo runs on a later date.
 */
@Component
public class JournalSeedLoader {
    private static final Logger log = LoggerFactory.getLogger(JournalSeedLoader.class);
    static final String PATH = "data/journal-seed.json";

    private final JsonMapper json;

    public JournalSeedLoader(JsonMapper json) {
        this.json = json;
    }

    /** Seed entries shifted to end today, oldest first. Empty list if the file is missing/broken. */
    public List<JournalEntry> load() {
        ClassPathResource res = new ClassPathResource(PATH);
        if (!res.exists()) {
            log.warn("{} not found – journal starts empty", PATH);
            return List.of();
        }
        try (InputStream in = res.getInputStream()) {
            return shiftToToday(parse(json.readTree(in)), LocalDate.now(SkopjeTime.ZONE));
        } catch (Exception e) {
            log.warn("Could not read {}: {}", PATH, e.toString());
            return List.of();
        }
    }

    static List<JournalEntry> parse(JsonNode root) {
        List<JournalEntry> out = new ArrayList<>();
        if (root == null || !root.isArray()) return out;
        int i = 0;
        for (JsonNode n : root) {
            i++;
            String ts = text(n, "ts");
            String body = text(n, "text");
            if (ts == null || body == null) continue;
            String id = text(n, "id");
            List<JournalEntry.Attachment> atts = new ArrayList<>();
            JsonNode a = n.path("attachments");
            if (a.isArray()) for (JsonNode x : a) {
                String url = text(x, "url");
                if (url != null) atts.add(new JournalEntry.Attachment(url, orDefault(text(x, "kind"), "image")));
            }
            JsonNode m = n.path("measurements");
            JournalEntry.Measurements meas = new JournalEntry.Measurements(
                    intOrNull(m, "systolic"), intOrNull(m, "diastolic"), intOrNull(m, "pulse"),
                    doubleOrNull(m, "weightKg"), doubleOrNull(m, "glucoseMmol"));
            out.add(new JournalEntry(id == null ? String.format("j-%03d", i) : id,
                    SkopjeTime.format(SkopjeTime.parse(ts)),
                    orDefault(text(n, "kind"), "note"), body, orDefault(text(n, "source"), "text"), atts, meas));
        }
        out.sort(Comparator.comparing(e -> SkopjeTime.parse(e.ts())));
        return out;
    }

    /** Shifts all entries by whole days so the newest entry's date equals {@code today}. */
    static List<JournalEntry> shiftToToday(List<JournalEntry> entries, LocalDate today) {
        if (entries.isEmpty()) return entries;
        LocalDate newest = entries.stream().map(e -> SkopjeTime.zoned(SkopjeTime.parse(e.ts())).toLocalDate())
                .max(Comparator.naturalOrder()).orElse(today);
        long days = ChronoUnit.DAYS.between(newest, today);
        if (days == 0) return entries;
        List<JournalEntry> out = new ArrayList<>(entries.size());
        for (JournalEntry e : entries) {
            // shift in local time so 07:30 stays 07:30 across DST changes
            Instant shifted = SkopjeTime.zoned(SkopjeTime.parse(e.ts())).plusDays(days).toInstant();
            out.add(new JournalEntry(e.id(), SkopjeTime.format(shifted), e.kind(), e.text(), e.source(),
                    e.attachments(), e.measurements()));
        }
        return out;
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n == null ? null : n.get(field);
        if (v == null || v.isNull() || v.isMissingNode()) return null;
        String s = v.asString();
        return s == null || s.isBlank() ? null : s;
    }

    private static String orDefault(String s, String d) {
        return s == null ? d : s;
    }

    private static Integer intOrNull(JsonNode n, String field) {
        JsonNode v = n == null ? null : n.get(field);
        return v == null || v.isNull() || !v.isNumber() ? null : v.asInt();
    }

    private static Double doubleOrNull(JsonNode n, String field) {
        JsonNode v = n == null ? null : n.get(field);
        return v == null || v.isNull() || !v.isNumber() ? null : v.asDouble();
    }
}
