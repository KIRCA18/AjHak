package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.ai.EmbeddingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Embeds document chunks whose {@code embedding_model} differs from the current {@link EmbeddingService#modelId()}.
 * Best effort: never throws, and the app works (full-text only) when no embedding service is configured.
 */
@Component
public class ChunkEmbedder {

    private static final Logger log = LoggerFactory.getLogger(ChunkEmbedder.class);
    private static final int BATCH = 16;

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectProvider<EmbeddingService> embeddings;
    private final AtomicBoolean running = new AtomicBoolean();

    public ChunkEmbedder(NamedParameterJdbcTemplate jdbc, ObjectProvider<EmbeddingService> embeddings) {
        this.jdbc = jdbc;
        this.embeddings = embeddings;
    }

    /** The embedding service if one is configured and reports itself available. */
    public Optional<EmbeddingService> service() {
        try {
            EmbeddingService s = embeddings.getIfAvailable();
            return s != null && s.available() ? Optional.of(s) : Optional.empty();
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /** Embeds all pending chunks on a background thread (no-op if a run is already in progress). */
    public void embedPendingAsync() {
        if (service().isEmpty() || !running.compareAndSet(false, true)) return;
        Thread.ofVirtual().name("chunk-embedder").start(() -> {
            try {
                embedPending(null);
            } finally {
                running.set(false);
            }
        });
    }

    record Pending(long id, String text) {}

    /** Embeds pending chunks (of one document, or all if docId is null). Returns the number embedded. */
    public int embedPending(String docId) {
        Optional<EmbeddingService> svc = service();
        if (svc.isEmpty()) return 0;
        String model = svc.get().modelId();
        int done = 0;
        try {
            MapSqlParameterSource p = new MapSqlParameterSource("m", model).addValue("d", docId);
            List<Pending> pending = jdbc.query("""
                    select c.id, d.type_label, d.title, c.heading, c.text
                    from doc_chunks c join documents d on d.id = c.doc_id
                    where c.embedding_model is distinct from :m
                      and (cast(:d as text) is null or c.doc_id = :d)
                    order by c.id""", p, (rs, i) -> new Pending(rs.getLong("id"), embeddingText(
                    rs.getString("type_label"), rs.getString("title"), rs.getString("heading"), rs.getString("text"))));
            for (int i = 0; i < pending.size(); i += BATCH) {
                List<Pending> batch = pending.subList(i, Math.min(pending.size(), i + BATCH));
                List<float[]> vectors = svc.get().embed(batch.stream().map(Pending::text).toList(), false);
                if (vectors == null || vectors.size() != batch.size()) {
                    log.warn("Embedding returned {} vectors for {} chunks; stopping", vectors == null ? 0 : vectors.size(), batch.size());
                    break;
                }
                List<MapSqlParameterSource> updates = new ArrayList<>();
                for (int j = 0; j < batch.size(); j++) {
                    updates.add(new MapSqlParameterSource("id", batch.get(j).id())
                            .addValue("v", vectorLiteral(vectors.get(j))).addValue("m", model));
                }
                jdbc.batchUpdate("update doc_chunks set embedding = cast(:v as vector), embedding_model = :m where id = :id",
                        updates.toArray(MapSqlParameterSource[]::new));
                done += batch.size();
            }
            if (done > 0) log.info("Embedded {} chunks with {}", done, model);
        } catch (Exception e) {
            log.warn("Chunk embedding failed after {} chunks ({}); retrieval falls back to full-text", done, e.toString());
        }
        return done;
    }

    static String embeddingText(String typeLabel, String title, String heading, String text) {
        StringBuilder sb = new StringBuilder();
        if (typeLabel != null) sb.append(typeLabel).append(" – ");
        if (title != null) sb.append(title);
        sb.append('\n');
        if (heading != null && !heading.isBlank()) sb.append(heading).append('\n');
        sb.append(MarkdownDocs.plain(text));
        return sb.toString();
    }

    public static String vectorLiteral(float[] v) {
        StringBuilder sb = new StringBuilder(v.length * 10).append('[');
        for (int i = 0; i < v.length; i++) {
            if (i > 0) sb.append(',');
            float f = v[i];
            sb.append(Float.isFinite(f) ? Float.toString(f) : "0");
        }
        return sb.append(']').toString();
    }
}
