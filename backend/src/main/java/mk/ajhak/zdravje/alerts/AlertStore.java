package mk.ajhak.zdravje.alerts;

import java.util.List;
import java.util.Optional;

import mk.ajhak.zdravje.api.DoctorAlert;

/** Persistence for doctor alerts (JDBC in production, in-memory in tests). */
public interface AlertStore {
    void insert(DoctorAlert alert);
    /** Newest first. */
    List<DoctorAlert> list();
    Optional<DoctorAlert> find(String id);
    /** Marks acknowledged (idempotent: keeps the first acknowledgedAt); returns the updated alert. */
    Optional<DoctorAlert> acknowledge(String id, String acknowledgedAt);
    void clear();
}
