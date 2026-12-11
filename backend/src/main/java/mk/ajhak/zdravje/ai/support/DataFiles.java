package mk.ajhak.zdravje.ai.support;

import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.json.JsonReadFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;

/** Lenient loader for classpath seed files (data/*.json), tolerant of comments, trailing commas and absence. */
public final class DataFiles {
    public static final JsonMapper LENIENT = JsonMapper.builder()
            .enable(JsonReadFeature.ALLOW_JAVA_COMMENTS)
            .enable(JsonReadFeature.ALLOW_TRAILING_COMMA)
            .build();

    private DataFiles() {}

    /** Supplier returning the file content, or null when missing/unreadable. */
    public static Supplier<String> classpath(String path) {
        return () -> {
            ClassPathResource r = new ClassPathResource(path);
            if (!r.exists()) return null;
            try (InputStream in = r.getInputStream()) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            } catch (Exception e) {
                return null;
            }
        };
    }

    /** Parses JSON leniently; null on any problem. */
    public static JsonNode parse(String content) {
        if (content == null || content.isBlank()) return null;
        try {
            return LENIENT.readTree(content);
        } catch (Exception e) {
            return null;
        }
    }

    public static String text(JsonNode n, String field) {
        JsonNode v = n == null ? null : n.get(field);
        return v == null || v.isNull() ? null : v.asString();
    }
}
