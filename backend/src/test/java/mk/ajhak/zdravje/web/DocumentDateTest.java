package mk.ajhak.zdravje.web;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

class DocumentDateTest {

    @Test
    void usesTheDateWrittenOnTheDocumentNotTheUploadDay() {
        assertEquals("2025-03-14", DocumentController.documentDate("Пациентка: Гордана Петровска, род. 17.04.1973\nДатум: 14.03.2025\nHb 122"));
        assertEquals("2024-01-05", DocumentController.documentDate("Date 5/1/2024"));
    }

    @Test
    void fallsBackToTodayWithoutAPlausibleDate() {
        String today = LocalDate.now(ZoneId.of("Europe/Skopje")).toString();
        assertEquals(today, DocumentController.documentDate("HbA1c 8.1 %"));
        assertEquals(today, DocumentController.documentDate("Датум: 01.01.2999"));
    }
}
