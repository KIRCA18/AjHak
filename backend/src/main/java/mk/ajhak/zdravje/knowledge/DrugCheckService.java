package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.DrugCheckResult;
import java.util.List;
import java.util.Optional;

/** Medication knowledge graph (data/medications.json) checked against the patient's facts and labs. */
public interface DrugCheckService {
    /** Finds a product/ingredient mentioned in free text (brand, alias, ingredient name; MK or Latin script). */
    Optional<String> detectMention(String text);
    DrugCheckResult check(String query);
    List<ProductHit> search(String prefix);
    /** Every product in the graph (the closed list an AI resolver may choose from). */
    default List<ProductHit> catalogue() { return search(""); }
    record ProductHit(String id, String brand, String form) {}
}
