package mk.ajhak.zdravje.knowledge;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.Lab;
import mk.ajhak.zdravje.api.PatientProfile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** Patient record from {@code classpath:data/patient.json}. */
@Service
public class JsonPatientRecordService implements PatientRecordService {

    public static final ZoneId ZONE = ZoneId.of("Europe/Skopje");

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PatientData(String id, String fullName, String sex, String dateOfBirth, String city, Integer heightCm,
                       PatientProfile.Doctor primaryDoctor, List<Fact> facts, List<Lab> labs,
                       Map<String, Object> limits, List<PatientProfile.Device> devices) {}

    private final PatientData data;
    private final List<Fact> facts;
    private final List<Lab> labs;
    private final Clock clock;

    @Autowired
    public JsonPatientRecordService(JsonMapper mapper) {
        this(mapper, new ClassPathResource("data/patient.json"), Clock.system(ZONE));
    }

    public JsonPatientRecordService(JsonMapper mapper, Resource resource, Clock clock) {
        this.clock = clock;
        try (InputStream in = resource.getInputStream()) {
            this.data = mapper.readValue(in, PatientData.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read patient record " + resource, e);
        }
        this.facts = data.facts() == null ? List.of() : data.facts().stream().map(JsonPatientRecordService::clean).toList();
        this.labs = data.labs() == null ? List.of() : List.copyOf(data.labs());
    }

    private static Fact clean(Fact f) {
        return new Fact(f.id(), f.kind(), f.label(), f.detail() == null ? "" : f.detail(), f.code(), f.since(),
                f.sourceDocId(), f.excludes() == null ? List.of() : f.excludes(),
                f.excludeTerms() == null ? List.of() : f.excludeTerms(), f.ingredientId(), f.classId(), f.dose(),
                f.schedule());
    }

    @Override
    public PatientProfile profile() {
        return new PatientProfile(data.id(), data.fullName(), data.sex(), data.dateOfBirth(), age(), data.city(),
                data.heightCm() == null ? 0 : data.heightCm(), data.primaryDoctor(), facts, labs,
                data.limits() == null ? Map.of() : data.limits(),
                data.devices() == null ? List.of() : data.devices());
    }

    public int age() {
        try {
            return Period.between(LocalDate.parse(data.dateOfBirth()), LocalDate.now(clock)).getYears();
        } catch (Exception e) {
            return 0;
        }
    }

    @Override
    public List<Fact> facts() {
        return facts;
    }

    @Override
    public Optional<Fact> fact(String id) {
        return facts.stream().filter(f -> f.id().equals(id)).findFirst();
    }

    public List<Lab> labs() {
        return labs;
    }

    /** Most recent value per lab code (insertion order of first appearance). */
    public List<Lab> latestLabs() {
        Map<String, Lab> latest = new LinkedHashMap<>();
        for (Lab l : labs) {
            Lab cur = latest.get(l.code());
            if (cur == null || l.date().compareTo(cur.date()) > 0) latest.put(l.code(), l);
        }
        return new ArrayList<>(latest.values());
    }

    public Optional<Lab> latestLab(String code) {
        return labs.stream().filter(l -> l.code().equalsIgnoreCase(code)).max(Comparator.comparing(Lab::date));
    }

    private Optional<Lab> previousLab(Lab latest) {
        return labs.stream()
                .filter(l -> l.code().equals(latest.code()) && l.date().compareTo(latest.date()) < 0)
                .max(Comparator.comparing(Lab::date));
    }

    @Override
    public String factSheet() {
        StringBuilder sb = new StringBuilder();
        String sex = "M".equalsIgnoreCase(data.sex()) ? "маж" : "F".equalsIgnoreCase(data.sex()) ? "жена" : data.sex();
        sb.append("Пациент: ").append(data.fullName()).append(", ").append(age()).append(" год., ").append(sex)
                .append(", ").append(data.city()).append(". Денешен датум: ").append(LocalDate.now(clock)).append(".\n");

        section(sb, "Потврдени дијагнози", "diagnosis", f ->
                f.label() + (f.code() != null ? " (" + f.code() + ")" : "") + since(f) + dash(f.detail()));

        List<Fact> surgeries = byKind("surgery");
        if (!surgeries.isEmpty()) {
            String excluded = surgeries.stream().flatMap(f -> f.excludes().stream()).distinct()
                    .collect(Collectors.joining(", "));
            sb.append("\nПретходни операции").append(excluded.isEmpty() ? "" : " (ИСКЛУЧЕНИ состојби: " + excluded + ")")
                    .append(":\n");
            for (Fact f : surgeries) {
                sb.append("- [").append(f.id()).append("] ").append(f.label()).append(since(f)).append(dash(f.detail()));
                if (!f.excludes().isEmpty()) {
                    sb.append(" ИСКЛУЧЕНО: ").append(String.join(", ", f.excludes()))
                            .append(" – не смее да се наведе како можна причина.");
                }
                sb.append(tag(f)).append('\n');
            }
        }

        section(sb, "Алергии", "allergy", f -> f.label() + dash(f.detail()));
        section(sb, "Активна терапија", "therapy", f -> f.label()
                + (f.dose() != null ? " " + f.dose() : "") + (f.schedule() != null ? ", " + f.schedule() : "")
                + dash(f.detail()));
        section(sb, "Ограничувања", "limit", f -> f.label() + dash(f.detail()));
        section(sb, "Уреди", "device", f -> f.label() + since(f) + dash(f.detail()));

        Map<String, Object> limits = data.limits() == null ? Map.of() : data.limits();
        if (limits.get("glucoseTargetMmol") instanceof Map<?, ?> g) {
            sb.append("- Целен опсег на гликоза: ").append(g.get("low")).append("–").append(g.get("high"))
                    .append(" mmol/L\n");
        }
        if (limits.get("carbNote") instanceof String note && !note.isBlank()) {
            sb.append("- Исхрана: ").append(note).append('\n');
        }

        List<Lab> latest = latestLabs();
        if (!latest.isEmpty()) {
            sb.append("\nПоследни лабораториски наоди:\n");
            for (Lab l : latest) {
                sb.append("- ").append(l.name()).append(" (").append(l.code()).append("): ").append(num(l.value()))
                        .append(' ').append(l.unit()).append(" (реф. ").append(l.refRange()).append(flagText(l.flag()))
                        .append("), ").append(l.date());
                previousLab(l).ifPresent(p -> sb.append("; претходно ").append(num(p.value())).append(" (")
                        .append(p.date()).append(") [").append(p.sourceDocId()).append(']'));
                sb.append(" [").append(l.sourceDocId()).append("]\n");
            }
        }
        return sb.toString().trim();
    }

    private void section(StringBuilder sb, String title, String kind, java.util.function.Function<Fact, String> line) {
        List<Fact> list = byKind(kind);
        if (list.isEmpty()) return;
        sb.append('\n').append(title).append(":\n");
        for (Fact f : list) sb.append("- [").append(f.id()).append("] ").append(line.apply(f)).append(tag(f)).append('\n');
    }

    private List<Fact> byKind(String kind) {
        return facts.stream().filter(f -> kind.equals(f.kind())).toList();
    }

    private static String since(Fact f) {
        return f.since() != null ? ", од " + f.since() : "";
    }

    private static String dash(String s) {
        return s == null || s.isBlank() ? "" : " – " + s;
    }

    private static String tag(Fact f) {
        return f.sourceDocId() != null ? " [" + f.sourceDocId() + "]" : "";
    }

    private static String flagText(String flag) {
        if (flag == null) return "";
        return switch (flag) {
            case "high" -> ", покачено";
            case "low" -> ", намалено";
            default -> "";
        };
    }

    static String num(double v) {
        return BigDecimal.valueOf(v).stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
