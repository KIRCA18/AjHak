package mk.ajhak.zdravje.doctor;

import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.api.PanelPatient;
import mk.ajhak.zdravje.api.PatientQuestion;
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
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** Reads {@code classpath:data/panel.json}: the synthetic patients of the doctor's list and the live patient's seed questions. */
@Component
public class PanelData {
    private static final Logger log = LoggerFactory.getLogger(PanelData.class);
    static final String PATH = "data/panel.json";

    /** A synthetic patient: everything the list and the weekly view need, with times resolved against "now". */
    public record Synthetic(String id, String fullName, String sex, int age, String city,
                            List<PanelPatient.Diagnosis> diagnoses, List<String> allergies, int therapyCount,
                            List<PanelPatient.KeyValue> keyValues, List<PatientQuestion> questions,
                            List<JournalEntry> entries) {}

    private final JsonNode root;

    public PanelData(JsonMapper json) {
        JsonNode r = json.createObjectNode();
        ClassPathResource res = new ClassPathResource(PATH);
        if (res.exists()) {
            try (InputStream in = res.getInputStream()) {
                r = json.readTree(in);
            } catch (Exception e) {
                log.warn("{} could not be read: {}", PATH, e.toString());
            }
        } else {
            log.warn("{} not found – the doctor's list shows only the live patient", PATH);
        }
        this.root = r;
    }

    public List<PatientQuestion> liveQuestions(Instant now) {
        return questions(root.path("liveQuestions"), "lq", now);
    }

    public List<Synthetic> patients(Instant now) {
        List<Synthetic> out = new ArrayList<>();
        for (JsonNode p : root.path("patients")) {
            String id = p.path("id").asString("");
            if (id.isBlank()) continue;
            List<PanelPatient.Diagnosis> dx = new ArrayList<>();
            for (JsonNode d : p.path("diagnoses")) {
                dx.add(new PanelPatient.Diagnosis(text(d, "code"), d.path("label").asString(""), text(d, "since")));
            }
            List<String> allergies = new ArrayList<>();
            for (JsonNode a : p.path("allergies")) allergies.add(a.asString(""));
            List<PanelPatient.KeyValue> kv = new ArrayList<>();
            for (JsonNode k : p.path("keyValues")) {
                kv.add(new PanelPatient.KeyValue(k.path("label").asString(""), k.path("value").asString(""), text(k, "flag")));
            }
            List<JournalEntry> entries = new ArrayList<>();
            int i = 0;
            for (JsonNode e : p.path("entries")) {
                JsonNode m = e.path("measurements");
                entries.add(new JournalEntry(id + "-j" + (i++), SkopjeTime.format(at(e, now)),
                        e.path("kind").asString("note"), e.path("text").asString(""), e.path("source").asString("text"),
                        List.of(), new JournalEntry.Measurements(integer(m, "systolic"), integer(m, "diastolic"),
                        integer(m, "pulse"), decimal(m, "weightKg"), decimal(m, "glucoseMmol"))));
            }
            out.add(new Synthetic(id, p.path("fullName").asString(""), p.path("sex").asString(""), p.path("age").asInt(0),
                    p.path("city").asString(""), List.copyOf(dx), List.copyOf(allergies), p.path("therapyCount").asInt(0),
                    List.copyOf(kv), questions(p.path("questions"), id + "-q", now), List.copyOf(entries)));
        }
        return out;
    }

    private static List<PatientQuestion> questions(JsonNode arr, String prefix, Instant now) {
        List<PatientQuestion> out = new ArrayList<>();
        int i = 0;
        for (JsonNode q : arr) {
            out.add(new PatientQuestion(prefix + (i++), SkopjeTime.format(at(q, now)), q.path("topic").asString("general"),
                    q.path("text").asString(""), q.path("emergency").asBoolean(false)));
        }
        return out;
    }

    /** Today minus daysAgo at HH:mm (Skopje); never later than now. */
    static Instant at(JsonNode n, Instant now) {
        LocalDate day = SkopjeTime.zoned(now).toLocalDate().minusDays(n.path("daysAgo").asInt(0));
        LocalTime time;
        try {
            time = LocalTime.parse(n.path("time").asString("09:00"));
        } catch (Exception e) {
            time = LocalTime.of(9, 0);
        }
        Instant t = day.atTime(time).atZone(SkopjeTime.ZONE).toInstant();
        return t.isAfter(now) ? now.minusSeconds(60) : t;
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() ? null : v.asString();
    }

    private static Integer integer(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() ? null : v.asInt();
    }

    private static Double decimal(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() ? null : v.asDouble();
    }
}
