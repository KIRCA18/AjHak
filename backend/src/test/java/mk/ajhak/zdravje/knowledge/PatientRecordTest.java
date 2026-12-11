package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.PatientProfile;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PatientRecordTest {

    static final JsonPatientRecordService patient = Fixtures.patient();

    @Test
    void profileAndAge() {
        PatientProfile p = patient.profile();
        assertThat(p.age()).isEqualTo(64); // born 1962-04-17, today 2026-12-11
        assertThat(p.facts()).isNotEmpty();
        assertThat(patient.fact("F6")).map(f -> f.kind()).contains("surgery");
        assertThat(patient.latestLab("eGFR")).map(l -> l.value()).contains(52.0);
        assertThat(patient.latestLab("K")).map(l -> l.sourceDocId()).contains("D6");
    }

    @Test
    void factSheetHasAllSectionsWithTags() {
        String s = patient.factSheet();
        assertThat(s).contains("Потврдени дијагнози", "Претходни операции (ИСКЛУЧЕНИ состојби: апендицитис)", "Алергии",
                "Активна терапија", "Ограничувања", "Последни лабораториски наоди");
        assertThat(s).contains("[F6]", "[D4]", "[F7]", "[F8]");
        assertThat(s).contains("8,1").contains("претходно 7,4");
    }
}
