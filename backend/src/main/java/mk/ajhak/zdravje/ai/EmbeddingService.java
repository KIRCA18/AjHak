package mk.ajhak.zdravje.ai;

import java.util.List;

public interface EmbeddingService {
    boolean available();
    /** Identifier stored next to each vector, e.g. "vezilka-embed:Qwen/Qwen3-Embedding-0.6B". */
    String modelId();
    /** isQuery=true for search queries (some models use an instruction prefix), false for documents. */
    List<float[]> embed(List<String> texts, boolean isQuery);
}
