package org.jutils.center.core;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Runs the collector off the FX thread and delivers snapshots at the requested rate. */
public final class SystemDataService implements AutoCloseable {

    private final Collector collector;
    private final Consumer<SystemSnapshot> onSnapshot;
    private final Consumer<Throwable> onError;
    private final long intervalMs;
    private final long collectTimeoutMs;
    private final ScheduledExecutorService executor;
    private final List<ExecutorService> workers = new CopyOnWriteArrayList<>();
    private volatile ExecutorService worker;
    private volatile boolean closed;
    private volatile boolean paused;
    private volatile boolean poisoned;
    private final AtomicBoolean resumePending = new AtomicBoolean();
    private volatile boolean activeCollect;
    private final AtomicBoolean sampling = new AtomicBoolean();
    private final AtomicBoolean closeStarted = new AtomicBoolean();
    private final AtomicBoolean collectorClosed = new AtomicBoolean();

    public SystemDataService(Collector collector, long intervalMs,
                             Consumer<SystemSnapshot> onSnapshot,
                             Consumer<Throwable> onError) {
        this(collector, intervalMs, onSnapshot, onError, 8_000);
    }

    SystemDataService(Collector collector, long intervalMs,
                      Consumer<SystemSnapshot> onSnapshot,
                      Consumer<Throwable> onError,
                      long collectTimeoutMs) {
        this.collector = collector;
        this.intervalMs = Math.max(500, intervalMs);
        this.collectTimeoutMs = Math.max(50, collectTimeoutMs);
        this.onSnapshot = onSnapshot;
        this.onError = onError;
        this.executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "jutils-collector");
            thread.setDaemon(true);
            return thread;
        });
        this.worker = registerWorker();
    }

    private ExecutorService registerWorker() {
        ExecutorService created = newWorker();
        workers.add(created);
        return created;
    }

    private static ExecutorService newWorker() {
        return Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "jutils-collector-worker");
            thread.setDaemon(true);
            return thread;
        });
    }

    public void start() {
        if (closed) {
            return;
        }
        executor.scheduleWithFixedDelay(this::sample, 0, intervalMs, TimeUnit.MILLISECONDS);
    }

    public void setPaused(boolean value) {
        boolean wasPaused = paused;
        paused = value;
        if (wasPaused && !value && !closed) {
            // The reset itself runs inside the worker, just before collect().
            resumePending.set(true);
            executor.execute(this::sample);
        }
    }

    public boolean paused() {
        return paused;
    }

    public boolean poisoned() {
        return poisoned;
    }

    /** Recovery after a poisoned worker: fresh worker + baseline reset. */
    public void restartSampling() {
        if (closed) return;
        poisoned = false;
        ExecutorService previous = worker;
        worker = registerWorker();
        if (previous != null) {
            workers.remove(previous);
            previous.shutdownNow();
        }
        collector.resetPools();
        resumePending.set(true);
        executor.execute(this::sample);
    }

    public void recheck() {
        if (closed) return;
        collector.invalidateProbes();
        executor.execute(this::sample);
    }

    private void sample() {
        if (closed || paused || poisoned || !sampling.compareAndSet(false, true)) {
            return;
        }
        try {
            sampleOnce();
        } finally {
            sampling.set(false);
        }
    }

    private void sampleOnce() {
        ExecutorService current = worker;
        Future<SystemSnapshot> future;
        try {
            future = current.submit(() -> {
                activeCollect = true;
                try {
                    if (resumePending.getAndSet(false)) {
                        collector.onResume();
                    }
                    return collector.collect();
                } finally {
                    activeCollect = false;
                }
            });
        } catch (RuntimeException e) {
            activeCollect = false;
            report(e);
            return;
        }
        try {
            SystemSnapshot snapshot = future.get(collectTimeoutMs, TimeUnit.MILLISECONDS);
            if (!closed && !paused) {
                onSnapshot.accept(snapshot);
            }
        } catch (TimeoutException e) {
            future.cancel(true);
            current.shutdownNow();
            boolean stopped;
            try {
                stopped = current.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                stopped = false;
            }
            if (!stopped) {
                if (current == worker) {
                    poisoned = true;
                }
                report(new TimeoutException("collector did not stop; sampling disabled"));
            } else if (current == worker) {
                workers.remove(current);
                worker = registerWorker();
                report(new TimeoutException("collector did not finish within "
                        + collectTimeoutMs + " ms"));
            }
        } catch (ExecutionException e) {
            report(e.getCause() == null ? e : e.getCause());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Throwable error) {
            report(error);
        }
    }

    private void report(Throwable error) {
        if (closed) {
            return;
        }
        try {
            onError.accept(error);
        } catch (Throwable ignored) {
            // A failing error handler must not kill the scheduler.
        }
    }

    private boolean allWorkersTerminated() {
        for (ExecutorService candidate : workers) {
            if (!candidate.isTerminated()) return false;
        }
        return true;
    }

    private void closeCollectorOnce() {
        if (activeCollect || !collectorClosed.compareAndSet(false, true)) {
            return;
        }
        if (collector instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception ignored) {
                // Shutdown must not fail because a library close failed.
            }
        }
    }

    @Override
    public void close() {
        if (!closeStarted.compareAndSet(false, true)) {
            return;
        }
        closed = true;
        paused = true;
        executor.shutdownNow();
        for (ExecutorService candidate : workers) {
            candidate.shutdownNow();
        }
        try {
            executor.awaitTermination(2, TimeUnit.SECONDS);
            for (ExecutorService candidate : workers) {
                candidate.awaitTermination(1, TimeUnit.SECONDS);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (!activeCollect && allWorkersTerminated()) {
            closeCollectorOnce();
            return;
        }
        // Never close a native collector while collect() may still be running;
        // finish the close when the abandoned worker really terminates.
        List<ExecutorService> snapshotWorkers = List.copyOf(workers);
        Thread deferred = new Thread(() -> {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(120);
            while (System.nanoTime() < deadline) {
                boolean done = !activeCollect;
                for (ExecutorService candidate : snapshotWorkers) {
                    if (!candidate.isTerminated()) {
                        done = false;
                        break;
                    }
                }
                if (done) break;
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            closeCollectorOnce();
        }, "jutils-collector-closer");
        deferred.setDaemon(true);
        deferred.start();
    }
}
