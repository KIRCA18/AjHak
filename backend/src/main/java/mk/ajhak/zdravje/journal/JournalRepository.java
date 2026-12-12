package mk.ajhak.zdravje.journal;

import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.telemetry.SkopjeTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Table {@code journal_entries} (V3__journal.sql). */
@Repository
public class JournalRepository {
    private final JdbcTemplate jdbc;
    private final JsonMapper json;
    private final RowMapper<JournalEntry> mapper = this::map;

    public JournalRepository(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void insert(JournalEntry e, boolean seeded) {
        JournalEntry.Measurements m = e.measurements() == null
                ? new JournalEntry.Measurements(null, null, null, null, null) : e.measurements();
        jdbc.update("""
                INSERT INTO journal_entries (id, ts, kind, text, source, attachments, systolic, diastolic, pulse,
                                             weight_kg, glucose_mmol, seeded)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                e.id(), Timestamp.from(SkopjeTime.parse(e.ts())), e.kind(), e.text(), e.source(),
                json.writeValueAsString(e.attachments() == null ? List.of() : e.attachments()),
                m.systolic(), m.diastolic(), m.pulse(), m.weightKg(), m.glucoseMmol(), seeded);
    }

    /** Newest first. */
    public List<JournalEntry> list() {
        return jdbc.query("SELECT * FROM journal_entries ORDER BY ts DESC, id DESC", mapper);
    }

    /** Entries with {@code from <= ts <= to}, oldest first. */
    public List<JournalEntry> between(Instant from, Instant to) {
        return jdbc.query("SELECT * FROM journal_entries WHERE ts >= ? AND ts <= ? ORDER BY ts ASC, id ASC", mapper,
                Timestamp.from(from), Timestamp.from(to));
    }

    public int count() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM journal_entries", Integer.class);
        return n == null ? 0 : n;
    }

    public int countUserEntries() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM journal_entries WHERE NOT seeded", Integer.class);
        return n == null ? 0 : n;
    }

    public void deleteAll() {
        jdbc.update("DELETE FROM journal_entries");
    }

    private JournalEntry map(ResultSet rs, int n) throws SQLException {
        List<JournalEntry.Attachment> atts = new ArrayList<>();
        String raw = rs.getString("attachments");
        if (raw != null && !raw.isBlank()) {
            try {
                JsonNode arr = json.readTree(raw);
                if (arr.isArray()) for (JsonNode a : arr) {
                    atts.add(new JournalEntry.Attachment(a.path("url").asString(), a.path("kind").asString("image"),
                            a.hasNonNull("text") ? a.get("text").asString() : null));
                }
            } catch (Exception ignored) { }
        }
        return new JournalEntry(rs.getString("id"), SkopjeTime.format(rs.getTimestamp("ts").toInstant()),
                rs.getString("kind"), rs.getString("text"), rs.getString("source"), atts,
                new JournalEntry.Measurements(
                        (Integer) rs.getObject("systolic"), (Integer) rs.getObject("diastolic"),
                        (Integer) rs.getObject("pulse"), (Double) rs.getObject("weight_kg"),
                        (Double) rs.getObject("glucose_mmol")));
    }
}
