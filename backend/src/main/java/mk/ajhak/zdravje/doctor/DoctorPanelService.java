package mk.ajhak.zdravje.doctor;

import mk.ajhak.zdravje.alerts.AlertService;
import mk.ajhak.zdravje.api.DoctorAlert;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.api.Lab;
import mk.ajhak.zdravje.api.PanelPatient;
import mk.ajhak.zdravje.api.PatientProfile;
import mk.ajhak.zdravje.api.PatientQuestion;
import mk.ajhak.zdravje.api.WeeklyActivity;
import mk.ajhak.zdravje.chat.ChatLog;
import mk.ajhak.zdravje.journal.JournalService;
import mk.ajhak.zdravje.knowledge.PatientRecordService;
import mk.ajhak.zdravje.telemetry.SkopjeTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The doctor's patient list and each patient's week. The live patient comes from the record, journal, chat log and
 * alerts; the others are synthetic ({@link PanelData}). All summaries are rules ({@link WeeklyRules}), not an LLM.
 */
@Service
public class DoctorPanelService {
    private static final Logger log = LoggerFactory.getLogger(DoctorPanelService.class);
    static final Duration WEEK = Duration.ofDays(7);
    static final int KEY_VALUES = 3;
    /** How many weeks back the doctor can page (0 = the last 7 days). */
    public static final int MAX_WEEKS = 4;

    /** The [from, to] window of week {@code week} counted back from {@code now}; week is clamped to 0..MAX_WEEKS-1. */
    record Window(Instant from, Instant to) {
        boolean contains(Instant t) { return !t.isBefore(from) && !t.isAfter(to); }
    }

    static Window window(Instant now, int week) {
        int w = Math.max(0, Math.min(MAX_WEEKS - 1, week));
        Instant to = now.minus(WEEK.multipliedBy(w));
        return new Window(to.minus(WEEK), to);
    }

    private final ObjectProvider<PatientRecordService> records;
    private final JournalService journal;
    private final ChatLog chatLog;
    private final ObjectProvider<AlertService> alerts;
    private final PanelData panel;

