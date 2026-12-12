package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.ai.EmbeddingService;
import mk.ajhak.zdravje.api.Citation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Hybrid retrieval: Postgres full-text (OR of prefix stems over normalized text) + pgvector cosine (current embedding
 * model only), fused with Reciprocal Rank Fusion and aggregated to one citation per document. Degrades to full-text
 * when embeddings are unavailable; returns an empty list (never throws) when nothing matches or the DB fails.
 */
@Service
public class HybridRetriever implements Retriever {

    private static final Logger log = LoggerFactory.getLogger(HybridRetriever.class);
    static final int RRF_K = 60;
    static final int CANDIDATES = 40;
    static final int VECTOR_CANDIDATES = 20;
    static final int SNIPPET = 240;

    /** Normalized function words that carry no retrieval signal. */
    static final Set<String> STOP = Set.copyOf(List.of("и", "на", "во", "да", "ли", "се", "ме", "ми", "мене", "мој", "моја", "мое",
            "мои", "моите", "мојот", "мојата", "што", "кој", "која", "кое", "кои", "дали", "е", "со", "за", "од", "до",
            "по", "како", "ова", "тоа", "овој", "оваа", "има", "имам", "можам", "може", "сум", "си", "сме", "сте", "ги",
            "го", "ја", "ни", "вам", "ви", "тие", "тој", "таа", "а", "но", "или", "ако", "кога", "зошто", "колку",
            "многу", "треба", "сакам", "кажи", "кажете", "ве", "молам", "нешто", "сè", "се", "уште", "ли", "те", "го",
            "мојот", "нив", "нему", "неа", "бил", "била", "било", "биле", "беше", "сега", "јас", "вие", "ние"));

    /** Stems that mean "latest results" → boost lab documents by recency. */
    static final Set<String> LAB_CUES = Set.of("посл", "нов", "наод", "резул", "анал", "лабор", "скор", "крв");

    /** "the latest / newest / most recent …" → the newest lab panel of the record answers, not a random match. */
    static final java.util.regex.Pattern LATEST = java.util.regex.Pattern.compile(
            "(послед|најнов|скореш|актуел|нов[иоа]т?(\\s|$)|latest|last)", java.util.regex.Pattern.UNICODE_CASE | java.util.regex.Pattern.CASE_INSENSITIVE);

    private final NamedParameterJdbcTemplate jdbc;
    private final ChunkEmbedder embedder;

    public HybridRetriever(NamedParameterJdbcTemplate jdbc, ChunkEmbedder embedder) {
        this.jdbc = jdbc;
        this.embedder = embedder;
    }

    record Hit(long chunkId, String docId) {}

    record ChunkRow(long chunkId, String docId, String typeLabel, String title, String date, String text) {}

    @Override
    public List<Citation> search(String query, int k) {
        if (query == null || query.isBlank() || k <= 0) return List.of();
        try {
            return doSearch(query, k);
        } catch (Exception e) {
            log.warn("Retrieval failed: {}", e.toString());
            return List.of();
        }
    }

    private List<Citation> doSearch(String query, int k) {
        List<String> stems = queryStems(query);
        Map<Long, Double> chunkScore = new HashMap<>();
        Map<Long, String> chunkDoc = new HashMap<>();

        String tsq = tsQuery(stems);
        if (!tsq.isEmpty()) {
            List<Hit> fts = jdbc.query("""
                    select c.id, c.doc_id from doc_chunks c, to_tsquery('simple', :q) q
                    where c.tsv @@ q order by ts_rank(c.tsv, q) desc, c.id limit :n""",
                    new MapSqlParameterSource("q", tsq).addValue("n", CANDIDATES),
                    (rs, i) -> new Hit(rs.getLong(1), rs.getString(2)));
            fuse(fts, chunkScore, chunkDoc);
        }
        fuse(vectorHits(query), chunkScore, chunkDoc);

        // aggregate: best chunk per document
        Map<String, Double> docScore = new LinkedHashMap<>();
        Map<String, Long> docBest = new HashMap<>();
        chunkScore.forEach((cid, s) -> {
            String doc = chunkDoc.get(cid);
            if (s > docScore.getOrDefault(doc, -1.0)) {
                docScore.put(doc, s);
                docBest.put(doc, cid);
            }
        });

        boolean labQuery = stems.stream().anyMatch(LAB_CUES::contains);
        if (labQuery) {
            // lab panels of the record (seed), newest first; a photographed scan is never ranked as "the latest panel"
            List<String> labs = jdbc.queryForList(
                    "select id from documents where type = 'lab' and origin = 'seed' order by date desc nulls last, id desc",
                    new MapSqlParameterSource(), String.class);
            for (int i = 0; i < labs.size(); i++) {
                docScore.merge(labs.get(i), 0.01 / (1 + i), Double::sum);
            }
            if (!labs.isEmpty() && LATEST.matcher(query).find()) {
                // retrieval rule: "the latest findings" always cites the newest panel first
                double top = docScore.values().stream().mapToDouble(Double::doubleValue).max().orElse(0);
                docScore.put(labs.getFirst(), top + 0.01);
            }
        }
        if (docScore.isEmpty()) return List.of();

        List<Map.Entry<String, Double>> ranked = new ArrayList<>(docScore.entrySet());
        ranked.sort(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry::getKey));
        if (ranked.size() > k) ranked = ranked.subList(0, k);

