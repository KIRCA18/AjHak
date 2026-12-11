package mk.ajhak.zdravje.alerts;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import mk.ajhak.zdravje.api.DoctorAlert;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/** doctor_alerts table (V2__alerts.sql). */
@Repository
public class JdbcAlertStore implements AlertStore {

    private static final String COLS = "id, created_at, priority, kind, title, summary, triggered_by, matched_text, "
            + "glucose_mmol, glucose_trend, acknowledged, acknowledged_at, brief_id";

    private final JdbcTemplate jdbc;

    public JdbcAlertStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(DoctorAlert a) {
        DoctorAlert.Vitals v = a.vitals();
        jdbc.update("INSERT INTO doctor_alerts (" + COLS + ") VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                a.id(), ts(a.createdAt()), a.priority(), a.kind(), a.title(), a.summary() == null ? "" : a.summary(),
                a.triggeredBy(), a.matchedText(),
                v == null ? null : v.glucoseMmol(), v == null ? null : v.glucoseTrend(),
                a.acknowledged(), ts(a.acknowledgedAt()), a.briefId());
    }

    @Override
    public List<DoctorAlert> list() {
        return jdbc.query("SELECT " + COLS + " FROM doctor_alerts ORDER BY created_at DESC, seq DESC", MAPPER);
    }

    @Override
    public Optional<DoctorAlert> find(String id) {
        return jdbc.query("SELECT " + COLS + " FROM doctor_alerts WHERE id = ?", MAPPER, id).stream().findFirst();
    }

    @Override
    public Optional<DoctorAlert> acknowledge(String id, String acknowledgedAt) {
        jdbc.update("UPDATE doctor_alerts SET acknowledged = TRUE, acknowledged_at = COALESCE(acknowledged_at, ?) WHERE id = ?",
                ts(acknowledgedAt), id);
        return find(id);
    }

    @Override
    public void clear() {
        jdbc.update("DELETE FROM doctor_alerts");
    }

    private static Timestamp ts(String iso) {
        return iso == null ? null : Timestamp.from(OffsetDateTime.parse(iso).toInstant());
    }

    private static String iso(ResultSet rs, String col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : AlertTimes.format(t.toInstant());
    }

    private static final RowMapper<DoctorAlert> MAPPER = (rs, n) -> {
        double g = rs.getDouble("glucose_mmol");
        Double glucose = rs.wasNull() ? null : g;
        return new DoctorAlert(rs.getString("id"), iso(rs, "created_at"), rs.getString("priority"), rs.getString("kind"),
                rs.getString("title"), rs.getString("summary"), rs.getString("triggered_by"), rs.getString("matched_text"),
                new DoctorAlert.Vitals(glucose, rs.getString("glucose_trend")), rs.getBoolean("acknowledged"),
                iso(rs, "acknowledged_at"), rs.getString("brief_id"));
    };
}
