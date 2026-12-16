package org.jutils.center.core;

import java.time.Instant;

/** Mock data for demos and tests; real mode does not use it. */
public final class MockCollector implements Collector {

    @Override
    public SystemSnapshot collect() {
        return SystemSnapshot.builder()
                .capturedAt(Instant.now())
                .host("demo-workstation")
                .os("Linux 7.2.15")
                .uptime("3d 04h 12m")
                .cpuLoad(23)
                .cpuCores(new double[]{18, 26, 21, 30, 19, 25, 22, 27})
                .cpuCoreFreqMhz(new double[]{1900, 1900, 1900, 1900, 1900, 1900, 1900, 1900})
                .cpuCoreTemps(new double[]{46, 47, 48, 49, 50, 51, 50, 52})
                .cpuMhz(1900)
                .physicalCores(4)
                .logicalCores(8)
                .cpuModel("Demo CPU")
                .cpuVendor("Demo")
                .cpuSocket("Demo socket")
                .l2CacheBytes(1_048_576)
                .l3CacheBytes(8_388_608)
                .governor("powersave")
                .cpuCoreFreqMhz(new double[]{1900, 1900, 1900, 1900, 1900, 1900, 1900, 1900})
                .cpuCoreTemps(new double[]{48, 48, 48, 48, 48, 48, 48, 48})
                .memoryUsedGb(12.4)
                .memoryTotalGb(31.2)
                .memoryAvailableGb(18.8)
                .memoryFreeGb(4.2)
                .memoryCachedGb(12.0)
                .memoryBuffersGb(0.2)
                .memoryPressureSome10(1.5)
                .memoryPressureFull10(0.2)
                .swapUsedGb(0)
                .swapTotalGb(8)
                .diskUsedPercent(47)
                .diskTotalGb(512)
                .diskFreeGb(271)
                .diskName("nvme0n1")
                .diskModel("Demo NVMe")
                .diskTempC(40)
                .diskReadMbps(312.4)
                .diskWriteMbps(96.8)
                .diskReadIops(1840)
                .diskWriteIops(412)
                .diskUtilPercent(18)
                .temperatureC(48)
                .fanRpm(1200)
                .sensorReadings(java.util.List.of(
                        new SystemSnapshot.SensorReading("Demo CPU", "Package", "TEMPERATURE", 48, "°C"),
                        new SystemSnapshot.SensorReading("Demo CPU", "Core 0", "TEMPERATURE", 46, "°C"),
                        new SystemSnapshot.SensorReading("Demo CPU", "Core 1", "TEMPERATURE", 47, "°C"),
                        new SystemSnapshot.SensorReading("Demo CPU", "Core 2", "TEMPERATURE", 48, "°C"),
                        new SystemSnapshot.SensorReading("Demo CPU", "Core 3", "TEMPERATURE", 49, "°C"),
                        new SystemSnapshot.SensorReading("Demo CPU", "Core 4", "TEMPERATURE", 50, "°C"),
                        new SystemSnapshot.SensorReading("Demo CPU", "Core 5", "TEMPERATURE", 51, "°C"),
                        new SystemSnapshot.SensorReading("Demo CPU", "Core 6", "TEMPERATURE", 50, "°C"),
                        new SystemSnapshot.SensorReading("Demo CPU", "Core 7", "TEMPERATURE", 52, "°C"),
                        new SystemSnapshot.SensorReading("Demo CPU", "CPU Fan", "FAN", 1200, "rpm"),
                        new SystemSnapshot.SensorReading("Demo NVMe", "Composite", "TEMPERATURE", 40, "°C"),
                        new SystemSnapshot.SensorReading("Demo GPU", "GPU Core", "TEMPERATURE", 52, "°C"),
                        new SystemSnapshot.SensorReading("Demo Mobo", "System", "TEMPERATURE", 35, "°C"),
                        new SystemSnapshot.SensorReading("Demo CPU", "VCore", "VOLTAGE", 1.02, "V")))
                .networkRxMbps(12)
                .networkTxMbps(4)
                .networkInterface("wlo1")
                .networkIp("192.0.2.10")
                .networkRxBytes(428_000_000_000L)
                .networkTxBytes(38_000_000_000L)
                .networkRxErrors(2)
                .networkTxErrors(0)
                .networkRxDrops(14)
                .networkTxDrops(1)
                .networkMac("02:00:00:00:00:01")
                .networkState("UP")
                .networkSpeedMbps(866)
                .processes(5)
                .alerts(0)
                .topProcesses(java.util.List.of(
                        new SystemSnapshot.ProcessSample(1, "demo", 24, 512, "demo",
                                "/usr/bin/demo --mock", "SLEEPING", 4),
                        new SystemSnapshot.ProcessSample(2, "java", 12, 1024, "demo",
                                "java -jar demo.jar", "SLEEPING", 42)))
                .topMemoryProcesses(java.util.List.of(
                        new SystemSnapshot.ProcessSample(2, "java", 12, 1024, "demo",
                                "java -jar demo.jar", "SLEEPING", 42),
                        new SystemSnapshot.ProcessSample(1, "demo", 24, 512, "demo",
                                "/usr/bin/demo --mock", "SLEEPING", 4)))
                .allProcesses(java.util.List.of(
                        new SystemSnapshot.ProcessSample(1, "demo", 24, 512, "demo",
                                "/usr/bin/demo --mock", "SLEEPING", 4),
                        new SystemSnapshot.ProcessSample(2, "java", 12, 1024, "demo",
                                "java -jar demo.jar", "SLEEPING", 42),
                        new SystemSnapshot.ProcessSample(3, "quickshell", 4, 180, "demo",
                                "quickshell", "SLEEPING", 8),
                        new SystemSnapshot.ProcessSample(4, "pipewire", 2, 96, "demo",
                                "/usr/bin/pipewire", "SLEEPING", 6),
                        new SystemSnapshot.ProcessSample(5, "systemd", 0.2, 24, "root",
                                "/sbin/init", "SLEEPING", 1)))
                .memoryModules(java.util.List.of(
                        new SystemSnapshot.MemoryModuleSample("DIMM 0", 16, 3200, "DDR4", "Demo", "DEMO-16G"),
                        new SystemSnapshot.MemoryModuleSample("DIMM 1", 16, 3200, "DDR4", "Demo", "DEMO-16G")))
                .software(new SystemSnapshot.SoftwareInfo("Linux", "7.2.15", "demo", "7.2.15", "amd64",
                        "pacman", 1200, 0, "27.0.1", "Temurin", "/opt/java"))
                .securityChecks(java.util.List.of(
                        new SystemSnapshot.SecurityCheck("Secure Boot", "PASS", "enabled"),
                        new SystemSnapshot.SecurityCheck("TPM", "N/A", "not present in demo"),
                        new SystemSnapshot.SecurityCheck("Firewall", "PASS", "ufw active"),
                        new SystemSnapshot.SecurityCheck("SSH daemon", "PASS", "no listener on port 22"),
                        new SystemSnapshot.SecurityCheck("AppArmor", "PASS", "enabled"),
                        new SystemSnapshot.SecurityCheck("SELinux", "PASS", "enforcing"),
                        new SystemSnapshot.SecurityCheck("Disk encryption", "PASS", "root is on a crypt device"),
                        new SystemSnapshot.SecurityCheck("ASLR", "PASS", "full randomization"),
                        new SystemSnapshot.SecurityCheck("Pending updates", "PASS", "no updates reported")))
                .securityCheckedAt(Instant.now())
                .softwareCheckedAt(Instant.now())
                .collectorName("MockCollector")
                .warnings(java.util.List.of())
                .batteryPercent(87)
                .batteryStatus("DISCHARGING")
                .batteryMinutes(210)
                .fileSystems(java.util.List.of(
                        new SystemSnapshot.FileSystemSample("/", "/dev/nvme0n1p2", 512, 271, 47),
                        new SystemSnapshot.FileSystemSample("/home", "/dev/nvme0n1p3", 1024, 640, 37.5)))
                .build();
    }
}
