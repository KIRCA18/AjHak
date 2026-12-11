package mk.ajhak.zdravje.telemetry;

import mk.ajhak.zdravje.alerts.AlertService;
import mk.ajhak.zdravje.api.GlucoseReading;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Applies the deterministic glucose thresholds to every live reading. Actions (alerts, LLM insight) run on a
 * separate worker so a slow model never delays the CGM clock. Cooldown: 10 real minutes per kind.
 */
@Component
public class GlucoseWatcher {
    private static final Logger log = LoggerFactory.getLogger(GlucoseWatcher.class);
    public static final Duration COOLDOWN = Duration.ofMinutes(10);

    static final List<String> GUIDANCE_LOW = List.of(
            "Ако можете да голтате: веднаш земете 15–20 g брз шеќер (3–4 таблети гликоза или 1 лажица шеќер во малку вода).",
            "Не останувајте сами – повикајте некој од семејството.",
            "Ако сте збунети, многу поспани или не можете да голтате – веднаш јавете се на 194 или 112.",
            "Измерете повторно за 15 минути.");
    static final List<String> GUIDANCE_HIGH = List.of(
            "Шеќерот е опасно висок.",
            "Ако имате повраќање, силна жед, збунетост или забрзано дишење – веднаш јавете се на 194 или 112.",
            "Не менувајте сами ја дозата на лековите.",
            "Измерете повторно и известете го матичниот лекар.");

    private final InsightService insights;
    private final ObjectProvider<AlertService> alerts;
    private final GlucoseThresholds.Cooldown cooldown = new GlucoseThresholds.Cooldown(Clock.systemUTC(), COOLDOWN);
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "glucose-watcher");
        t.setDaemon(true);
        return t;
    });

    public GlucoseWatcher(InsightService insights, ObjectProvider<AlertService> alerts) {
        this.insights = insights;
        this.alerts = alerts;
    }

    /** Called on the CGM tick thread for every new live reading. */
    public void onReading(GlucoseReading r) {
        GlucoseThresholds.Level level = GlucoseThresholds.classify(r.mmol());
        if (level == GlucoseThresholds.Level.NONE) return;
        if (!cooldown.tryAcquire(level.kind())) return;
        worker.submit(() -> {
            try {
                handle(level, r);
            } catch (Exception e) {
                log.warn("Glucose action failed for {}: {}", level, e.toString());
            }
        });
    }

    /** Demo reset. */
    public void resetCooldowns() {
        cooldown.reset();
    }

    /** Demo injection: make sure the injected event is not swallowed by an earlier cooldown. */
    public void clearCooldown(String... kinds) {
        for (String k : kinds) cooldown.clear(k);
    }

    private void handle(GlucoseThresholds.Level level, GlucoseReading r) {
        AlertService a = alerts.getIfAvailable();
        String value = SkopjeTime.mk(r.mmol());
        String time = SkopjeTime.hhmm(SkopjeTime.parse(r.ts()));
        switch (level) {
            case EMERGENCY_LOW, EMERGENCY_HIGH -> {
                boolean low = level == GlucoseThresholds.Level.EMERGENCY_LOW;
                if (a != null) a.raiseEmergency("glucose_extreme", "emergency",
                        low ? "Опасно низок шеќер во крвта" : "Опасно висок шеќер во крвта",
                        low ? GUIDANCE_LOW : GUIDANCE_HIGH, "telemetry", "Глукоза " + value + " mmol/L");
            }
            case LOW -> {
                if (a != null) a.raise("high", "glucose", "Низок шеќер: " + value + " mmol/L",
                        summary(r, time, "3,0–3,9 mmol/L → хипогликемија (високо)",
                                "На пациентот му е прикажано правилото 15-15 (15 g брз шеќер, повторно мерење за 15 мин)."),
                        "telemetry", "Глукоза " + value + " mmol/L", null);
                insights.create(InsightService.KIND_LOW, r);
            }
            case HIGH -> {
                if (a != null) a.raise("info", "glucose", "Висок шеќер: " + value + " mmol/L",
                        summary(r, time, "> 13,9 mmol/L → хипергликемија (инфо)",
                                "На пациентот му е прикажан совет за оброк со низок гликемиски индекс и малку сол, прошетка и повторно мерење за 1–2 часа."),
                        "telemetry", "Глукоза " + value + " mmol/L", null);
                insights.create(InsightService.KIND_HIGH, r);
            }
            default -> { }
        }
    }

    private static String summary(GlucoseReading r, String time, String rule, String action) {
        return "**Глукоза (CGM):** " + SkopjeTime.mk(r.mmol()) + " mmol/L, тренд " + Trend.label(r.trend()) + " (" + time + ")\n\n"
                + "**Правило:** " + rule + "\n\n" + action;
    }

    @PreDestroy
    void shutdown() {
        worker.shutdownNow();
    }
}
