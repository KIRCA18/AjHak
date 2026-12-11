package mk.ajhak.zdravje.knowledge;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

import org.springframework.core.io.FileSystemResource;
import tools.jackson.databind.json.JsonMapper;

/** Plain objects over the real seed data in ../data (no Spring, no DB). */
final class Fixtures {
    static final JsonMapper MAPPER = JsonMapper.builder().build();
    static final ZoneId ZONE = ZoneId.of("Europe/Skopje");
    static final Clock TODAY = Clock.fixed(LocalDate.of(2026, 12, 11).atStartOfDay(ZONE).toInstant(), ZONE);

    static FileSystemResource data(String path) {
        return new FileSystemResource("../data/" + path);
    }

    static JsonPatientRecordService patient() {
        return new JsonPatientRecordService(MAPPER, data("patient.json"), TODAY);
    }

    static GraphDrugCheckService drugs() {
        return new GraphDrugCheckService(new MedicationGraph(MAPPER, data("medications.json")), patient());
    }

    private Fixtures() {}
}
