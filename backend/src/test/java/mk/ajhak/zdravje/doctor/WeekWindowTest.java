package mk.ajhak.zdravje.doctor;

import mk.ajhak.zdravje.telemetry.SkopjeTime;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;

class WeekWindowTest {
    static final Instant NOW = SkopjeTime.parse("2026-12-12T12:00:00+01:00");

    @Test
    void weekZeroIsTheLastSevenDays() {
        DoctorPanelService.Window w = DoctorPanelService.window(NOW, 0);
        assertEquals(NOW, w.to());
        assertEquals(NOW.minus(Duration.ofDays(7)), w.from());
    }

    @Test
    void earlierWeeksAreContiguous() {
        DoctorPanelService.Window w0 = DoctorPanelService.window(NOW, 0);
        DoctorPanelService.Window w1 = DoctorPanelService.window(NOW, 1);
        assertEquals(w0.from(), w1.to());
        assertTrue(w1.contains(SkopjeTime.parse("2026-12-02T09:00:00+01:00")));
        assertFalse(w1.contains(SkopjeTime.parse("2026-12-06T09:00:00+01:00")));
    }

    @Test
    void weekIsClamped() {
        assertEquals(DoctorPanelService.window(NOW, 0), DoctorPanelService.window(NOW, -3));
        assertEquals(DoctorPanelService.window(NOW, DoctorPanelService.MAX_WEEKS - 1), DoctorPanelService.window(NOW, 99));
    }
}
