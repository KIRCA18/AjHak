package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.ClinicalDocument;
import mk.ajhak.zdravje.api.DocumentSummary;
import java.util.List;
import java.util.Optional;

/** Clinical documents (seed from data/documents + OCR uploads), chunked and indexed for retrieval. */
public interface DocumentService {
    List<DocumentSummary> list();
    Optional<ClinicalDocument> get(String id);
    /** Adds an OCR'd document (origin "ocr", id U1, U2 …), indexes it, returns it. */
    ClinicalDocument addOcrDocument(String title, String typeLabel, String date, String content);
    /** Removes non-seed documents (demo reset). */
    void resetUploads();
}
