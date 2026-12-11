package mk.ajhak.zdravje.chat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Loads prompt templates from the classpath (resources/prompts/*.md). */
final class Prompts {

    private Prompts() {}

    static String load(String path, String fallback) {
        try (InputStream in = Prompts.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) return fallback;
            String s = new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
            return s.isEmpty() ? fallback : s;
        } catch (IOException e) {
            return fallback;
        }
    }
}
