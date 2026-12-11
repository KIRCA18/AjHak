package mk.ajhak.zdravje.ai;

public interface SpeechToTextService {
    boolean available();
    String providerName();
    /** Macedonian transcription. */
    String transcribe(byte[] audio, String filename, String contentType) throws Exception;
}
