package mk.ajhak.zdravje.ai.support;

import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * One request in flight per model. The shared Vezilka LiteLLM proxy allows a single parallel request per model
 * for every team, so calls to the same host + model queue here (fairly, in arrival order) instead of piling up
 * on the server. A caller that waits longer than {@code maxWait} gets an exception, so the router can fall back.
 */
public final class ModelGate {
    private static final ConcurrentHashMap<String, Semaphore> GATES = new ConcurrentHashMap<>();

    @FunctionalInterface
    public interface Call<T> { T run() throws Exception; }

    private ModelGate() {}

    public static String key(String baseUrlOrHost, String model) {
        return Endpoints.host(baseUrlOrHost) + "|" + (model == null ? "" : model);
    }

    public static <T> T run(String key, Duration maxWait, Call<T> call) throws Exception {
        Semaphore gate = GATES.computeIfAbsent(key, k -> new Semaphore(1, true));
        if (!gate.tryAcquire(maxWait.toMillis(), TimeUnit.MILLISECONDS)) {
            throw new IllegalStateException("model busy: " + key + " (waited " + maxWait.toSeconds() + "s)");
        }
        try {
            return call.run();
        } finally {
            gate.release();
        }
    }
}
