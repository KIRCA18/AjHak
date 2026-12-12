package mk.ajhak.zdravje.alerts;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;

import mk.ajhak.zdravje.api.DoctorAlert;
import mk.ajhak.zdravje.api.EmergencyPayload;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.GlucoseReading;
import mk.ajhak.zdravje.api.Lab;
import mk.ajhak.zdravje.api.PatientProfile;
import mk.ajhak.zdravje.knowledge.PatientRecordService;
import mk.ajhak.zdravje.telemetry.GlucoseService;
import org.junit.jupiter.api.Test;

class DefaultAlertServiceTest {

    record Published(String event, Object payload) {}

    static final class MemStore implements AlertStore {
        final List<DoctorAlert> rows = new ArrayList<>();
        @Override public void insert(DoctorAlert a) { rows.add(0, a); }
        @Override public List<DoctorAlert> list() { return List.copyOf(rows); }
        @Override public Optional<DoctorAlert> find(String id) { return rows.stream().filter(a -> a.id().equals(id)).findFirst(); }
        @Override public Optional<DoctorAlert> acknowledge(String id, String at) {
            for (int i = 0; i < rows.size(); i++) {
                DoctorAlert a = rows.get(i);
                if (a.id().equals(id)) {
                    DoctorAlert b = new DoctorAlert(a.id(), a.createdAt(), a.priority(), a.kind(), a.title(), a.summary(),
                            a.triggeredBy(), a.matchedText(), a.vitals(), true, at, a.briefId());
                    rows.set(i, b);
                    return Optional.of(b);
                }
            }
            return Optional.empty();
        }
        @Override public void clear() { rows.clear(); }
    }

    static PatientProfile profile() {
        List<Fact> facts = List.of(
                new Fact("F1", "diagnosis", "Дијабетес мелитус тип 2", "", "E11", null, "D3", List.of(), List.of(), null, null, null, null),
                new Fact("F6", "surgery", "Отстранет апендикс (2019)", "", null, null, "D4", List.of("апендицитис"), List.of(), null, null, null, null),
                new Fact("F7", "allergy", "Алергија на пеницилин", "", null, null, "D1", List.of(), List.of(), null, "penicillins", null, null),
                new Fact("F8", "therapy", "Глукофаж (метформин)", "", null, null, "D3", List.of(), List.of(), "metformin", null, "1000 mg", "2× дневно"));
        List<Lab> labs = List.of(
                new Lab("HbA1c", "Гликиран хемоглобин", 7.4, "%", "4–6", "high", "2026-05-14", "D5"),
                new Lab("HbA1c", "Гликиран хемоглобин", 8.1, "%", "4–6", "high", "2026-11-20", "D6"),
                new Lab("Na", "Натриум", 139, "mmol/L", "135–145", "normal", "2026-11-20", "D6"));
        return new PatientProfile("p-001", "Гордана Петровска", "F", "1973-04-17", 53, "Скопје", 164,
                new PatientProfile.Doctor("д-р Весна Стојановска", "ПЗУ", "02"), facts, labs, Map.of(), List.of());
    }

    final List<Published> bus = new ArrayList<>();
    final MemStore store = new MemStore();

    DefaultAlertService service(GlucoseService glucose) {
        PatientRecordService records = new PatientRecordService() {
            @Override public PatientProfile profile() { return DefaultAlertServiceTest.profile(); }
            @Override public List<Fact> facts() { return profile().facts(); }
            @Override public Optional<Fact> fact(String id) { return Optional.empty(); }
            @Override public String factSheet() { return ""; }
        };
        return DefaultAlertService.create(store, (e, p) -> bus.add(new Published(e, p)), () -> records, () -> glucose);
    }

    @Test
    void raiseEmergencyPersistsCriticalAlertAndPublishesAlertThenEmergency() {
        GlucoseService g = new GlucoseService() {
            @Override public List<GlucoseReading> history(int hours) { return List.of(); }
            @Override public Optional<GlucoseReading> latest() { return Optional.of(new GlucoseReading("2026-12-11T10:10:00+01:00", 9.2, "rising")); }
        };
        EmergencyPayload ep = service(g).raiseEmergency("chest_pain", "emergency", "Можен срцев удар",
                List.of("Седнете."), "chat", "ме стега во градите");

        assertTrue(ep.alertId().matches("a-[0-9a-f]{10}"));
        assertEquals(List.of("194", "112"), ep.callNumbers().stream().map(EmergencyPayload.CallNumber::number).toList());
        assertEquals("Брза помош", ep.callNumbers().get(0).label());
        assertTrue(ep.doctorNotified());
        assertEquals("д-р Весна Стојановска", ep.doctorName());
        assertTrue(ep.createdAt().matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\+0[12]:00"), ep.createdAt());

        assertEquals(List.of("alert", "emergency"), bus.stream().map(Published::event).toList());
        DoctorAlert a = store.rows.get(0);
        assertEquals(ep.alertId(), a.id());
        assertEquals("critical", a.priority());
        assertEquals("emergency", a.kind());
        assertEquals(9.2, a.vitals().glucoseMmol());
        assertEquals("rising", a.vitals().glucoseTrend());
        String s = a.summary();
        assertTrue(s.contains("Гордана Петровска") && s.contains("53 г.") && s.contains("(Ж)"), s);
        assertTrue(s.contains("„ме стега во градите“"));
        assertTrue(s.contains("E11 Дијабетес мелитус тип 2"));
        assertTrue(s.contains("Глукофаж (метформин), 1000 mg, 2× дневно"));
        assertTrue(s.contains("Алергија на пеницилин"));
        assertTrue(s.contains("9.2 mmol/L"));
        assertTrue(s.contains("HbA1c 8.1 %"), "latest lab only: " + s);
        assertFalse(s.contains("HbA1c 7.4"));
    }

    @Test
    void worksWithoutGlucoseService() {
        service(null).raiseEmergency("stroke", "emergency", "Можен мозочен удар", List.of(), "journal", null);
        DoctorAlert a = store.rows.get(0);
        assertNull(a.vitals().glucoseMmol());
        assertTrue(a.summary().contains("нема податок"));
    }

    @Test
    void acknowledgePublishesAlertAck() {
        DefaultAlertService svc = service(null);
        DoctorAlert a = svc.raise("info", "brief", "Пред-посета", "md", "doctor", null, "b-1");
        DoctorAlert acked = svc.acknowledge(a.id());
        assertTrue(acked.acknowledged());
        assertNotNull(acked.acknowledgedAt());
        assertEquals(new Published("alert_ack", Map.of("id", a.id())), bus.get(bus.size() - 1));
        assertThrows(NoSuchElementException.class, () -> svc.acknowledge("a-missing"));
    }
}
