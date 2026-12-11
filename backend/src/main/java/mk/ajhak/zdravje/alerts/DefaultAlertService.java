package mk.ajhak.zdravje.alerts;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.function.Supplier;

import mk.ajhak.zdravje.api.DoctorAlert;
import mk.ajhak.zdravje.api.EmergencyPayload;
import mk.ajhak.zdravje.api.GlucoseReading;
import mk.ajhak.zdravje.api.PatientProfile;
import mk.ajhak.zdravje.knowledge.PatientRecordService;
import mk.ajhak.zdravje.realtime.EventBus;
import mk.ajhak.zdravje.telemetry.GlucoseService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class DefaultAlertService implements AlertService {

    private static final Logger log = LoggerFactory.getLogger(DefaultAlertService.class);

    public static final List<EmergencyPayload.CallNumber> CALL_NUMBERS = List.of(
            new EmergencyPayload.CallNumber("194", "Брза помош"),
            new EmergencyPayload.CallNumber("112", "Итни служби"));

    private final AlertStore store;
    private final EventBus bus;
    private final Supplier<PatientRecordService> records;
    private final Supplier<GlucoseService> glucose;

    @Autowired
    public DefaultAlertService(AlertStore store, EventBus bus, ObjectProvider<PatientRecordService> records,
                               ObjectProvider<GlucoseService> glucose) {
        this(store, bus, (Supplier<PatientRecordService>) records::getIfAvailable,
                (Supplier<GlucoseService>) glucose::getIfAvailable);
    }

    /** Plain-object factory (tests, no Spring). */
    public static DefaultAlertService create(AlertStore store, EventBus bus, Supplier<PatientRecordService> records,
                                             Supplier<GlucoseService> glucose) {
        return new DefaultAlertService(store, bus, records, glucose);
    }

    private DefaultAlertService(AlertStore store, EventBus bus, Supplier<PatientRecordService> records,
                                Supplier<GlucoseService> glucose) {
        this.store = store;
        this.bus = bus;
        this.records = records;
        this.glucose = glucose;
    }

    @Override
    public EmergencyPayload raiseEmergency(String ruleId, String severity, String title, List<String> guidance,
                                           String triggeredBy, String matchedText) {
        String createdAt = AlertTimes.now();
        PatientProfile profile = profile();
        GlucoseReading reading = latestGlucose();
        String summary = ClinicalSummary.emergency(profile, title, severity, triggeredBy, matchedText, reading, createdAt);
        DoctorAlert alert = new DoctorAlert(AlertTimes.shortId("a"), createdAt, "critical", "emergency", title, summary,
                triggeredBy, matchedText, vitals(reading), false, null, null);
        persist(alert);

        String doctorName = profile != null && profile.primaryDoctor() != null ? profile.primaryDoctor().name() : "вашиот матичен лекар";
        EmergencyPayload payload = new EmergencyPayload(alert.id(), ruleId, severity == null ? "emergency" : severity,
                title, guidance == null ? List.of() : List.copyOf(guidance), CALL_NUMBERS, true, doctorName,
                triggeredBy, matchedText, createdAt);
        bus.publish("alert", alert);
        bus.publish("emergency", payload);
        return payload;
    }

    @Override
    public DoctorAlert raise(String priority, String kind, String title, String summaryMarkdown, String triggeredBy,
                             String matchedText, String briefId) {
        DoctorAlert alert = new DoctorAlert(AlertTimes.shortId("a"), AlertTimes.now(), priority, kind, title,
                summaryMarkdown == null ? "" : summaryMarkdown, triggeredBy, matchedText, vitals(latestGlucose()),
                false, null, briefId);
        persist(alert);
        bus.publish("alert", alert);
        return alert;
    }

    @Override
    public List<DoctorAlert> list() {
        return store.list();
    }

    @Override
    public DoctorAlert acknowledge(String id) {
        DoctorAlert alert = store.acknowledge(id, AlertTimes.now())
                .orElseThrow(() -> new NoSuchElementException("alert " + id));
        bus.publish("alert_ack", java.util.Map.of("id", alert.id()));
        return alert;
    }

    @Override
    public void reset() {
        store.clear();
    }

    private void persist(DoctorAlert alert) {
        try {
            store.insert(alert);
        } catch (RuntimeException e) {
            // the patient-facing emergency must still go out even if the DB hiccups
            log.error("Could not persist alert {}: {}", alert.id(), e.toString());
        }
    }

    private PatientProfile profile() {
        try {
            PatientRecordService r = records.get();
            return r == null ? null : r.profile();
        } catch (RuntimeException e) {
            log.warn("Patient profile unavailable for alert summary: {}", e.toString());
            return null;
        }
    }

    private GlucoseReading latestGlucose() {
        try {
            GlucoseService g = glucose.get();
            return g == null ? null : g.latest().orElse(null);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static DoctorAlert.Vitals vitals(GlucoseReading r) {
        return r == null ? new DoctorAlert.Vitals(null, null) : new DoctorAlert.Vitals(r.mmol(), r.trend());
    }
}
