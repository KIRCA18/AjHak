package mk.ajhak.zdravje.telemetry;

import mk.ajhak.zdravje.api.GlucoseReading;
import mk.ajhak.zdravje.api.Insight;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/telemetry")
public class TelemetryController {
    private final GlucoseService glucose;
    private final InsightService insights;

    public TelemetryController(GlucoseService glucose, InsightService insights) {
        this.glucose = glucose;
        this.insights = insights;
    }

    /** Oldest first; {@code hours} is clamped to 1..168. */
    @GetMapping("/glucose")
    public List<GlucoseReading> glucose(@RequestParam(defaultValue = "24") int hours) {
        return glucose.history(Math.max(1, Math.min(168, hours)));
    }

    /** Newest first. */
    @GetMapping("/insights")
    public List<Insight> insights() {
        return insights.list();
    }
}
