package mk.ajhak.zdravje.ai.support;

import java.io.IOException;

/** Non-2xx answer from a model endpoint. */
public class HttpStatusException extends IOException {
    private final int status;

    public HttpStatusException(int status, String body) {
        super("HTTP " + status + (body == null || body.isBlank() ? "" : ": " + abbreviate(body)));
        this.status = status;
    }

    public int status() { return status; }

    private static String abbreviate(String s) {
        String t = s.strip().replaceAll("\\s+", " ");
        return t.length() > 300 ? t.substring(0, 300) + "…" : t;
    }
}
