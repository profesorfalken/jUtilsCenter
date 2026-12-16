package org.jutils.center.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** A single health policy for every page. */
public final class HealthRules {

    private HealthRules() {
    }

    public static HealthReport evaluate(SystemSnapshot snapshot) {
        if (snapshot == null || snapshot.loading()) {
            return new HealthReport(HealthLevel.UNKNOWN, List.of("Waiting for a complete snapshot."));
        }
        double memory = snapshot.memoryPercent();
        if (snapshot.cpuLoad() < 0 || memory < 0 || snapshot.diskUsedPercent() < 0) {
            return new HealthReport(HealthLevel.UNKNOWN,
                    List.of("CPU, memory or disk data is unavailable."));
        }

        List<String> reasons = new ArrayList<>();
        HealthLevel level = HealthLevel.NOMINAL;
        boolean thermalKnown = snapshot.temperatureC() > 0;
        if (!thermalKnown) {
            reasons.add("CPU temperature unavailable");
        }
        if (snapshot.cpuLoad() >= HealthThresholds.CPU_CRITICAL) { level = HealthLevel.CRITICAL; reasons.add(cpu(snapshot.cpuLoad())); }
        if (memory >= HealthThresholds.MEMORY_CRITICAL) { level = HealthLevel.CRITICAL; reasons.add(memory(memory)); }
        if (snapshot.diskUsedPercent() >= HealthThresholds.DISK_CRITICAL) { level = HealthLevel.CRITICAL; reasons.add(disk(snapshot.diskUsedPercent())); }
        if (thermalKnown && snapshot.temperatureC() >= HealthThresholds.TEMP_CRITICAL) { level = HealthLevel.CRITICAL; reasons.add(temp(snapshot.temperatureC())); }
        if (snapshot.memoryPressureFull10() >= HealthThresholds.PRESSURE_FULL_CRITICAL) { level = HealthLevel.CRITICAL; reasons.add("Memory pressure full ≥ 50%"); }

        if (snapshot.cpuLoad() >= HealthThresholds.CPU_DEGRADED && level != HealthLevel.CRITICAL) { level = HealthLevel.DEGRADED; reasons.add(cpu(snapshot.cpuLoad())); }
        if (memory >= HealthThresholds.MEMORY_DEGRADED && level != HealthLevel.CRITICAL) { level = HealthLevel.DEGRADED; reasons.add(memory(memory)); }
        if (snapshot.diskUsedPercent() >= HealthThresholds.DISK_DEGRADED && level != HealthLevel.CRITICAL) { level = HealthLevel.DEGRADED; reasons.add(disk(snapshot.diskUsedPercent())); }
        if (thermalKnown && snapshot.temperatureC() >= HealthThresholds.TEMP_DEGRADED && level != HealthLevel.CRITICAL) { level = HealthLevel.DEGRADED; reasons.add(temp(snapshot.temperatureC())); }
        if (snapshot.memoryPressureSome10() >= HealthThresholds.PRESSURE_SOME_DEGRADED && level != HealthLevel.CRITICAL) { level = HealthLevel.DEGRADED; reasons.add("Memory pressure some ≥ 40%"); }

        if (level == HealthLevel.NOMINAL) {
            if (snapshot.cpuLoad() >= HealthThresholds.CPU_WATCH) { level = HealthLevel.WATCH; reasons.add(cpu(snapshot.cpuLoad())); }
            if (memory >= HealthThresholds.MEMORY_WATCH) { level = HealthLevel.WATCH; reasons.add(memory(memory)); }
            if (snapshot.diskUsedPercent() >= HealthThresholds.DISK_WATCH) { level = HealthLevel.WATCH; reasons.add(disk(snapshot.diskUsedPercent())); }
            if (thermalKnown && snapshot.temperatureC() >= HealthThresholds.TEMP_WATCH) { level = HealthLevel.WATCH; reasons.add(temp(snapshot.temperatureC())); }
            if (snapshot.memoryPressureSome10() >= HealthThresholds.PRESSURE_SOME_WATCH) { level = HealthLevel.WATCH; reasons.add("Memory pressure some ≥ 20%"); }
            if (snapshot.swapPercent() >= HealthThresholds.SWAP_WATCH) { level = HealthLevel.WATCH; reasons.add("Swap ≥ 80% used"); }
        }
        return new HealthReport(level, reasons);
    }

    public static int countAlerts(double cpu, double memory, double disk, double temperature,
                                  double pressureSome10, double swapPercent) {
        int count = 0;
        if (cpu >= HealthThresholds.CPU_WATCH) count++;
        if (memory >= HealthThresholds.MEMORY_WATCH) count++;
        if (disk >= HealthThresholds.DISK_WATCH) count++;
        if (temperature > 0 && temperature >= HealthThresholds.TEMP_WATCH) count++;
        if (pressureSome10 >= HealthThresholds.PRESSURE_SOME_WATCH) count++;
        if (swapPercent >= HealthThresholds.SWAP_WATCH) count++;
        return count;
    }

    private static String cpu(double value) {
        return String.format(Locale.ROOT, "CPU %.0f%%", value);
    }

    private static String memory(double value) {
        return String.format(Locale.ROOT, "Memory %.0f%% used", value);
    }

    private static String disk(double value) {
        return String.format(Locale.ROOT, "Storage %.0f%% used", value);
    }

    private static String temp(double value) {
        return String.format(Locale.ROOT, "Package %.0f °C", value);
    }
}
