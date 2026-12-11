package mk.ajhak.zdravje.telemetry;

import mk.ajhak.zdravje.api.GlucoseReading;
import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.journal.JournalSeedLoader;
import mk.ajhak.zdravje.realtime.EventBus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Simulated CGM ({@link GlucoseService}). In memory, no DB.
 * <p>
 * Real-time clock: at startup (and on {@link #restart()}) 7 days of 5-minute readings are generated ending at the
 * real "now". Every {@code app.telemetry.tick-seconds} (default 5 s) a reading stamped with the real time (value =
 * daily curve for that time of day, plus any demo excursion) is published as {@code glucose} on the EventBus and
 * checked against the thresholds. The history buffer keeps ~one reading per 5 min (see {@link CgmEngine}).
 * Journal glucose measurements/meal times (journal-seed.json) are used as anchors so the CGM curve matches the
 * journal's evening highs.
 */
@Service
public class CgmSimulator implements GlucoseService, SmartLifecycle {
    private static final Logger log = LoggerFactory.getLogger(CgmSimulator.class);
    public static final long SEED = 20261211L;

    private final int tickSeconds;
    private final ObjectProvider<EventBus> bus;
    private final GlucoseWatcher watcher;
    private final CgmEngine engine;
    private ScheduledExecutorService scheduler;
    private volatile boolean running;

    public CgmSimulator(@Value("${app.telemetry.tick-seconds:5}") int tickSeconds, JournalSeedLoader seed,
                        ObjectProvider<EventBus> bus, GlucoseWatcher watcher) {
        this.tickSeconds = Math.max(1, tickSeconds);
        this.bus = bus;
        this.watcher = watcher;
        this.engine = new CgmEngine(modelFromJournal(seed.load()));
        this.engine.restart(Instant.now());
        log.info("CGM simulator: {} readings of history, tick every {} s", engine.storedCount(), this.tickSeconds);
    }

    static GlucoseModel modelFromJournal(List<JournalEntry> entries) {
        List<GlucoseModel.Anchor> anchors = new ArrayList<>();
        List<GlucoseModel.MealHint> meals = new ArrayList<>();
        for (JournalEntry e : entries) {
            Instant ts;
            try { ts = SkopjeTime.parse(e.ts()); } catch (Exception ex) { continue; }
            if (e.measurements() != null && e.measurements().glucoseMmol() != null) {
                anchors.add(new GlucoseModel.Anchor(ts, e.measurements().glucoseMmol()));
            }
            if ("meal".equals(e.kind())) meals.add(new GlucoseModel.MealHint(ts));
        }
        return new GlucoseModel(SEED, anchors, meals);
    }

    // ------------------------------------------------------------------------------------- GlucoseService

    @Override
    public List<GlucoseReading> history(int hours) {
        return engine.history(hours, Instant.now());
    }

    @Override
    public Optional<GlucoseReading> latest() {
        return engine.latest();
    }

    // ------------------------------------------------------------------------------------- demo controls

    /** Ramps up over 4 ticks (~20 s) to {@code target}, then decays over 12 ticks. */
    public void injectSpike(double target) {
        watcher.clearCooldown("glucose_high", "glucose_extreme");
        engine.injectSpike(target);
    }

    /** Ramps down over 4 ticks (~20 s) to {@code target}, then recovers over 12 ticks. */
    public void injectHypo(double target) {
        watcher.clearCooldown("glucose_low", "glucose_extreme");
        engine.injectHypo(target);
    }

    /** Regenerates the 7-day history ending now and clears any excursion. */
    public void restart() {
        engine.restart(Instant.now());
    }

    void tick() {
        try {
            GlucoseReading r = engine.tick(Instant.now());
            EventBus b = bus.getIfAvailable();
            if (b != null) b.publish("glucose", r);
            watcher.onReading(r);
        } catch (Throwable t) {
            log.warn("CGM tick failed: {}", t.toString());
        }
    }

    // ------------------------------------------------------------------------------------- lifecycle

    @Override
    public synchronized void start() {
        if (running) return;
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "cgm-tick");
            t.setDaemon(true);
            return t;
        });
        scheduler.scheduleAtFixedRate(this::tick, tickSeconds, tickSeconds, TimeUnit.SECONDS);
        running = true;
    }

    @Override
    public synchronized void stop() {
        if (scheduler != null) scheduler.shutdownNow();
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
