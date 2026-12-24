package org.jutils.center.core;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

import org.jutils.jhardware.metrics.CpuCoreSample;
import org.jutils.jhardware.metrics.CpuSample;
import org.jutils.jhardware.metrics.CpuTimes;
import org.jutils.jhardware.metrics.HardwareMetrics;
import org.jutils.jhardware.metrics.MemorySample;
import org.jutils.jhardware.metrics.MetricsFactory;
import org.jutils.jhardware.metrics.MetricsSample;
import org.jutils.jhardware.util.OsFamily;

/**
 * Live CPU and memory readings from jHardware 1.4's metrics API.
 * Unsupported platforms create an unavailable instance rather than failing the
 * application, so the collector can fall back to OSHI.
 */
public final class JHardwareLiveMetrics {

    private static final double GIB = 1024.0 * 1024.0 * 1024.0;

    public record Cpu(double loadPercent, double[] coreLoadPercents, double mhz) {
        public Cpu {
            coreLoadPercents = coreLoadPercents == null ? new double[0] : coreLoadPercents.clone();
        }

        @Override
        public double[] coreLoadPercents() {
            return coreLoadPercents.clone();
        }
    }

    public record Memory(double usedGb, double totalGb, double availableGb, double freeGb,
                         double cachedGb, double buffersGb, double swapUsedGb, double swapTotalGb,
                         double percent) {
    }

    public record Reading(Instant timestamp, Cpu cpu, Memory memory) {
    }

    private final HardwareMetrics metrics;
    private final long warmUpMillis;
    private final ReentrantLock lock = new ReentrantLock();
    private volatile MetricsSample previous;

    JHardwareLiveMetrics(HardwareMetrics metrics, long warmUpMillis) {
        this.metrics = metrics;
        this.warmUpMillis = Math.max(0, warmUpMillis);
    }

    public static JHardwareLiveMetrics create() {
        try {
            return new JHardwareLiveMetrics(MetricsFactory.create(OsFamily.current()), 250);
        } catch (RuntimeException | LinkageError e) {
            return new JHardwareLiveMetrics(null, 0);
        }
    }

    public boolean available() {
        return metrics != null;
    }

    /** Drops the baseline so the next sample does not use counters from before a pause. */
    public void reset() {
        previous = null;
    }

    /**
     * Returns one sample, computing CPU load from the previous sample.
     * Returns {@code null} when the platform is unsupported, another call is in
     * flight, or the library cannot produce a sample.
     */
    public Reading sample() {
        if (metrics == null || !lock.tryLock()) {
            return null;
        }
        try {
            MetricsSample before = previous;
            MetricsSample current = metrics.sample();
            if (current == null) {
                return null;
            }
            if (before == null && warmUpMillis > 0) {
                try {
                    Thread.sleep(warmUpMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                before = current;
                current = metrics.sample();
                if (current == null) {
                    return null;
                }
            }
            Reading reading = toReading(before, current);
            previous = current;
            return reading;
        } finally {
            lock.unlock();
        }
    }

    private static Reading toReading(MetricsSample before, MetricsSample current) {
        CpuSample currentCpu = current.getCpu();
        Cpu cpu = null;
        if (currentCpu != null) {
            CpuSample beforeCpu = before == null ? null : before.getCpu();
            double load = beforeCpu == null ? -1 : cpuLoad(beforeCpu.getTotalTimes(), currentCpu.getTotalTimes());
            Map<Integer, CpuTimes> beforeCores = new HashMap<>();
            if (beforeCpu != null && beforeCpu.getCores() != null) {
                for (CpuCoreSample core : beforeCpu.getCores()) {
                    if (core != null && core.getTimes() != null) {
                        beforeCores.put(core.getIndex(), core.getTimes());
                    }
                }
            }
            List<CpuCoreSample> currentCores = currentCpu.getCores();
            double[] coreLoads = new double[currentCores == null ? 0 : currentCores.size()];
            if (currentCores != null) {
                for (int i = 0; i < currentCores.size(); i++) {
                    CpuCoreSample core = currentCores.get(i);
                    CpuTimes beforeTimes = core == null ? null : beforeCores.get(core.getIndex());
                    coreLoads[i] = core == null ? -1 : cpuLoad(beforeTimes, core.getTimes());
                }
            }
            double mhz = currentCpu.getMhz() == null ? -1 : currentCpu.getMhz();
            cpu = new Cpu(load, coreLoads, mhz);
        }
        Memory memory = current.getMemory() == null ? null : toMemory(current.getMemory());
        return new Reading(current.getTimestamp(), cpu, memory);
    }

    static double cpuLoad(CpuTimes previous, CpuTimes current) {
        if (previous == null || current == null) {
            return -1;
        }
        long total = current.getTotal() - previous.getTotal();
        long idle = (current.getIdle() - previous.getIdle())
                + (current.getIowait() - previous.getIowait());
        if (total <= 0 || idle < 0 || idle > total) {
            return -1;
        }
        return clamp(100.0 * (total - idle) / total);
    }

    private static Memory toMemory(MemorySample sample) {
        long total = value(sample.getTotalBytes());
        long available = value(sample.getAvailableBytes());
        long free = value(sample.getFreeBytes());
        long cached = value(sample.getCachedBytes());
        long buffers = value(sample.getBuffersBytes());
        long swapTotal = value(sample.getSwapTotalBytes());
        long swapFree = value(sample.getSwapFreeBytes());
        double totalGb = total > 0 ? total / GIB : -1;
        double availableGb = available >= 0 ? available / GIB : -1;
        double usedGb = total > 0 && available >= 0 ? Math.max(0, total - available) / GIB : -1;
        double percent = total > 0 && available >= 0
                ? clamp(100.0 * Math.max(0, total - available) / total) : -1;
        double swapTotalGb = swapTotal >= 0 ? swapTotal / GIB : -1;
        double swapUsedGb = swapTotal >= 0 && swapFree >= 0
                ? Math.max(0, swapTotal - swapFree) / GIB : -1;
        return new Memory(usedGb, totalGb, availableGb,
                free >= 0 ? free / GIB : -1,
                cached >= 0 ? cached / GIB : -1,
                buffers >= 0 ? buffers / GIB : -1,
                swapUsedGb, swapTotalGb, percent);
    }

    private static long value(Long value) {
        return value == null ? -1 : value;
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(100, value));
    }
}
