package mk.ajhak.zdravje.knowledge;

import static org.junit.jupiter.api.Assertions.*;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import mk.ajhak.zdravje.knowledge.PatientIdentity.Verdict;
import org.junit.jupiter.api.Test;

class PatientIdentityTest {

    static final String GORDANA = "Гордана Петровска";

    @Test
    void ownDocumentMatchesInCyrillicLatinAndWithInitials() {
        assertEquals(Verdict.MATCH, PatientIdentity.check(GORDANA, "**Пациентка:** Гордана Петровска, ж., род. 17.04.1973, Скопје").verdict());
        assertEquals(Verdict.MATCH, PatientIdentity.check(GORDANA, "LABORATORY\nPatient: PETROVSKA GORDANA 17.04.1973").verdict());
        assertEquals(Verdict.MATCH, PatientIdentity.check(GORDANA, "Име и презиме: Г. Петровска").verdict());
        assertEquals(Verdict.MATCH, PatientIdentity.check(GORDANA, "Ime i prezime: Gordana Petrovska").verdict());
    }

    @Test
    void someoneElsesDocumentIsForeign() {
        PatientIdentity.Result r = PatientIdentity.check(GORDANA, "Биохемиски наод\nПациент: Марко Николовски, м., 61 год.\nHbA1c 6.2 %");
        assertTrue(r.foreign());
        assertEquals("Марко Николовски", r.foundName());
        assertTrue(PatientIdentity.check(GORDANA, "Пациентка: Марија Петровска").foreign(), "same surname, other person");
        assertTrue(PatientIdentity.check(GORDANA, "Patient: John Smith").foreign());
    }

    @Test
    void noNameOnTheDocumentIsUnknownNotForeign() {
        assertEquals(Verdict.UNKNOWN, PatientIdentity.check(GORDANA, "Гликемија 7.1 mmol/L\nHbA1c 8.1 %").verdict());
        assertEquals(Verdict.UNKNOWN, PatientIdentity.check(GORDANA, "Име и презиме: ________\nHb 122 g/L").verdict());
        assertEquals(Verdict.UNKNOWN, PatientIdentity.check(GORDANA, "Пациентка на 53 год. со DM typus 2").verdict());
    }

    @Test
    void everySeedDocumentBelongsToThePatient() throws Exception {
        for (int i = 1; i <= 10; i++) {
            try (InputStream in = getClass().getResourceAsStream("/data/documents/D" + i + ".md")) {
                assertNotNull(in, "D" + i);
                String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                assertFalse(PatientIdentity.check(GORDANA, text).foreign(), "D" + i + " must not read as another patient");
            }
        }
    }
}
