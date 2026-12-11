package mk.ajhak.zdravje.brief;

import mk.ajhak.zdravje.api.Brief;
import mk.ajhak.zdravje.api.DoctorAlert;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/briefs")
public class BriefController {
    private final BriefService briefs;

    public BriefController(BriefService briefs) {
        this.briefs = briefs;
    }

    @GetMapping("/{kind:previsit|weekly}")
    public Brief get(@PathVariable String kind, @RequestParam(defaultValue = "false") boolean refresh) {
        return briefs.get(kind, refresh);
    }

    @PostMapping("/{kind}/send")
    public DoctorAlert send(@PathVariable String kind) {
        return briefs.send(kind);
    }
}
