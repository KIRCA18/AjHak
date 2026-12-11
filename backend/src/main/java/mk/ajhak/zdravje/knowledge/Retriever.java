package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.Citation;
import java.util.List;

/** Hybrid retrieval: pgvector cosine (if embeddings available) + Postgres full-text, fused (RRF). */
public interface Retriever {
    List<Citation> search(String query, int k);
}
