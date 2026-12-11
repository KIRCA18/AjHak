package mk.ajhak.zdravje.ai;

public interface OcrService {
    boolean available();
    String providerName();
    /** Extracts text (Markdown preferred) from an image of a document. */
    String extract(byte[] image, String filename, String contentType) throws Exception;
}
