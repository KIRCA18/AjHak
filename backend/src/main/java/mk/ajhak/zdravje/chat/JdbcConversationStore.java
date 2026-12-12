package mk.ajhak.zdravje.chat;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import mk.ajhak.zdravje.api.ChatAnswer;
import mk.ajhak.zdravje.telemetry.SkopjeTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Conversations in Postgres (V5__conversations.sql). */
@Repository
public class JdbcConversationStore implements ConversationStore {

    private static final Logger log = LoggerFactory.getLogger(JdbcConversationStore.class);
    static final int MAX_TITLE = 60;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final JsonMapper mapper;

    public JdbcConversationStore(JdbcTemplate jdbc, TransactionTemplate tx, ObjectProvider<JsonMapper> mapper) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.mapper = mapper.getIfAvailable(() -> JsonMapper.builder().build());
    }

    @Override
    public List<Turn> recent(String conversationId, int maxTurns) {
        if (maxTurns <= 0) return List.of();
        List<Turn> newestFirst = jdbc.query(
                "SELECT question, answer, NULL AS payload, ts FROM chat_turns WHERE conversation_id = ? ORDER BY id DESC LIMIT ?",
                this::turn, conversationId, maxTurns);
        List<Turn> out = new ArrayList<>(newestFirst);
        Collections.reverse(out);
        return out;
    }

    @Override
    public void append(String conversationId, String question, String text, ChatAnswer answer) {
        String payload = null;
        try {
            if (answer != null) payload = mapper.writeValueAsString(answer);
        } catch (Exception e) {
            log.warn("Could not serialize the answer of {}: {}", conversationId, e.toString());
        }
        String p = payload;
        tx.executeWithoutResult(s -> {
            jdbc.update("""
                    INSERT INTO chat_conversations (id, title) VALUES (?, ?)
                    ON CONFLICT (id) DO UPDATE SET updated_at = now()""", conversationId, title(question));
            jdbc.update("INSERT INTO chat_turns (conversation_id, question, answer, payload) VALUES (?, ?, ?, ?)",
                    conversationId, question, text, p);
        });
    }

    @Override
    public List<Summary> list(int limit) {
        return jdbc.query("""
                SELECT c.id, c.title, c.updated_at, (SELECT count(*) FROM chat_turns t WHERE t.conversation_id = c.id) AS n
                FROM chat_conversations c ORDER BY c.updated_at DESC, c.id LIMIT ?""",
                (rs, i) -> new Summary(rs.getString("id"), rs.getString("title"),
                        SkopjeTime.format(rs.getTimestamp("updated_at").toInstant()), rs.getInt("n")),
                Math.max(1, limit));
    }

    @Override
    public Optional<Conversation> get(String conversationId) {
        List<Summary> head = jdbc.query("SELECT id, title, updated_at FROM chat_conversations WHERE id = ?",
                (rs, i) -> new Summary(rs.getString("id"), rs.getString("title"),
                        SkopjeTime.format(rs.getTimestamp("updated_at").toInstant()), 0), conversationId);
        if (head.isEmpty()) return Optional.empty();
        List<Turn> turns = jdbc.query(
                "SELECT question, answer, payload, ts FROM chat_turns WHERE conversation_id = ? ORDER BY id",
                this::turn, conversationId);
        Summary h = head.getFirst();
        return Optional.of(new Conversation(h.id(), h.title(), h.updatedAt(), turns));
    }

    @Override
    public boolean delete(String conversationId) {
        return jdbc.update("DELETE FROM chat_conversations WHERE id = ?", conversationId) > 0;
    }

    @Override
    public void clear() {
        jdbc.update("DELETE FROM chat_conversations");
    }

    private Turn turn(ResultSet rs, int i) throws SQLException {
        ChatAnswer a = null;
        String payload = rs.getString("payload");
        if (payload != null) {
            try {
                a = mapper.readValue(payload, ChatAnswer.class);
            } catch (Exception e) {
                log.debug("Unreadable stored answer: {}", e.toString());
            }
        }
        return new Turn(rs.getString("question"), rs.getString("answer"), a,
                SkopjeTime.format(rs.getTimestamp("ts").toInstant()));
    }

    static String title(String question) {
        String q = question == null ? "" : question.replaceAll("\\s+", " ").strip();
        return q.length() > MAX_TITLE ? q.substring(0, MAX_TITLE - 1).strip() + "…" : q;
    }
}
