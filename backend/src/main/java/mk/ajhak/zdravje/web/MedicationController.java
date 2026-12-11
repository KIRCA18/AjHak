package mk.ajhak.zdravje.web;

import java.util.List;

import mk.ajhak.zdravje.api.ApiError;
import mk.ajhak.zdravje.knowledge.DrugCheckService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Medication autocomplete and deterministic drug check against the patient's record. */
@RestController
public class MedicationController {

    public record CheckRequest(String query) {}

    private final DrugCheckService drugs;

    public MedicationController(DrugCheckService drugs) {
        this.drugs = drugs;
    }

    @GetMapping("/api/medications")
    public List<DrugCheckService.ProductHit> search(@RequestParam(name = "q", required = false, defaultValue = "") String q) {
        return drugs.search(q);
    }

    @PostMapping("/api/medications/check")
    public ResponseEntity<?> check(@RequestBody(required = false) CheckRequest body) {
        if (body == null || body.query() == null || body.query().isBlank()) {
            return ResponseEntity.badRequest().body(new ApiError("Внесете име на лек.", null));
        }
        return ResponseEntity.ok(drugs.check(body.query()));
    }
}
