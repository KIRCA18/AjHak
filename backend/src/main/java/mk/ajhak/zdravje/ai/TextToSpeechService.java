package mk.ajhak.zdravje.ai;

public interface TextToSpeechService {
    boolean available();
    String providerName();
    Audio synthesize(String text) throws Exception;
    record Audio(byte[] bytes, String contentType) {}
}
