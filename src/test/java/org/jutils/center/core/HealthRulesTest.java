package org.jutils.center.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class HealthRulesTest {

    private static SystemSnapshot safe() {
        return SystemSnapshot.builder()
                .cpuLoad(42)
                .memoryUsedGb(8)
                .memoryTotalGb(16)
                .memoryAvailableGb(8)
                .diskUsedPercent(55)
                .temperatureC(61)
                .build();
    }

    @Test
    void nominalWhenAllSignalsAreHealthy() {
        assertEquals(HealthLevel.NOMINAL, HealthRules.evaluate(safe()).level());
    }

    @Test
    void degradedWhenCpuIsHigh() {
        SystemSnapshot snapshot = SystemSnapshot.builder()
                .cpuLoad(90)
                .memoryUsedGb(8)
                .memoryTotalGb(16)
                .memoryAvailableGb(8)
                .diskUsedPercent(55)
                .temperatureC(61)
                .build();
        assertEquals(HealthLevel.DEGRADED, HealthRules.evaluate(snapshot).level());
    }

    @Test
    void criticalWhenMemoryIsExhausted() {
        SystemSnapshot snapshot = SystemSnapshot.builder()
                .cpuLoad(42)
                .memoryUsedGb(15.8)
                .memoryTotalGb(16)
                .memoryAvailableGb(0.2)
                .diskUsedPercent(55)
                .temperatureC(61)
                .build();
        assertEquals(HealthLevel.CRITICAL, HealthRules.evaluate(snapshot).level());
    }

    @Test
    void temperatureIsOptional() {
        SystemSnapshot snapshot = SystemSnapshot.builder()
                .cpuLoad(42)
                .memoryUsedGb(8)
                .memoryTotalGb(16)
                .memoryAvailableGb(8)
                .diskUsedPercent(55)
                .temperatureC(0)
                .build();
        assertEquals(HealthLevel.NOMINAL, HealthRules.evaluate(snapshot).level());
    }

    @Test
    void unknownWhenCpuIsUnavailable() {
        SystemSnapshot snapshot = SystemSnapshot.builder()
                .cpuLoad(-1)
                .memoryUsedGb(8)
                .memoryTotalGb(16)
                .memoryAvailableGb(8)
                .diskUsedPercent(55)
                .temperatureC(61)
                .build();
        assertEquals(HealthLevel.UNKNOWN, HealthRules.evaluate(snapshot).level());
    }

    @Test
    void alertsIncludePressureAndSwap() {
        assertEquals(2, HealthRules.countAlerts(42, 30, 20, 50, 25, 90));
        assertEquals(0, HealthRules.countAlerts(42, 30, 20, 50, 0, 0));
    }

    @Test
    void unknownWhenCoreSignalIsMissing() {
        SystemSnapshot snapshot = SystemSnapshot.builder()
                .cpuLoad(42)
                .memoryUsedGb(-1)
                .memoryTotalGb(16)
                .memoryAvailableGb(-1)
                .diskUsedPercent(55)
                .temperatureC(61)
                .build();
        assertEquals(HealthLevel.UNKNOWN, HealthRules.evaluate(snapshot).level());
    }
}
