package mk.ajhak.zdravje.telemetry;

import mk.ajhak.zdravje.api.GlucoseReading;
import java.util.List;
import java.util.Optional;

/** Simulated CGM stream: synthetic 7-day history (5-min grid) + live readings every few seconds in real time. */
public interface GlucoseService {
    /** Readings for the last {@code hours} hours (real time), oldest first. */
    List<GlucoseReading> history(int hours);
    Optional<GlucoseReading> latest();
}
