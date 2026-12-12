package mk.ajhak.zdravje.doctor;

import mk.ajhak.zdravje.api.ChatSummary;
import mk.ajhak.zdravje.api.PanelPatient;
import mk.ajhak.zdravje.api.WeeklyActivity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/doctor/patients")
public class DoctorController {
    private final DoctorPanelService panel;
    private final ChatSummaryService chats;

    public DoctorController(DoctorPanelService panel, ChatSummaryService chats) {
        this.panel = panel;
        this.chats = chats;
    }

    @GetMapping
    public List<PanelPatient> patients() {
        return panel.patients();
    }

    /** @param week 0 = the last 7 days, 1 = the 7 days before that, … (clamped to the available history) */
    @GetMapping("/{id}/weekly")
    public WeeklyActivity weekly(@PathVariable String id, @RequestParam(defaultValue = "0") int week) {
        return panel.weekly(id, week);
    }

    /** What the patient asked the assistant that week, summarised (no verbatim questions). */
    @GetMapping("/{id}/chat-summary")
    public ChatSummary chatSummary(@PathVariable String id, @RequestParam(defaultValue = "0") int week) {
        return chats.summary(id, week);
    }
}
