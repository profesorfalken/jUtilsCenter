package org.jutils.center.core;

/** Single threshold table shared by health, CPU and canvas. */
public final class HealthThresholds {
    public static final double CPU_WATCH = 70;
    public static final double CPU_DEGRADED = 85;
    public static final double CPU_CRITICAL = 95;
    public static final double MEMORY_WATCH = 80;
    public static final double MEMORY_DEGRADED = 90;
    public static final double MEMORY_CRITICAL = 95;
    public static final double DISK_WATCH = 80;
    public static final double DISK_DEGRADED = 90;
    public static final double DISK_CRITICAL = 95;
    public static final double TEMP_WATCH = 75;
    public static final double TEMP_DEGRADED = 85;
    public static final double TEMP_CRITICAL = 95;
    public static final double PRESSURE_SOME_WATCH = 20;
    public static final double PRESSURE_SOME_DEGRADED = 40;
    public static final double PRESSURE_FULL_CRITICAL = 50;
    public static final double SWAP_WATCH = 80;

    private HealthThresholds() {
    }
}
