package mk.ajhak.zdravje.demo;

import mk.ajhak.zdravje.api.EmergencyPayload;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Open demo simulator endpoints (no auth). */
@RestController
@RequestMapping("/api/demo")
public class DemoController {
    public record TargetRequest(Double targetMmol) {}

    private static final Map<String, Boolean> OK = Map.of("ok", true);

    private final DemoService demo;

    public DemoController(DemoService demo) {
        this.demo = demo;
    }

    @GetMapping("/scenarios")
    public List<DemoService.Scenario> scenarios() {
        return DemoService.SCENARIOS;
    }

    @PostMapping("/glucose-spike")
    public Map<String, Boolean> spike(@RequestBody(required = false) TargetRequest body) {
        demo.glucoseSpike(body == null || body.targetMmol() == null ? 15.8 : body.targetMmol());
        return OK;
    }

    @PostMapping("/hypo")
    public Map<String, Boolean> hypo(@RequestBody(required = false) TargetRequest body) {
        demo.hypo(body == null || body.targetMmol() == null ? 3.6 : body.targetMmol());
        return OK;
    }

    @PostMapping("/chest-pain")
    public EmergencyPayload chestPain() {
        return demo.chestPain();
    }

    @PostMapping("/reset")
    public Map<String, Boolean> reset() {
        demo.reset();
        return OK;
    }
}
