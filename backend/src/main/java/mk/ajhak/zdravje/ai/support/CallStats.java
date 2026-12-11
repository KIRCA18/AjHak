package mk.ajhak.zdravje.ai.support;

import java.time.Instant;

/** Last-call telemetry for one provider (shown by GET /api/admin/providers). Thread-safe. */
public final class CallStats {
    private volatile Long lastLatencyMs;
    private volatile String lastError;
    private volatile Instant lastCallAt;

    public void success(long latencyMs) {
        lastLatencyMs = latencyMs;
        lastError = null;
        lastCallAt = Instant.now();
    }

    public void failure(long latencyMs, Throwable error) {
        lastLatencyMs = latencyMs;
        lastError = describe(error);
        lastCallAt = Instant.now();
    }

    public Long lastLatencyMs() { return lastLatencyMs; }
    public String lastError() { return lastError; }
    public Instant lastCallAt() { return lastCallAt; }

    public static String describe(Throwable e) {
        if (e == null) return null;
        Throwable t = e;
        if (t.getCause() != null && (t.getMessage() == null || t.getMessage().isBlank())) t = t.getCause();
        String msg = t.getMessage();
        String s = t.getClass().getSimpleName() + (msg == null || msg.isBlank() ? "" : ": " + msg);
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }
}
