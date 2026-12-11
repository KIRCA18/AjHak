package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.PatientProfile;
import java.util.List;
import java.util.Optional;

/** Structured clinical memory loaded from data/patient.json. */
public interface PatientRecordService {
    PatientProfile profile();
    List<Fact> facts();
    Optional<Fact> fact(String id);
    /** Compact Macedonian fact sheet for system prompts (diagnoses, surgeries + excluded conditions, allergies, therapy, limits, latest labs). */
    String factSheet();
}
