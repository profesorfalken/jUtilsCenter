package org.jutils.center.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class SystemDataServiceTest {

    @Test
    void timeoutNeverRunsTwoCollectorsAtOnce() throws Exception {
        BlockingCollector collector = new BlockingCollector();
        AtomicInteger maxActive = new AtomicInteger();
        AtomicInteger errors = new AtomicInteger();

        try (SystemDataService service = new SystemDataService(collector, 500,
                snapshot -> { }, error -> errors.incrementAndGet(), 100)) {
            service.start();
            long deadline = System.nanoTime() + 900_000_000L;
            while (System.nanoTime() < deadline) {
                maxActive.accumulateAndGet(collector.maxActive.get(), Math::max);
                Thread.sleep(20);
            }
            assertTrue(errors.get() > 0, "the timeout should be reported");
            assertEquals(1, maxActive.get(), "only one collect may run at a time");
        }
        assertTrue(!collector.closedWhileActive.get(),
                "collector.close must not run while collect is active");
    }

    private static final class BlockingCollector implements Collector, AutoCloseable {
        private final AtomicInteger active = new AtomicInteger();
        private final AtomicInteger maxActive = new AtomicInteger();
        private final AtomicBoolean closedWhileActive = new AtomicBoolean();

        @Override
        public SystemSnapshot collect() {
            int now = active.incrementAndGet();
            maxActive.accumulateAndGet(now, Math::max);
            long end = System.nanoTime() + 700_000_000L;
            while (System.nanoTime() < end) {
                Thread.onSpinWait();
            }
            active.decrementAndGet();
            return SystemSnapshot.collecting();
        }

        @Override
        public void close() {
            if (active.get() > 0) closedWhileActive.set(true);
        }
    }
}

class SystemDataServiceCloseTest {

    @org.junit.jupiter.api.Test
    void closeIsDeferredUntilActiveCollectFinishes() throws Exception {
        SlowCollector collector = new SlowCollector();
        SystemDataService service = new SystemDataService(collector, 500,
                snapshot -> { }, error -> { }, 100);
        service.start();
        Thread.sleep(250);
        service.close();
        org.junit.jupiter.api.Assertions.assertFalse(collector.closeCalled.get(),
                "collector close must wait for the active worker");
        // The slow collect ends at ~2.5s; the deferred close must then run.
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(8);
        while (!collector.closeCalled.get() && System.nanoTime() < deadline) {
            Thread.sleep(100);
        }
        org.junit.jupiter.api.Assertions.assertTrue(collector.closeCalled.get(),
                "collector must be closed once the active collect has finished");
    }

    private static final class SlowCollector implements Collector, AutoCloseable {
        private final java.util.concurrent.atomic.AtomicBoolean closeCalled =
                new java.util.concurrent.atomic.AtomicBoolean();

        @Override
        public SystemSnapshot collect() {
            long end = System.nanoTime() + 2_500_000_000L;
            while (System.nanoTime() < end) {
                Thread.onSpinWait();
            }
            return SystemSnapshot.collecting();
        }

        @Override
        public void close() {
            closeCalled.set(true);
        }
    }
}
