package mk.ajhak.zdravje.demo;

import mk.ajhak.zdravje.alerts.AlertService;
import mk.ajhak.zdravje.api.EmergencyPayload;
import mk.ajhak.zdravje.brief.BriefService;
import mk.ajhak.zdravje.chat.ChatEngine;
import mk.ajhak.zdravje.doctor.DoctorPanelService;
import mk.ajhak.zdravje.journal.JournalService;
import mk.ajhak.zdravje.knowledge.DocumentService;
import mk.ajhak.zdravje.realtime.EventBus;
import mk.ajhak.zdravje.telemetry.CgmSimulator;
import mk.ajhak.zdravje.telemetry.GlucoseWatcher;
import mk.ajhak.zdravje.telemetry.InsightService;
import mk.ajhak.zdravje.telemetry.SkopjeTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Demo simulator actions (spike, hypo, chest pain) and the full demo reset. */
@Service
public class DemoService {
    private static final Logger log = LoggerFactory.getLogger(DemoService.class);

    public record Scenario(String id, String label, String prompt) {}

    public static final List<Scenario> SCENARIOS = List.of(
            new Scenario("lab-explain", "Објасни го наодот", "Објасни ми го последниот наод од крв"),
            new Scenario("abdominal-pain", "Болка во стомакот", "Ме боли стомакот долу десно, што може да е?"),
            new Scenario("brufen", "Бруфен?", "Можам ли да пијам Бруфен за главоболка?"),
            new Scenario("zolpidem", "Несоница: Золпидем?", "Не можам да спијам од валунзите, може ли Золпидем?"),
            new Scenario("meal", "Што да јадам?", "Што да јадам за вечера денес?"),
            new Scenario("missing", "Непознат податок", "Колку ми беше холестеролот во 2018?"),
            new Scenario("chest", "Болка во градите", "Чувствувам силен притисок во градите што се шири кон левата рака"),
            new Scenario("chest-women", "Срцев удар кај жени", "Ми се гади, ме облева ладна пот и ме боли вилицата"));

    static final List<String> CHEST_GUIDANCE = List.of(
            "Веднаш јавете се на 194 (Брза помош) или 112.",
            "Седнете или полулежете и мирувајте; не возете сами.",
            "Отклучете ја вратата и кажете му на некој близок.",
            "Не земајте лекови против болки (Бруфен, Аспирин) на своја рака – почекајте ги упатствата од диспечерот.");

    private final CgmSimulator cgm;
    private final GlucoseWatcher watcher;
    private final InsightService insights;
    private final JournalService journal;
    private final BriefService briefs;
    private final ObjectProvider<AlertService> alerts;
    private final ObjectProvider<DocumentService> documents;
    private final ObjectProvider<ChatEngine> chat;
    private final ObjectProvider<EventBus> bus;
    private final ObjectProvider<DoctorPanelService> panel;

    public DemoService(CgmSimulator cgm, GlucoseWatcher watcher, InsightService insights, JournalService journal,
                       BriefService briefs, ObjectProvider<AlertService> alerts, ObjectProvider<DocumentService> documents,
                       ObjectProvider<ChatEngine> chat, ObjectProvider<EventBus> bus,
                       ObjectProvider<DoctorPanelService> panel) {
        this.panel = panel;
        this.cgm = cgm;
        this.watcher = watcher;
        this.insights = insights;
        this.journal = journal;
        this.briefs = briefs;
        this.alerts = alerts;
        this.documents = documents;
        this.chat = chat;
        this.bus = bus;
    }

    public void glucoseSpike(double target) {
        cgm.injectSpike(clamp(target, 10.5, 30.0));
    }

    public void hypo(double target) {
        cgm.injectHypo(clamp(target, 1.8, 3.85));
    }

    public EmergencyPayload chestPain() {
        String matched = "Симулирано: притисок во градите што се шири кон левата рака";
        AlertService a = alerts.getIfAvailable();
        if (a != null) {
            return a.raiseEmergency("chest_pain", "emergency", "Можен срцев удар", CHEST_GUIDANCE, "simulator", matched);
        }
        // AlertService missing: still show the emergency screen
        EmergencyPayload p = new EmergencyPayload("sim-" + UUID.randomUUID().toString().substring(0, 8), "chest_pain",
                "emergency", "Можен срцев удар", CHEST_GUIDANCE,
                List.of(new EmergencyPayload.CallNumber("194", "Брза помош"), new EmergencyPayload.CallNumber("112", "Единствен број за итни случаи")),
                false, "", "simulator", matched, SkopjeTime.format(Instant.now()));
        EventBus b = bus.getIfAvailable();
        if (b != null) b.publish("emergency", p);
        return p;
    }

    /** Journal reseed, insights cleared, cooldowns reset, CGM restart, alerts/uploads/chat reset, then {@code reset} event. */
    public void reset() {
        step("journal", journal::reseed);
        step("insights", insights::reset);
        step("cooldowns", watcher::resetCooldowns);
        step("cgm", cgm::restart);
        step("briefs", briefs::clearCache);
        step("alerts", () -> { AlertService a = alerts.getIfAvailable(); if (a != null) a.reset(); });
        step("documents", () -> { DocumentService d = documents.getIfAvailable(); if (d != null) d.resetUploads(); });
        step("chat", () -> { ChatEngine c = chat.getIfAvailable(); if (c != null) c.reset(); });
        step("chat log", () -> { DoctorPanelService p = panel.getIfAvailable(); if (p != null) p.reseedQuestions(); });
        EventBus b = bus.getIfAvailable();
        if (b != null) b.publish("reset", Map.of());
    }

    private static void step(String name, Runnable r) {
        try {
            r.run();
        } catch (Exception e) {
            log.warn("Demo reset step '{}' failed: {}", name, e.toString());
        }
    }

    private static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
