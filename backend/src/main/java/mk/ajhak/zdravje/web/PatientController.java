package mk.ajhak.zdravje.web;

import mk.ajhak.zdravje.api.PatientProfile;
import mk.ajhak.zdravje.knowledge.PatientRecordService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The patient's structured record (synthetic "Мое Здравје" connector). */
@RestController
public class PatientController {

    private final PatientRecordService patient;

    public PatientController(PatientRecordService patient) {
        this.patient = patient;
    }

    @GetMapping("/api/patient")
    public PatientProfile profile() {
        return patient.profile();
    }
}
