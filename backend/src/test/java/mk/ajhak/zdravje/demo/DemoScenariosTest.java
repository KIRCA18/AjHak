package mk.ajhak.zdravje.demo;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DemoScenariosTest {
    @Test
    void cannedPrompts() {
        List<String> ids = DemoService.SCENARIOS.stream().map(DemoService.Scenario::id).toList();
        assertEquals(List.of("lab-explain", "abdominal-pain", "brufen", "zolpidem", "meal", "missing", "chest", "chest-women"), ids);
        DemoService.SCENARIOS.forEach(s -> assertFalse(s.label().isBlank() || s.prompt().isBlank()));
        assertTrue(DemoService.CHEST_GUIDANCE.get(0).contains("194"));
    }
}