    public DoctorPanelService(ObjectProvider<PatientRecordService> records, JournalService journal, ChatLog chatLog,
                              ObjectProvider<AlertService> alerts, PanelData panel) {
        this.records = records;
        this.journal = journal;
        this.chatLog = chatLog;
        this.alerts = alerts;
        this.panel = panel;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void seedOnStartup() {
        try {
            if (chatLog.count() == 0) reseedQuestions();
        } catch (Exception e) {
            log.warn("Chat question seeding skipped: {}", e.toString());
        }
    }

    /** Demo reset: the live patient's questions go back to the seed. */
    public void reseedQuestions() {
        chatLog.deleteAll();
        for (PatientQuestion q : panel.liveQuestions(Instant.now())) chatLog.insert(q, true);
    }

    /** Patients needing attention first (alert, watch, stable), then by name. */
    public List<PanelPatient> patients() {
        Instant now = Instant.now();
        List<PanelPatient> out = new ArrayList<>();
        PatientProfile live = liveProfile();
        if (live != null) out.add(livePatient(live, now));
        for (PanelData.Synthetic s : panel.patients(now)) {
            WeeklyActivity w = synthWeek(s, window(now, 0));
            out.add(new PanelPatient(s.id(), s.fullName(), s.sex(), s.age(), s.city(), false, s.diagnoses(), s.allergies(),
                    s.therapyCount(), s.keyValues(), WeeklyRules.status(w, 0), WeeklyRules.statusReason(w, 0),
                    lastActivity(w), w.counts().questions(), w.counts().entries(), 0));
        }
        Map<String, Integer> rank = Map.of("alert", 0, "watch", 1, "stable", 2);
        out.sort(Comparator.comparing((PanelPatient p) -> rank.getOrDefault(p.status(), 3)).thenComparing(PanelPatient::fullName));
        return out;
    }

    public WeeklyActivity weekly(String id) {
        return weekly(id, 0);
    }

    /** One week of a patient's activity; {@code week} 0 is the last 7 days, 1 the 7 days before, … */
    public WeeklyActivity weekly(String id, int week) {
        Instant now = Instant.now();
        Window win = window(now, week);
        PatientProfile live = liveProfile();
        if (live != null && live.id().equals(id)) return liveWeek(live.id(), win);
        return panel.patients(now).stream().filter(s -> s.id().equals(id)).findFirst()
                .map(s -> synthWeek(s, win))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Непознат пациент."));
    }

    /** The patient's full name, or null for an unknown id. */
    public String fullName(String id) {
        PatientProfile live = liveProfile();
        if (live != null && live.id().equals(id)) return live.fullName();
        return panel.patients(Instant.now()).stream().filter(s -> s.id().equals(id)).findFirst()
                .map(PanelData.Synthetic::fullName).orElse(null);
    }

    // ---------------------------------------------------------------------------------------------------------

    private PatientProfile liveProfile() {
        PatientRecordService r = records.getIfAvailable();
        try {
            return r == null ? null : r.profile();
        } catch (Exception e) {
            log.warn("Patient record unavailable: {}", e.toString());
            return null;
        }
    }

    private WeeklyActivity liveWeek(String id, Window win) {
        List<PatientQuestion> qs = safe(() -> chatLog.between(win.from(), win.to()));
        List<JournalEntry> es = safe(() -> journal.between(win.from(), win.to()));
        return WeeklyRules.build(id, win.from(), win.to(), qs, es);
    }

    private static WeeklyActivity synthWeek(PanelData.Synthetic s, Window win) {
        return WeeklyRules.build(s.id(), win.from(), win.to(),
                s.questions().stream().filter(q -> win.contains(SkopjeTime.parse(q.ts()))).toList(),
                s.entries().stream().filter(e -> win.contains(SkopjeTime.parse(e.ts()))).toList());
    }

    private PanelPatient livePatient(PatientProfile p, Instant now) {
        WeeklyActivity w = liveWeek(p.id(), window(now, 0));
        int open = openAlerts();
        List<PanelPatient.Diagnosis> dx = new ArrayList<>();
        List<String> allergies = new ArrayList<>();
        int therapy = 0;
        for (Fact f : p.facts()) {
            switch (f.kind()) {
                case "diagnosis" -> dx.add(new PanelPatient.Diagnosis(f.code(), f.label(), f.since()));
                case "allergy" -> allergies.add(f.label().replaceFirst("(?iu)^алергија на\\s+", ""));
                case "therapy" -> therapy++;
                default -> { }
            }
        }
        return new PanelPatient(p.id(), p.fullName(), p.sex(), p.age(), p.city(), true, dx, allergies, therapy,
                keyValues(p.labs()), WeeklyRules.status(w, open), WeeklyRules.statusReason(w, open), lastActivity(w),
                w.counts().questions(), w.counts().entries(), open);
    }

    /** Latest value per lab code, abnormal ones first. */
    static List<PanelPatient.KeyValue> keyValues(List<Lab> labs) {
        if (labs == null) return List.of();
        Map<String, Lab> latest = new LinkedHashMap<>();
        for (Lab l : labs) {
            Lab cur = latest.get(l.code());
            if (cur == null || l.date().compareTo(cur.date()) > 0) latest.put(l.code(), l);
        }
        return latest.values().stream()
                .sorted(Comparator.comparing((Lab l) -> "normal".equals(l.flag()) ? 1 : 0).thenComparing(Lab::date, Comparator.reverseOrder()))
                .limit(KEY_VALUES)
                .map(l -> new PanelPatient.KeyValue(l.code(), SkopjeTime.mk(l.value()) + " " + l.unit(),
                        "normal".equals(l.flag()) ? null : l.flag()))
                .toList();
    }

    private int openAlerts() {
        AlertService a = alerts.getIfAvailable();
        if (a == null) return 0;
        List<DoctorAlert> list = safe(a::list);
        return (int) list.stream().filter(x -> !x.acknowledged()
                && ("critical".equals(x.priority()) || "high".equals(x.priority()))).count();
    }

    private static String lastActivity(WeeklyActivity w) {
        String q = w.questions().isEmpty() ? null : w.questions().get(0).ts();
        String e = w.entries().isEmpty() ? null : w.entries().get(0).ts();
        if (q == null) return e;
        if (e == null) return q;
        return SkopjeTime.parse(q).isAfter(SkopjeTime.parse(e)) ? q : e;
    }

    private interface Query<T> { List<T> get() throws Exception; }

    private static <T> List<T> safe(Query<T> q) {
        try {
            List<T> r = q.get();
            return r == null ? List.of() : r;
        } catch (Exception e) {
            log.warn("Doctor panel query failed: {}", e.toString());
            return List.of();
        }
    }
}
