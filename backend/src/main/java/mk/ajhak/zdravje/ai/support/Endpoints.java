package mk.ajhak.zdravje.ai.support;

import java.net.URI;
import java.util.List;

/** URL helpers. base-url is expected to be the OpenAI-style root INCLUDING /v1 (see AiProperties). */
public final class Endpoints {
    private static final List<String> KNOWN_SUFFIXES = List.of(
            "/chat/completions", "/embeddings", "/audio/transcriptions", "/audio/speech", "/completions");

    private Endpoints() {}

    /** Trims trailing slashes and an accidentally pasted endpoint suffix. Does NOT add /v1. */
    public static String normalizeBase(String baseUrl) {
        if (baseUrl == null) return "";
        String b = baseUrl.trim();
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        for (String s : KNOWN_SUFFIXES) {
            if (b.endsWith(s)) { b = b.substring(0, b.length() - s.length()); break; }
        }
        while (b.endsWith("/")) b = b.substring(0, b.length() - 1);
        return b;
    }

    public static URI resolve(String baseUrl, String path) {
        return URI.create(normalizeBase(baseUrl) + path);
    }

    /** Host (and port) of a URL, or the raw string if it does not parse. */
    public static String host(String baseUrl) {
        try {
            URI u = URI.create(normalizeBase(baseUrl));
            if (u.getHost() == null) return normalizeBase(baseUrl);
            return u.getPort() > 0 ? u.getHost() + ":" + u.getPort() : u.getHost();
        } catch (Exception e) {
            return String.valueOf(baseUrl);
        }
    }
}
