package org.jutils.center.ui.live;

import org.jutils.center.core.SystemSnapshot;

/** Visual model updated from real snapshots; it generates no data. */
public final class LiveTelemetry {

    private double[] cores = new double[8];
    private double cpu;
    private double memory;
    private double disk;
    private double networkMbps;
    private double temperature;
    private double health;
    private int logicalCores;
    private String uptime = "—";
    private long tick;

    public void update(SystemSnapshot snapshot) {
        cpu = snapshot.cpuLoad();
        memory = snapshot.memoryPercent();
        disk = snapshot.diskUsedPercent();
        networkMbps = snapshot.networkRxMbps();
        temperature = snapshot.temperatureC();
        health = snapshot.health();
        logicalCores = Math.max(1, snapshot.logicalCores());
        uptime = snapshot.uptime();
        double[] actual = snapshot.cpuCores();
        if (actual.length > 0) {
            cores = actual;
        } else {
            java.util.Arrays.fill(cores, -1);
        }
        tick++;
    }

    public double cpu() {
        return cpu;
    }

    public double memory() {
        return memory;
    }

    public double disk() {
        return disk;
    }

    public double network() {
        return Math.min(100, networkMbps);
    }

    public double networkMbps() {
        return networkMbps;
    }

    public double temperature() {
        return temperature;
    }

    public double health() {
        return health;
    }

    public double core(int index) {
        return index >= 0 && index < cores.length ? cores[index] : 0;
    }

    public int coreCount() {
        return cores.length;
    }

    public int logicalCores() {
        return logicalCores;
    }

    public String uptime() {
        return uptime;
    }

    public long tick() {
        return tick;
    }
}
