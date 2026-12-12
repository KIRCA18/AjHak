package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.Lab;
import mk.ajhak.zdravje.api.PatientProfile;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.Period;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class PatientRecordTest {

    static final JsonPatientRecordService patient = Fixtures.patient();

    @Test
    void profileAndAge() {
        PatientProfile p = patient.profile();
        assertThat(p.sex()).isEqualTo("F");
        assertThat(p.age()).isEqualTo(53); // born 1973-04-17, today 2026-12-11
        assertThat(p.facts()).isNotEmpty();
        assertThat(patient.fact("F6")).map(f -> f.kind()).contains("surgery");
        assertThat(patient.fact("F17")).map(f -> f.code()).contains("N95.1");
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

    /** The seed uses female reference ranges: the same values would read differently with male ranges. */
    @Test
    void femaleReferenceRanges() {
        assertThat(patient.latestLab("CREA")).map(Lab::refRange).contains("45–84");
        assertThat(patient.latestLab("Hb")).map(Lab::refRange).contains("120–150");
        assertThat(patient.latestLab("HDL")).map(Lab::flag).contains("low");
    }

    /** Every seed eGFR matches its creatinine under CKD-EPI 2021 for the patient's sex and age at the lab date. */
    @Test
    void seedEgfrMatchesCkdEpi2021() {
        PatientProfile p = patient.profile();
        boolean female = "F".equalsIgnoreCase(p.sex());
        LocalDate dob = LocalDate.parse(p.dateOfBirth());
        List<Lab> egfrs = p.labs().stream().filter(l -> "eGFR".equals(l.code())).toList();
        assertThat(egfrs).isNotEmpty();
        for (Lab e : egfrs) {
            Lab crea = p.labs().stream().filter(l -> "CREA".equals(l.code()) && l.date().equals(e.date()))
                    .findFirst().orElseThrow(() -> new AssertionError("no creatinine on " + e.date()));
            int age = Period.between(dob, LocalDate.parse(e.date())).getYears();
            assertThat(ckdEpi2021(crea.value(), age, female)).as("eGFR on " + e.date()).isCloseTo(e.value(), within(1.5));
        }
        // the same creatinine read with the male equation would hide stage G3a
        assertThat(ckdEpi2021(110, 53, false)).isGreaterThan(60);
    }

    /** CKD-EPI 2021 (race-free) creatinine equation; creatinine in µmol/L. */
    static double ckdEpi2021(double creatinineUmol, int age, boolean female) {
        double scr = creatinineUmol / 88.4;
        double kappa = female ? 0.7 : 0.9;
        double alpha = female ? -0.241 : -0.302;
        return 142 * Math.pow(Math.min(scr / kappa, 1), alpha) * Math.pow(Math.max(scr / kappa, 1), -1.200)
                * Math.pow(0.9938, age) * (female ? 1.012 : 1.0);
    }
}
