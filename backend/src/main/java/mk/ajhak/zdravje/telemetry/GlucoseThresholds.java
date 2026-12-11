package mk.ajhak.zdravje.telemetry;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/**
 * Deterministic glucose rules (docs/API.md "Telemetry"): the rules decide, Vezilka only explains.
 * {@code < 3.0} or {@code > 20.0} → emergency; {@code 3.0–3.9} → low; {@code > 13.9} → high.
 */
public final class GlucoseThresholds {
    public static final double EMERGENCY_LOW = 3.0;
    public static final double EMERGENCY_HIGH = 20.0;
    public static final double TARGET_LOW = 3.9;
    public static final double TARGET_HIGH = 10.0;
    public static final double HIGH = 13.9;

    public enum Level {
        EMERGENCY_LOW("glucose_extreme"), EMERGENCY_HIGH("glucose_extreme"), LOW("glucose_low"), HIGH("glucose_high"), NONE(null);

        private final String kind;
        Level(String kind) { this.kind = kind; }
        /** Cooldown key / insight kind: glucose_extreme | glucose_low | glucose_high. */
        public String kind() { return kind; }
    }

    private GlucoseThresholds() {}

    public static Level classify(double mmol) {
        if (mmol < EMERGENCY_LOW) return Level.EMERGENCY_LOW;
        if (mmol > EMERGENCY_HIGH) return Level.EMERGENCY_HIGH;
        if (mmol < TARGET_LOW) return Level.LOW;
        if (mmol > HIGH) return Level.HIGH;
        return Level.NONE;
    }

    /** Real-time cooldown per kind (10 min by default). Thread-safe. */
    public static final class Cooldown {
        private final Clock clock;
        private final Duration period;
        private final Map<String, Instant> last = new HashMap<>();

        public Cooldown(Clock clock, Duration period) {
            this.clock = clock;
            this.period = period;
        }

        /** true (and starts the cooldown) if {@code key} is not cooling down. */
        public synchronized boolean tryAcquire(String key) {
            Instant now = clock.instant();
            Instant prev = last.get(key);
            if (prev != null && now.isBefore(prev.plus(period))) return false;
            last.put(key, now);
            return true;
        }

        public synchronized void clear(String key) {
            last.remove(key);
        }

        public synchronized void reset() {
            last.clear();
        }
    }
}
