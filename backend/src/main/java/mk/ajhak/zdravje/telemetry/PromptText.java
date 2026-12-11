package mk.ajhak.zdravje.telemetry;

import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Loads a prompt from the classpath ({@code prompts/*.md}), with a built-in default if it is missing. */
public final class PromptText {
    private PromptText() {}

    public static String load(String path, String fallback) {
        try {
            ClassPathResource r = new ClassPathResource(path);
            if (!r.exists()) return fallback;
            try (InputStream in = r.getInputStream()) {
                String s = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
                return s.isEmpty() ? fallback : s;
            }
        } catch (Exception e) {
            return fallback;
        }
    }
}
