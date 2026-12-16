package org.jutils.center.core;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Product verdict: performance, security and data quality are separate axes. */
public record HealthVerdict(HealthLevel performance, SecurityLevel security,
                            DataQuality dataQuality, List<String> reasons) {

    public enum SecurityLevel { PASS, PASS_WITH_GAPS, REVIEW, ACTION, UNKNOWN }

    public enum Target { NONE, SECURITY, CPU, MEMORY, STORAGE, SENSORS, DIAGNOSTICS }

    public enum DataQuality { LOADING, COMPLETE, PARTIAL, STALE, ERROR }

    public HealthVerdict {
        reasons = reasons == null ? List.of() : List.copyOf(reasons);
    }

    public static HealthVerdict of(SystemSnapshot snapshot) {
        if (snapshot == null) {
            return new HealthVerdict(HealthLevel.UNKNOWN, SecurityLevel.UNKNOWN,
                    DataQuality.LOADING, List.of());
        }
        HealthReport report = HealthRules.evaluate(snapshot);
        List<String> reasons = new ArrayList<>(report.reasons());

        int pass = 0;
        int warn = 0;
        int fail = 0;
        int unknown = 0;
        int na = 0;
        for (SystemSnapshot.SecurityCheck check : snapshot.securityChecks()) {
            switch (check.status()) {
                case "PASS" -> pass++;
                case "WARN" -> warn++;
                case "FAIL" -> fail++;
                case "N/A" -> na++;
                default -> unknown++;
            }
        }
        SecurityLevel security;
        if (snapshot.loading() || snapshot.securityChecks().isEmpty()) {
            security = SecurityLevel.UNKNOWN;
        } else if (fail > 0) {
            security = SecurityLevel.ACTION;
            for (SystemSnapshot.SecurityCheck check : snapshot.securityChecks()) {
                if ("FAIL".equals(check.status())) {
                    reasons.add("Security: " + check.name() + " — " + check.detail());
                }
            }
        } else if (warn > 0) {
            security = SecurityLevel.REVIEW;
            for (SystemSnapshot.SecurityCheck check : snapshot.securityChecks()) {
                if ("WARN".equals(check.status())) {
                    reasons.add("Security: " + check.name() + " — " + check.detail());
                }
            }
        } else if (unknown > 0) {
            security = pass > 0 ? SecurityLevel.REVIEW : SecurityLevel.UNKNOWN;
            reasons.add("Security: " + unknown + " check(s) could not be verified");
        } else if (pass == 0 && na > 0) {
            security = SecurityLevel.UNKNOWN;
            reasons.add("Security: no applicable checks could be evaluated");
        } else if (na > 0) {
            security = SecurityLevel.PASS_WITH_GAPS;
            for (SystemSnapshot.SecurityCheck check : snapshot.securityChecks()) {
                if ("N/A".equals(check.status())) {
                    reasons.add("Security hardening not applicable: " + check.name() + " \u2014 " + check.detail());
                }
            }
        } else {
            security = SecurityLevel.PASS;
        }

        DataQuality data;
        long securityAge = snapshot.securityCheckedAt() == null ? -1
                : Duration.between(snapshot.securityCheckedAt(), Instant.now()).toSeconds();
        long softwareAge = snapshot.softwareCheckedAt() == null ? -1
                : Duration.between(snapshot.softwareCheckedAt(), Instant.now()).toSeconds();
        boolean sectionsStale = securityAge > 75 || softwareAge > 75;
        if (snapshot.failed()) {
            data = DataQuality.ERROR;
            reasons.add("Data: collector failed");
        } else if (snapshot.loading()) {
            data = DataQuality.LOADING;
        } else if (sectionsStale) {
            data = DataQuality.PARTIAL;
            if (snapshot.capturedAt() != null) {
                long snapshotAge = Duration.between(snapshot.capturedAt(), Instant.now()).toSeconds();
                if (snapshotAge > 6) reasons.add("Data: snapshot is " + snapshotAge + " s old");
            }
            if (securityAge > 75) reasons.add("Data: security checks are " + securityAge + " s old");
            if (softwareAge > 75) reasons.add("Data: software data is " + softwareAge + " s old");
        } else if (snapshot.capturedAt() != null
                && Duration.between(snapshot.capturedAt(), Instant.now()).toSeconds() > 6) {
            data = DataQuality.STALE;
            reasons.add("Data: snapshot is "
                    + Duration.between(snapshot.capturedAt(), Instant.now()).toSeconds() + " s old");
        } else if (!snapshot.warnings().isEmpty()) {
            data = DataQuality.PARTIAL;
            reasons.add("Data: " + snapshot.warnings().size() + " collector warning(s)");
        } else {
            data = DataQuality.COMPLETE;
        }
        if (snapshot.capturedAt() == null && data != DataQuality.ERROR) {
            data = DataQuality.LOADING;
        }
        return new HealthVerdict(report.level(), security, data, reasons);
    }

    public String headline() {
        return "Performance " + performance + "  ·  Security " + security
                + "  ·  Data " + dataQuality;
    }

    public Target target() {
        if (dataQuality == DataQuality.ERROR) return Target.DIAGNOSTICS;
        if (security == SecurityLevel.ACTION) return Target.SECURITY;
        if (performance == HealthLevel.DEGRADED || performance == HealthLevel.CRITICAL) {
            return performanceTarget();
        }
        if (security == SecurityLevel.REVIEW || security == SecurityLevel.PASS_WITH_GAPS) {
            return Target.SECURITY;
        }
        if (dataQuality == DataQuality.STALE || dataQuality == DataQuality.ERROR
                || dataQuality == DataQuality.PARTIAL) return Target.DIAGNOSTICS;
        if (performance == HealthLevel.WATCH) return performanceTarget();
        return Target.NONE;
    }

    private Target performanceTarget() {
        for (String reason : reasons) {
            String r = reason.toLowerCase(Locale.ROOT);
            if (reason.equals("CPU temperature unavailable")) continue;
            if (r.startsWith("storage")) return Target.STORAGE;
            if (r.startsWith("memory") || r.startsWith("swap")) return Target.MEMORY;
            if (r.startsWith("package")) return Target.SENSORS;
            if (r.startsWith("cpu")) return Target.CPU;
        }
        return Target.CPU;
    }

    public String action() {
        return switch (target()) {
            case SECURITY -> security == SecurityLevel.PASS_WITH_GAPS
                    ? "Review security gaps (F9)" : "Open Security (F9)";
            case CPU -> "Open CPU (F2)";
            case MEMORY -> "Open Memory (F3)";
            case STORAGE -> "Open Storage (F4)";
            case SENSORS -> "Open Sensors (F6)";
            case DIAGNOSTICS -> "Open Diagnostics (F10)";
            case NONE -> "";
        };
    }

    public String nextStep() {
        return switch (target()) {
            case SECURITY -> security == SecurityLevel.ACTION
                    ? "Next: open Security, review the failing check, apply the fix in the OS, then Recheck."
                    : security == SecurityLevel.PASS_WITH_GAPS
                    ? "Next: check which gaps apply to this machine, enable missing protections if needed, then Recheck."
                    : "Next: open Security and review the warning, then Recheck.";
            case CPU -> "Next: identify the busiest workload on CPU, then recheck after closing it.";
            case MEMORY -> "Next: check the top memory consumers and close unneeded apps if pressure persists.";
            case STORAGE -> "Next: check large consumers or archives on the root filesystem, then recheck free space.";
            case SENSORS -> "Next: check dust/airflow and sustained load, then recheck temperatures.";
            case DIAGNOSTICS -> "Next: open Diagnostics and read the collector warning.";
            case NONE -> "";
        };
    }

    public String shortReason() {
        if (reasons.isEmpty()) {
            return "All available signals are within range.";
        }
        Target t = target();
        for (String reason : reasons) {
            String r = reason.toLowerCase(Locale.ROOT);
            boolean match = switch (t) {
                case SECURITY -> reason.startsWith("Security");
                case MEMORY -> r.startsWith("memory") || r.startsWith("swap");
                case STORAGE -> r.startsWith("storage");
                case SENSORS -> r.startsWith("package");
                case DIAGNOSTICS -> reason.startsWith("Data:");
                case CPU -> r.startsWith("cpu") && !reason.equals("CPU temperature unavailable");
                case NONE -> false;
            };
            if (match) return reason;
        }
        return reasons.get(0);
    }

    public String cssFor(SecurityLevel level) {
        return switch (level) {
            case PASS -> "verdict-pass";
            case PASS_WITH_GAPS -> "verdict-warn";
            case REVIEW -> "verdict-warn";
            case ACTION -> "verdict-fail";
            case UNKNOWN -> "verdict-unknown";
        };
    }
}
