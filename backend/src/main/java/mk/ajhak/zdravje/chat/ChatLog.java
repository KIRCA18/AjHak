package mk.ajhak.zdravje.chat;

import mk.ajhak.zdravje.api.PatientQuestion;
import mk.ajhak.zdravje.telemetry.SkopjeTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

/** Questions the patient asked (grounded chat only), for the doctor's weekly view. */
@Repository
public class ChatLog {
    public static final int MAX_TEXT = 500;

    private final JdbcTemplate jdbc;

    public ChatLog(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(PatientQuestion q, boolean seeded) {
        String text = q.text().length() > MAX_TEXT ? q.text().substring(0, MAX_TEXT) : q.text();
        jdbc.update("INSERT INTO chat_questions (id, ts, topic, text, emergency, seeded) VALUES (?, ?, ?, ?, ?, ?)",
                q.id(), Timestamp.from(SkopjeTime.parse(q.ts())), q.topic(), text, q.emergency(), seeded);
    }

    /** {@code from <= ts <= to}, newest first. */
    public List<PatientQuestion> between(Instant from, Instant to) {
        return jdbc.query("SELECT * FROM chat_questions WHERE ts >= ? AND ts <= ? ORDER BY ts DESC, id DESC",
                (rs, n) -> new PatientQuestion(rs.getString("id"), SkopjeTime.format(rs.getTimestamp("ts").toInstant()),
                        rs.getString("topic"), rs.getString("text"), rs.getBoolean("emergency")),
                Timestamp.from(from), Timestamp.from(to));
    }

    public int count() {
        Integer n = jdbc.queryForObject("SELECT count(*) FROM chat_questions", Integer.class);
        return n == null ? 0 : n;
    }

    public void deleteAll() {
        jdbc.update("DELETE FROM chat_questions");
    }
}
