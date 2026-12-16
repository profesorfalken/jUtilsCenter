package org.jutils.center.core;

import java.util.List;

public record HealthReport(HealthLevel level, List<String> reasons) {

    public HealthReport {
        reasons = reasons == null ? List.of() : List.copyOf(reasons);
    }

    public int score() {
        return level.score();
    }

    public String summary() {
        return switch (level) {
            case NOMINAL -> "All core signals within range.";
            case WATCH -> "Elevated load or memory pressure; keep an eye on it.";
            case DEGRADED -> "A core signal is degraded; investigate the cause.";
            case CRITICAL -> "Critical resource pressure; action recommended.";
            case UNKNOWN -> "One or more core signals are unavailable.";
        };
    }
}
