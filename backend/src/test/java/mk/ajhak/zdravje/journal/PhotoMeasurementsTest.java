package mk.ajhak.zdravje.journal;

import mk.ajhak.zdravje.api.JournalEntry;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PhotoMeasurementsTest {
    static void assertBp(String text, Integer sys, Integer dia, Integer pulse) {
        JournalEntry.Measurements m = PhotoMeasurements.read(text, null);
        assertEquals(sys, m.systolic(), text);
        assertEquals(dia, m.diastolic(), text);
        assertEquals(pulse, m.pulse(), text);
    }

    @Test
    void monitorScreenInBothOcrOrders() {
        assertBp("Blood Pressure\nSYS\nmmHg\n148\nDIA\nmmHg\n92\nPUL\n/min\n76", 148, 92, 76);
        assertBp("148\nSYS\nmmHg\n92\nDIA\nmmHg\n76\nPUL\n/min", 148, 92, 76);
    }

    @Test
    void htmlTablesFromARealMonitorPhoto() {
        String ocr = "<table><tr><td>intelli sense</td></tr></table>\n<table><tr><td>SYS</td></tr></table>\n"
                + "<table><tr><td>140</td></tr></table>\n<table><tr><td>DIA</td></tr></table>\n"
                + "<table><tr><td>90</td></tr></table>\n<table><tr><td>85</td></tr></table>\n"
                + "<table><tr><td>PULSE<br/>/min</td></tr></table>\n<table><tr><td>START</td></tr></table>\n"
                + "<table><tr><td>STOP</td></tr></table>";
        assertBp(ocr, 140, 90, 85);
    }

    @Test
    void writtenPressure() {
        assertBp("Притисок: 135/85, пулс 70", 135, 85, 70);
        assertBp("120/80 mmHg", 120, 80, null);
    }

    @Test
    void nothingIsReadWithoutAUnitOrLabel() {
        assertBp("Рок на употреба 12/27", null, null, null);
        assertBp("148/92", null, null, null);
        assertBp("SYS DIA\n80\n120", null, null, null);
        assertBp("120/80 mmHg " + "x".repeat(PhotoMeasurements.MAX_DEVICE_TEXT), null, null, null);
        assertTrue(PhotoMeasurements.isEmpty(PhotoMeasurements.read(null, null)));
    }

    @Test
    void glucoseNeedsUnitAndASingleNumber() {
        assertEquals(7.4, PhotoMeasurements.read("7,4\nmmol/L", null).glucoseMmol());
        assertNull(PhotoMeasurements.read("7,4", null).glucoseMmol());
        assertNull(PhotoMeasurements.read("Глукоза 7,4 mmol/L, холестерол 5,2 mmol/L", null).glucoseMmol());
    }
}
