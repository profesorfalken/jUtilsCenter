package org.jutils.center.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.jutils.jhardware.metrics.CpuCoreSample;
import org.jutils.jhardware.metrics.CpuSample;
import org.jutils.jhardware.metrics.CpuTimes;
import org.jutils.jhardware.metrics.HardwareMetrics;
import org.jutils.jhardware.metrics.MemorySample;
import org.jutils.jhardware.metrics.MetricsSample;

class JHardwareLiveMetricsTest {

    private static final long GIB = 1024L * 1024L * 1024L;
    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant T1 = Instant.parse("2026-01-01T00:00:02Z");

    @Test
    void firstSampleHasUnknownCpuLoadThenUsesDelta() {
        JHardwareLiveMetrics live = new JHardwareLiveMetrics(sequence(
                sample(times(50, 40, 10), times(50, 40, 10)),
                sample(times(100, 80, 20), times(150, 40, 10))), 0);

        assertTrue(live.available());
        JHardwareLiveMetrics.Reading first = live.sample();
        assertNotNull(first);
        assertEquals(-1, first.cpu().loadPercent(), 0.001);
        assertEquals(-1, first.cpu().coreLoadPercents()[0], 0.001);

        JHardwareLiveMetrics.Reading second = live.sample();
        assertEquals(50, second.cpu().loadPercent(), 0.001);
        assertEquals(100, second.cpu().coreLoadPercents()[0], 0.001);
        assertEquals(3200, second.cpu().mhz(), 0.001);
    }

    @Test
    void resetDropsTheBaseline() {
        JHardwareLiveMetrics live = new JHardwareLiveMetrics(sequence(
                sample(times(50, 40, 10), times(50, 40, 10)),
                sample(times(100, 80, 20), times(150, 40, 10)),
                sample(times(100, 80, 20), times(150, 40, 10))), 0);

        live.sample();
        assertEquals(50, live.sample().cpu().loadPercent(), 0.001);
        live.reset();
        assertEquals(-1, live.sample().cpu().loadPercent(), 0.001);
    }

    @Test
    void counterResetProducesUnknownInsteadOfNegativeLoad() {
        JHardwareLiveMetrics live = new JHardwareLiveMetrics(sequence(
                sample(times(100, 80, 20), times(50, 40, 10)),
                sample(times(50, 40, 10), times(50, 40, 10))), 0);

        live.sample();
        assertEquals(-1, live.sample().cpu().loadPercent(), 0.001);
    }

    @Test
    void convertsMemoryBytesToGibAndComputesPercent() {
        JHardwareLiveMetrics live = new JHardwareLiveMetrics(sequence(
                sample(times(50, 40, 10), times(50, 40, 10))), 0);

        JHardwareLiveMetrics.Memory memory = live.sample().memory();
        assertEquals(8.0, memory.usedGb(), 0.001);
        assertEquals(16.0, memory.totalGb(), 0.001);
        assertEquals(8.0, memory.availableGb(), 0.001);
        assertEquals(4.0, memory.freeGb(), 0.001);
        assertEquals(5.0, memory.cachedGb(), 0.001);
        assertEquals(1.0, memory.buffersGb(), 0.001);
        assertEquals(1.0, memory.swapUsedGb(), 0.001);
        assertEquals(4.0, memory.swapTotalGb(), 0.001);
        assertEquals(50.0, memory.percent(), 0.001);
    }

    @Test
    void unavailableProviderReturnsNullAndKeepsRunning() {
        JHardwareLiveMetrics live = new JHardwareLiveMetrics(null, 0);
        assertFalse(live.available());
        assertNull(live.sample());

        JHardwareLiveMetrics created = JHardwareLiveMetrics.create();
        assertNotNull(created);
    }

    @Test
    void nullMetricsDoNotLookLikeZeroValues() {
        MetricsSample noCpu = new MetricsSample(T0, null, null, List.of(), List.of(), List.of());
        JHardwareLiveMetrics live = new JHardwareLiveMetrics(sequence(noCpu), 0);

        JHardwareLiveMetrics.Reading reading = live.sample();
        assertNull(reading.cpu());
        assertNull(reading.memory());
    }

    private static CpuTimes times(long user, long idle, long iowait) {
        return new CpuTimes(user, 0, 0, idle, iowait, 0, 0, 0);
    }

    private static MetricsSample sample(CpuTimes total, CpuTimes core) {
        CpuSample cpu = new CpuSample(T0, total, null, 3200.0,
                List.of(new CpuCoreSample(0, core, null)));
        MemorySample memory = new MemorySample(T0, 16 * GIB, 4 * GIB, 8 * GIB,
                4 * GIB, 3 * GIB, 1 * GIB, 5 * GIB);
        return new MetricsSample(T0, cpu, memory, List.of(), List.of(), List.of());
    }

    private static HardwareMetrics sequence(MetricsSample... samples) {
        return new HardwareMetrics() {
            private int index;

            @Override
            public MetricsSample sample() {
                MetricsSample value = samples[Math.min(index, samples.length - 1)];
                index++;
                return value;
            }

            @Override
            public MetricsSample sampleSince(MetricsSample previous) {
                return sample();
            }
        };
    }
}
