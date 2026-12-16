package org.jutils.center.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class HealthVerdictTest {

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
    void securityIsIndependentFromPerformance() {
        SystemSnapshot snapshot = SystemSnapshot.builder()
                .cpuLoad(42).memoryUsedGb(8).memoryTotalGb(16).memoryAvailableGb(8)
                .diskUsedPercent(55).temperatureC(61)
                .securityChecks(List.of(new SystemSnapshot.SecurityCheck("Secure Boot", "FAIL", "disabled")))
                .build();
        HealthVerdict verdict = HealthVerdict.of(snapshot);
        assertEquals(HealthLevel.NOMINAL, verdict.performance());
        assertEquals(HealthVerdict.SecurityLevel.ACTION, verdict.security());
    }

    @Test
    void emptySecurityIsUnknownNotPass() {
        HealthVerdict verdict = HealthVerdict.of(safe());
        assertEquals(HealthVerdict.SecurityLevel.UNKNOWN, verdict.security());
    }

    @Test
    void targetFollowsTheIssueNotTheLocalizedText() {
        SystemSnapshot security = SystemSnapshot.builder()
                .cpuLoad(42).memoryUsedGb(8).memoryTotalGb(16).memoryAvailableGb(8)
                .diskUsedPercent(55).temperatureC(61)
                .securityChecks(List.of(new SystemSnapshot.SecurityCheck("Secure Boot", "FAIL", "disabled")))
                .build();
        assertEquals(HealthVerdict.Target.SECURITY, HealthVerdict.of(security).target());
    }

    @Test
    void warningsMakeDataPartial() {
        SystemSnapshot snapshot = SystemSnapshot.builder()
                .cpuLoad(42).memoryUsedGb(8).memoryTotalGb(16).memoryAvailableGb(8)
                .diskUsedPercent(55).temperatureC(61)
                .warnings(List.of("sensor unavailable"))
                .build();
        assertEquals(HealthVerdict.DataQuality.PARTIAL, HealthVerdict.of(snapshot).dataQuality());
    }

    @Test
    void naHardeningGapsDoNotBecomePlainPass() {
        SystemSnapshot snapshot = SystemSnapshot.builder()
                .cpuLoad(42).memoryUsedGb(8).memoryTotalGb(16).memoryAvailableGb(8)
                .diskUsedPercent(55).temperatureC(61)
                .securityChecks(List.of(
                        new SystemSnapshot.SecurityCheck("Firewall", "PASS", "active"),
                        new SystemSnapshot.SecurityCheck("TPM", "N/A", "not present"),
                        new SystemSnapshot.SecurityCheck("SELinux", "N/A", "not present")))
                .build();
        HealthVerdict verdict = HealthVerdict.of(snapshot);
        assertEquals(HealthVerdict.SecurityLevel.PASS_WITH_GAPS, verdict.security());
        assertEquals(HealthVerdict.Target.SECURITY, verdict.target());
        assertTrue(verdict.reasons().stream().anyMatch(r -> r.contains("hardening not applicable")),
                verdict.reasons().toString());
    }

    @Test
    void targetRoutesByDominantCause() {
        SystemSnapshot disk = SystemSnapshot.builder()
                .cpuLoad(42).memoryUsedGb(8).memoryTotalGb(16).memoryAvailableGb(8)
                .diskUsedPercent(96).temperatureC(61).build();
        assertEquals(HealthVerdict.Target.STORAGE, HealthVerdict.of(disk).target());
        SystemSnapshot memory = SystemSnapshot.builder()
                .cpuLoad(42).memoryUsedGb(15.9).memoryTotalGb(16).memoryAvailableGb(0.1)
                .diskUsedPercent(55).temperatureC(61).build();
        assertEquals(HealthVerdict.Target.MEMORY, HealthVerdict.of(memory).target());
        SystemSnapshot thermal = SystemSnapshot.builder()
                .cpuLoad(42).memoryUsedGb(8).memoryTotalGb(16).memoryAvailableGb(8)
                .diskUsedPercent(55).temperatureC(96).build();
        assertEquals(HealthVerdict.Target.SENSORS, HealthVerdict.of(thermal).target());
    }

    @Test
    void failedSnapshotIsDataError() {
        assertEquals(HealthVerdict.DataQuality.ERROR,
                HealthVerdict.of(SystemSnapshot.failed("boom")).dataQuality());
    }

    @Test
    void staleSnapshotCarriesAgeReason() {
        SystemSnapshot snapshot = SystemSnapshot.builder()
                .capturedAt(java.time.Instant.now().minusSeconds(30))
                .cpuLoad(42).memoryUsedGb(8).memoryTotalGb(16).memoryAvailableGb(8)
                .diskUsedPercent(55).temperatureC(61).build();
        HealthVerdict verdict = HealthVerdict.of(snapshot);
        assertEquals(HealthVerdict.DataQuality.STALE, verdict.dataQuality());
        assertTrue(verdict.shortReason().contains("Data: snapshot is"), verdict.shortReason());
        assertFalse(verdict.nextStep().isBlank());
    }

    @Test
    void asFailedPreservesLastGoodData() {
        SystemSnapshot good = safe();
        SystemSnapshot failed = good.asFailed("boom");
        assertTrue(failed.failed());
        assertEquals(42, failed.cpuLoad(), 0.001);
        assertEquals(HealthVerdict.DataQuality.ERROR, HealthVerdict.of(failed).dataQuality());
    }

    @Test
    void failedDataDominatesTarget() {
        SystemSnapshot failed = safe().asFailed("boom");
        assertEquals(HealthVerdict.Target.DIAGNOSTICS, HealthVerdict.of(failed).target());
        assertTrue(HealthVerdict.of(failed).shortReason().contains("Data:"), HealthVerdict.of(failed).shortReason());
    }
}