        Map<String, ChunkRow> rows = loadChunks(ranked.stream().map(Map.Entry::getKey).toList(), docBest);
        double max = ranked.getFirst().getValue();
        List<Citation> out = new ArrayList<>();
        for (var e : ranked) {
            ChunkRow r = rows.get(e.getKey());
            if (r == null) continue;
            double score = max > 0 ? Math.round(e.getValue() / max * 1000) / 1000.0 : 0;
            out.add(new Citation(r.docId(), r.typeLabel(), r.title(), r.date(),
                    MarkdownDocs.snippet(r.text(), stems, SNIPPET), score));
        }
        return out;
    }

    private List<Hit> vectorHits(String query) {
        Optional<EmbeddingService> svc = embedder.service();
        if (svc.isEmpty()) return List.of();
        try {
            List<float[]> v = svc.get().embed(List.of(query), true);
            if (v == null || v.isEmpty() || v.getFirst() == null || v.getFirst().length == 0) return List.of();
            return jdbc.query("""
                    select c.id, c.doc_id from doc_chunks c
                    where c.embedding_model = :m and c.embedding is not null
                    order by c.embedding <=> cast(:v as vector), c.id limit :n""",
                    new MapSqlParameterSource("m", svc.get().modelId())
                            .addValue("v", ChunkEmbedder.vectorLiteral(v.getFirst())).addValue("n", VECTOR_CANDIDATES),
                    (rs, i) -> new Hit(rs.getLong(1), rs.getString(2)));
        } catch (Exception e) {
            log.warn("Vector search unavailable, using full-text only: {}", e.toString());
            return List.of();
        }
    }

    private static void fuse(List<Hit> hits, Map<Long, Double> score, Map<Long, String> doc) {
        for (int i = 0; i < hits.size(); i++) {
            Hit h = hits.get(i);
            score.merge(h.chunkId(), 1.0 / (RRF_K + i + 1), Double::sum);
            doc.put(h.chunkId(), h.docId());
        }
    }

    /** Best chunk per doc (or the first chunk for docs only present through the lab boost). */
    private Map<String, ChunkRow> loadChunks(List<String> docIds, Map<String, Long> docBest) {
        List<Long> chunkIds = docIds.stream().map(docBest::get).filter(java.util.Objects::nonNull).toList();
        List<String> withoutChunk = docIds.stream().filter(d -> !docBest.containsKey(d)).toList();
        Map<String, ChunkRow> out = new HashMap<>();
        String select = "select c.id, d.id as doc_id, d.type_label, d.title, to_char(d.date, 'YYYY-MM-DD') as date, c.text "
                + "from doc_chunks c join documents d on d.id = c.doc_id ";
        if (!chunkIds.isEmpty()) {
            jdbc.query(select + "where c.id in (:ids)", new MapSqlParameterSource("ids", chunkIds), rs -> {
                out.put(rs.getString("doc_id"), row(rs));
            });
        }
        if (!withoutChunk.isEmpty()) {
            jdbc.query(select + "where c.doc_id in (:ids) order by c.doc_id, c.ord desc",
                    new MapSqlParameterSource("ids", withoutChunk), rs -> {
                        out.put(rs.getString("doc_id"), row(rs)); // last write = lowest ord
                    });
        }
        return out;
    }

    private static ChunkRow row(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new ChunkRow(rs.getLong("id"), rs.getString("doc_id"), rs.getString("type_label"), rs.getString("title"),
                rs.getString("date"), rs.getString("text"));
    }

    /** Normalized, stop-word-free, de-duplicated stems of the query. */
    static List<String> queryStems(String query) {
        Set<String> out = new LinkedHashSet<>();
        for (String t : MkText.tokens(query)) {
            if (t.length() < 2 || STOP.contains(t)) continue;
            out.add(MkText.stem(t));
        }
        return new ArrayList<>(out);
    }

    /** "s1:* | s2:*" — stems are letters/digits only (MkText.normalize), so no tsquery syntax can leak in. */
    static String tsQuery(List<String> stems) {
        List<String> parts = new ArrayList<>();
        for (String s : stems) {
            String clean = s.replaceAll("[^\\p{L}\\p{N}]", "");
            if (!clean.isEmpty()) parts.add(clean + ":*");
        }
        return String.join(" | ", parts);
    }
}
