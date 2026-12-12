package mk.ajhak.zdravje.ai.support;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ModelGateTest {

    @Test
    void sameModelRunsOneAtATime() throws Exception {
        String key = ModelGate.key("https://proxy.test/v1", "serial-" + System.nanoTime());
        AtomicInteger inFlight = new AtomicInteger();
        AtomicInteger maxSeen = new AtomicInteger();
        Thread[] threads = new Thread[4];
        for (int i = 0; i < threads.length; i++) {
            threads[i] = Thread.ofVirtual().start(() -> {
                try {
                    ModelGate.run(key, Duration.ofSeconds(5), () -> {
                        maxSeen.accumulateAndGet(inFlight.incrementAndGet(), Math::max);
                        Thread.sleep(30);
                        inFlight.decrementAndGet();
                        return null;
                    });
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            });
        }
        for (Thread t : threads) t.join();
        assertEquals(1, maxSeen.get());
    }

    @Test
    void differentModelsDoNotBlockEachOther() throws Exception {
        String a = ModelGate.key("https://proxy.test/v1", "a-" + System.nanoTime());
        String b = ModelGate.key("https://proxy.test/v1", "b-" + System.nanoTime());
        CountDownLatch holding = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder = Thread.ofVirtual().start(() -> {
            try {
                ModelGate.run(a, Duration.ofSeconds(5), () -> { holding.countDown(); release.await(); return null; });
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        holding.await();
        assertEquals("ok", ModelGate.run(b, Duration.ofMillis(200), () -> "ok"));
        release.countDown();
        holder.join();
    }

    @Test
    void waitingTooLongFailsSoTheRouterCanFallBack() throws Exception {
        String key = ModelGate.key("https://proxy.test/v1", "busy-" + System.nanoTime());
        CountDownLatch holding = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread holder = Thread.ofVirtual().start(() -> {
            try {
                ModelGate.run(key, Duration.ofSeconds(5), () -> { holding.countDown(); release.await(); return null; });
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        holding.await();
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> ModelGate.run(key, Duration.ofMillis(50), () -> "never"));
        assertTrue(e.getMessage().contains("model busy"));
        release.countDown();
        holder.join();
    }

    @Test
    void releasesTheGateWhenTheCallFails() throws Exception {
        String key = ModelGate.key("https://proxy.test/v1", "fail-" + System.nanoTime());
        assertThrows(IllegalStateException.class,
                () -> ModelGate.run(key, Duration.ofSeconds(1), () -> { throw new IllegalStateException("boom"); }));
        assertEquals("ok", ModelGate.run(key, Duration.ofMillis(100), () -> "ok"));
    }
}
