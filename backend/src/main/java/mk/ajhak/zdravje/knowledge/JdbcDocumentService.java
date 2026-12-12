package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.ClinicalDocument;
import mk.ajhak.zdravje.api.DocumentSummary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Clinical documents in Postgres: seed ingest on startup, OCR uploads, chunking + (async) embedding. */
@Service
public class JdbcDocumentService implements DocumentService {

    private static final Logger log = LoggerFactory.getLogger(JdbcDocumentService.class);
    static final String SEED_PATTERN = "classpath*:data/documents/*.md";

    private static final String COLS = "id, type, type_label, title, to_char(date, 'YYYY-MM-DD') as date, institution, author, origin";
    private static final RowMapper<DocumentSummary> SUMMARY = (rs, i) -> new DocumentSummary(rs.getString("id"),
            rs.getString("type"), rs.getString("type_label"), rs.getString("title"), rs.getString("date"),
            rs.getString("institution"), rs.getString("author"), rs.getString("origin"));
    private static final RowMapper<ClinicalDocument> FULL = (rs, i) -> new ClinicalDocument(rs.getString("id"),
            rs.getString("type"), rs.getString("type_label"), rs.getString("title"), rs.getString("date"),
            rs.getString("institution"), rs.getString("author"), rs.getString("origin"), rs.getString("content"));

    private final NamedParameterJdbcTemplate jdbc;
    private final TransactionTemplate tx;
    private final ChunkEmbedder embedder;
    private final PatientRecordService records;

    public JdbcDocumentService(NamedParameterJdbcTemplate jdbc, TransactionTemplate tx, ChunkEmbedder embedder,
                               PatientRecordService records) {
        this.jdbc = jdbc;
        this.tx = tx;
        this.embedder = embedder;
        this.records = records;
    }

