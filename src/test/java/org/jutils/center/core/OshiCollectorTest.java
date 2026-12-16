package org.jutils.center.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class OshiCollectorTest {

    @Test
    void convertsHertzToMegahertz() {
        assertEquals(3600.0, OshiCollector.averageMhz(new long[]{3_600_000_000L}), 0.001);
        assertEquals(3000.0, OshiCollector.averageMhz(new long[]{0, 3_000_000_000L}), 0.001);
    }

    @Test
    void missingFrequencyIsUnknown() {
        assertEquals(-1.0, OshiCollector.averageMhz(new long[0]), 0.001);
        assertEquals(-1.0, OshiCollector.averageMhz(null), 0.001);
    }

    @Test
    void stripsOnlyRealPartitionSuffixes() {
        assertEquals("nvme0n1", OshiCollector.stripPartition("nvme0n1p2"));
        assertEquals("nvme0n1", OshiCollector.stripPartition("nvme0n1"));
        assertEquals("mmcblk0", OshiCollector.stripPartition("mmcblk0p1"));
        assertEquals("mmcblk0", OshiCollector.stripPartition("mmcblk0"));
        assertEquals("sda", OshiCollector.stripPartition("sda1"));
        assertEquals("md0", OshiCollector.stripPartition("md0p1"));
        assertEquals("dm-0", OshiCollector.stripPartition("dm-0"));
    }
}
