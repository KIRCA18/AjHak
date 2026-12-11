package mk.ajhak.zdravje.web;

import java.util.List;

import mk.ajhak.zdravje.alerts.AlertService;
import mk.ajhak.zdravje.api.DoctorAlert;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/** Doctor (матичен лекар) alert inbox. */
@RestController
public class AlertController {

    private final AlertService alerts;

    public AlertController(AlertService alerts) {
        this.alerts = alerts;
    }

    @GetMapping("/api/alerts")
    public List<DoctorAlert> list() {
        return alerts.list();
    }

    @PostMapping("/api/alerts/{id}/ack")
    public DoctorAlert ack(@PathVariable String id) {
        return alerts.acknowledge(id);
    }
}
