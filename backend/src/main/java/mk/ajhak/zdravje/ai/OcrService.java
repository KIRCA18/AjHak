package mk.ajhak.zdravje.ai;

public interface OcrService {
    boolean available();
    String providerName();
    /** Extracts text (Markdown preferred) from an image of a document. */
    String extract(byte[] image, String filename, String contentType) throws Exception;

    /** Reads a journal photo, typically the screen of a measuring device. */
    default String readDevice(byte[] image, String filename, String contentType) throws Exception {
        return extract(image, filename, contentType);
    }
}
