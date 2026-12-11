package mk.ajhak.zdravje.ai.support;

import java.io.Closeable;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Closes a stream that has been silent for longer than the idle timeout, so a stalled model server
 * cannot hang a request forever. Streams that keep producing tokens may run as long as they like.
 */
public final class IdleWatchdog {
    private static final ScheduledExecutorService SCHEDULER = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "ai-idle-watchdog");
        t.setDaemon(true);
        return t;
    });

    private IdleWatchdog() {}

    public static Watch watch(Closeable target, Duration idleTimeout) {
        return new Watch(target, idleTimeout.toMillis());
    }

    public static final class Watch implements AutoCloseable {
        private final Closeable target;
        private final long idleMs;
        private volatile long lastActivity = System.currentTimeMillis();
        private volatile boolean fired;
        private final ScheduledFuture<?> task;

        private Watch(Closeable target, long idleMs) {
            this.target = target;
            this.idleMs = idleMs;
            long period = Math.max(100, Math.min(1000, idleMs / 4));
            this.task = SCHEDULER.scheduleAtFixedRate(this::check, period, period, TimeUnit.MILLISECONDS);
        }

        public void touch() { lastActivity = System.currentTimeMillis(); }

        /** true when the watchdog closed the stream because of inactivity. */
        public boolean fired() { return fired; }

        private void check() {
            if (System.currentTimeMillis() - lastActivity > idleMs) {
                fired = true;
                task.cancel(false);
                try { target.close(); } catch (Exception ignored) { }
            }
        }

        @Override
        public void close() { task.cancel(false); }
    }
}
