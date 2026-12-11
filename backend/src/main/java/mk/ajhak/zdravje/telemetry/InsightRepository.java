package mk.ajhak.zdravje.telemetry;

import mk.ajhak.zdravje.api.GlucoseReading;
import mk.ajhak.zdravje.api.Insight;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;

/** Table {@code insights} (V3__journal.sql). */
@Repository
public class InsightRepository {
    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    public InsightRepository(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    public void save(Insight i) {
        jdbc.update("""
                INSERT INTO insights (id, kind, created_at, text, reading_ts, reading_mmol, reading_trend, used_fact_ids, provider)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""",
                i.id(), i.kind(), Timestamp.from(SkopjeTime.parse(i.createdAt())), i.text(),
                i.reading().ts(), i.reading().mmol(), i.reading().trend(),
                json.writeValueAsString(i.usedFactIds()), i.provider());
    }

    public List<Insight> list(int limit) {
        return jdbc.query("SELECT * FROM insights ORDER BY created_at DESC, id DESC LIMIT ?", (rs, n) -> new Insight(
                rs.getString("id"), rs.getString("kind"),
                SkopjeTime.format(rs.getTimestamp("created_at").toInstant()), rs.getString("text"),
                new GlucoseReading(rs.getString("reading_ts"), rs.getDouble("reading_mmol"), rs.getString("reading_trend")),
                ids(rs.getString("used_fact_ids")), rs.getString("provider")), limit);
    }

    public void deleteAll() {
        jdbc.update("DELETE FROM insights");
    }

    private List<String> ids(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null || raw.isBlank()) return out;
        try {
            JsonNode n = json.readTree(raw);
            if (n.isArray()) for (JsonNode x : n) out.add(x.asString());
        } catch (Exception ignored) { }
        return out;
    }
}