    // ------------------------------------------------------------------ ingest

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        try {
            int n = ingestSeed();
            log.info("Ingested {} seed documents", n);
        } catch (Exception e) {
            log.error("Seed document ingest failed: {}", e.toString(), e);
        }
        try {
            int removed = removeForeignUploads();
            if (removed > 0) log.warn("Removed {} uploaded document(s) written for another patient", removed);
        } catch (Exception e) {
            log.error("Upload identity sweep failed: {}", e.toString(), e);
        }
        embedder.embedPendingAsync();
    }

    /** Loads data/documents/*.md, upserts them (origin seed) and removes seed docs that no longer exist. */
    public int ingestSeed() throws Exception {
        Resource[] resources = new PathMatchingResourcePatternResolver().getResources(SEED_PATTERN);
        List<ClinicalDocument> docs = new ArrayList<>();
        for (Resource r : resources) {
            try (InputStream in = r.getInputStream()) {
                String raw = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                docs.add(fromMarkdown(raw, Objects.requireNonNullElse(r.getFilename(), "doc.md")));
            } catch (Exception e) {
                log.warn("Skipping seed document {}: {}", r, e.toString());
            }
        }
        docs.sort(Comparator.comparing(ClinicalDocument::id));
        List<String> ids = docs.stream().map(ClinicalDocument::id).toList();
        tx.executeWithoutResult(s -> {
            if (ids.isEmpty()) {
                jdbc.update("delete from documents where origin = 'seed'", new MapSqlParameterSource());
            } else {
                jdbc.update("delete from documents where origin = 'seed' and id not in (:ids)",
                        new MapSqlParameterSource("ids", ids));
            }
            for (ClinicalDocument d : docs) upsert(d);
        });
        return docs.size();
    }

    /**
     * Identity rule for documents stored before the upload check existed: an upload that names another patient is
     * deleted (chunks cascade), so retrieval can never put someone else's findings into this patient's answers.
     */
    public int removeForeignUploads() {
        String name = records.profile().fullName();
        List<String> foreign = new ArrayList<>();
        jdbc.query("select id, content from documents where origin <> 'seed'", new MapSqlParameterSource(), rs -> {
            if (PatientIdentity.check(name, rs.getString("content")).foreign()) foreign.add(rs.getString("id"));
        });
        if (foreign.isEmpty()) return 0;
        return jdbc.update("delete from documents where id in (:ids)", new MapSqlParameterSource("ids", foreign));
    }

    static ClinicalDocument fromMarkdown(String raw, String filename) {
        MarkdownDocs.Parsed p = MarkdownDocs.parse(raw);
        String id = p.get("id");
        if (id == null || id.isBlank()) id = filename.replaceFirst("\\.md$", "");
        String title = p.get("title");
        if (title == null || title.isBlank()) title = Objects.requireNonNullElse(MarkdownDocs.firstHeading(p.body()), id);
        String type = Objects.requireNonNullElse(p.get("type"), "specialist");
        return new ClinicalDocument(id, type, Objects.requireNonNullElse(p.get("typeLabel"), title), title,
                isoDate(p.get("date")), p.get("institution"), p.get("author"), "seed", p.body());
    }

    /** Inserts or replaces a document. Unchanged content keeps its chunks (and their embeddings). */
    private void upsert(ClinicalDocument d) {
        List<String> existing = jdbc.queryForList("select content from documents where id = :id",
                new MapSqlParameterSource("id", d.id()), String.class);
        jdbc.update("""
                insert into documents (id, type, type_label, title, date, institution, author, origin, content)
                values (:id, :type, :typeLabel, :title, cast(:date as date), :institution, :author, :origin, :content)
                on conflict (id) do update set type = excluded.type, type_label = excluded.type_label,
                    title = excluded.title, date = excluded.date, institution = excluded.institution,
                    author = excluded.author, origin = excluded.origin, content = excluded.content""", params(d));
        Integer chunks = jdbc.queryForObject("select count(*) from doc_chunks where doc_id = :id",
                new MapSqlParameterSource("id", d.id()), Integer.class);
        boolean sameContent = !existing.isEmpty() && Objects.equals(existing.getFirst(), d.content());
        if (sameContent && chunks != null && chunks > 0) {
            // metadata may have changed: refresh norm (tsv is generated) without touching embeddings
            refreshNorm(d);
            return;
        }
        writeChunks(d);
    }

    private void writeChunks(ClinicalDocument d) {
        jdbc.update("delete from doc_chunks where doc_id = :id", new MapSqlParameterSource("id", d.id()));
        List<MarkdownDocs.Chunk> chunks = MarkdownDocs.chunk(d.content());
        if (chunks.isEmpty()) chunks = List.of(new MarkdownDocs.Chunk(0, null, d.title()));
        List<MapSqlParameterSource> rows = new ArrayList<>();
        for (MarkdownDocs.Chunk c : chunks) {
            rows.add(new MapSqlParameterSource("doc", d.id()).addValue("ord", c.ord()).addValue("heading", c.heading())
                    .addValue("text", c.text()).addValue("norm", norm(d, c.heading(), c.text())));
        }
        jdbc.batchUpdate("insert into doc_chunks (doc_id, ord, heading, text, norm) values (:doc, :ord, :heading, :text, :norm)",
                rows.toArray(MapSqlParameterSource[]::new));
    }

    private void refreshNorm(ClinicalDocument d) {
        List<MapSqlParameterSource> rows = new ArrayList<>();
        jdbc.query("select id, heading, text from doc_chunks where doc_id = :id", new MapSqlParameterSource("id", d.id()),
                rs -> {
                    rows.add(new MapSqlParameterSource("id", rs.getLong("id"))
                            .addValue("norm", norm(d, rs.getString("heading"), rs.getString("text"))));
                });
        if (!rows.isEmpty()) {
            jdbc.batchUpdate("update doc_chunks set norm = :norm where id = :id and norm is distinct from :norm",
                    rows.toArray(MapSqlParameterSource[]::new));
        }
    }

    /** Normalized text for full-text search; includes the document type + title so every chunk carries its context. */
    static String norm(ClinicalDocument d, String heading, String text) {
        return MkText.normalize(String.join(" ", Objects.requireNonNullElse(d.typeLabel(), ""),
                Objects.requireNonNullElse(d.title(), ""), Objects.requireNonNullElse(heading, ""),
                Objects.requireNonNullElse(text, "")));
    }

    private static MapSqlParameterSource params(ClinicalDocument d) {
        return new MapSqlParameterSource("id", d.id()).addValue("type", d.type()).addValue("typeLabel", d.typeLabel())
                .addValue("title", d.title()).addValue("date", isoDate(d.date())).addValue("institution", d.institution())
                .addValue("author", d.author()).addValue("origin", d.origin()).addValue("content", d.content());
    }

    static String isoDate(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return LocalDate.parse(s.trim()).toString();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ API

    @Override
    public List<DocumentSummary> list() {
        return jdbc.query("select " + COLS + " from documents order by date desc nulls last, created_at desc, id desc",
                SUMMARY);
    }

    @Override
    public Optional<ClinicalDocument> get(String id) {
        if (id == null) return Optional.empty();
        return jdbc.query("select " + COLS + ", content from documents where id = :id",
                new MapSqlParameterSource("id", id), FULL).stream().findFirst();
    }

    @Override
    public synchronized ClinicalDocument addOcrDocument(String title, String typeLabel, String date, String content) {
        Integer max = jdbc.queryForObject(
                "select coalesce(max(cast(substring(id from 2) as int)), 0) from documents where id ~ '^U[0-9]+$'",
                new MapSqlParameterSource(), Integer.class);
        String id = "U" + ((max == null ? 0 : max) + 1);
        String day = Objects.requireNonNullElse(isoDate(date), LocalDate.now(JsonPatientRecordService.ZONE).toString());
        ClinicalDocument d = new ClinicalDocument(id, "scan",
                typeLabel == null || typeLabel.isBlank() ? "Скениран наод" : typeLabel,
                title == null || title.isBlank() ? "Скениран документ" : title, day, null, null, "ocr",
                content == null ? "" : content);
        tx.executeWithoutResult(s -> {
            jdbc.update("""
                    insert into documents (id, type, type_label, title, date, institution, author, origin, content)
                    values (:id, :type, :typeLabel, :title, cast(:date as date), :institution, :author, :origin, :content)""",
                    params(d));
            writeChunks(d);
        });
        embedder.embedPending(id); // synchronous, best effort (never throws)
        return d;
    }

    @Override
    public void resetUploads() {
        jdbc.update("delete from documents where origin <> 'seed'", new MapSqlParameterSource());
    }
}
