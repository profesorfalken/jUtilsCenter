package org.jutils.center.core;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable snapshot of inventory and live metrics. */
public record SystemSnapshot(
        Instant capturedAt,
        String host,
        String os,
        String uptime,
        double cpuLoad,
        double[] cpuCores,
        double cpuMhz,
        int physicalCores,
        int logicalCores,
        String cpuModel,
        String cpuVendor,
        String cpuSocket,
        long l2CacheBytes,
        long l3CacheBytes,
        String governor,
        double[] cpuCoreFreqMhz,
        double[] cpuCoreTemps,
        double memoryUsedGb,
        double memoryTotalGb,
        double memoryAvailableGb,
        double memoryFreeGb,
        double memoryCachedGb,
        double memoryBuffersGb,
        double memoryPressureSome10,
        double memoryPressureFull10,
        double swapUsedGb,
        double swapTotalGb,
        double diskUsedPercent,
        double diskTotalGb,
        double diskFreeGb,
        String diskName,
        String diskModel,
        double diskTempC,
        double diskReadMbps,
        double diskWriteMbps,
        double diskReadIops,
        double diskWriteIops,
        double diskUtilPercent,
        double temperatureC,
        Integer fanRpm,
        List<SensorReading> sensorReadings,
        double networkRxMbps,
        double networkTxMbps,
        String networkInterface,
        String networkIp,
        long networkRxBytes,
        long networkTxBytes,
        long networkRxErrors,
        long networkTxErrors,
        long networkRxDrops,
        long networkTxDrops,
        String networkMac,
        String networkState,
        double networkSpeedMbps,
        int processes,
        int alerts,
        List<ProcessSample> topProcesses,
        List<ProcessSample> topMemoryProcesses,
        List<ProcessSample> allProcesses,
        List<MemoryModuleSample> memoryModules,
        SoftwareInfo software,
        List<SecurityCheck> securityChecks,
        Instant securityCheckedAt,
        Instant softwareCheckedAt,
        String collectorName,
        List<String> warnings,
        boolean loading,
        boolean failed,
        double batteryPercent,
        String batteryStatus,
        double batteryMinutes,
        List<FileSystemSample> fileSystems) {

    public SystemSnapshot {
        host = host == null ? "—" : host;
        os = os == null ? "—" : os;
        uptime = uptime == null ? "—" : uptime;
        cpuCores = cpuCores == null ? new double[0] : cpuCores.clone();
        cpuModel = cpuModel == null ? "" : cpuModel;
        cpuVendor = cpuVendor == null ? "" : cpuVendor;
        cpuSocket = cpuSocket == null ? "" : cpuSocket;
        governor = governor == null ? "" : governor;
        cpuCoreFreqMhz = cpuCoreFreqMhz == null ? new double[0] : cpuCoreFreqMhz.clone();
        cpuCoreTemps = cpuCoreTemps == null ? new double[0] : cpuCoreTemps.clone();
        diskName = diskName == null ? "" : diskName;
        diskModel = diskModel == null ? "" : diskModel;
        networkInterface = networkInterface == null ? "" : networkInterface;
        networkIp = networkIp == null ? "" : networkIp;
        networkMac = networkMac == null ? "" : networkMac;
        networkState = networkState == null ? "" : networkState;
        sensorReadings = sensorReadings == null ? List.of() : List.copyOf(sensorReadings);
        topProcesses = topProcesses == null ? List.of() : List.copyOf(topProcesses);
        topMemoryProcesses = topMemoryProcesses == null ? List.of() : List.copyOf(topMemoryProcesses);
        allProcesses = allProcesses == null ? List.of() : List.copyOf(allProcesses);
        memoryModules = memoryModules == null ? List.of() : List.copyOf(memoryModules);
        software = software == null ? SoftwareInfo.empty() : software;
        securityChecks = securityChecks == null ? List.of() : List.copyOf(securityChecks);
        collectorName = collectorName == null ? "" : collectorName;
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
        batteryStatus = batteryStatus == null ? "" : batteryStatus;
        fileSystems = fileSystems == null ? List.of() : List.copyOf(fileSystems);
    }

    @Override
    public double[] cpuCores() {
        return cpuCores.clone();
    }

    @Override
    public double[] cpuCoreFreqMhz() {
        return cpuCoreFreqMhz.clone();
    }

    @Override
    public double[] cpuCoreTemps() {
        return cpuCoreTemps.clone();
    }

    public double swapPercent() {
        return swapTotalGb <= 0 || swapUsedGb < 0 ? -1 : 100.0 * swapUsedGb / swapTotalGb;
    }

    public double memoryPercent() {
        if (memoryTotalGb <= 0 || memoryAvailableGb < 0) {
            return -1;
        }
        return 100.0 * memoryUsedGb / memoryTotalGb;
    }

    public double health() {
        return HealthRules.evaluate(this).score();
    }

    public static SystemSnapshot collecting() {
        return builder().loading(true).host("collecting…").os("collecting…").uptime("—").build();
    }

    /** Copy that keeps the last good data, marked as failed. */
    public SystemSnapshot asFailed(String message) {
        String warning = message == null || message.isBlank() ? "collector error" : message;
        java.util.List<String> nextWarnings = new java.util.ArrayList<>(warnings);
        if (!nextWarnings.contains(warning)) {
            nextWarnings.add(warning);
        }
        return new SystemSnapshot(capturedAt, host, os, uptime, cpuLoad, cpuCores, cpuMhz,
                physicalCores, logicalCores, cpuModel, cpuVendor, cpuSocket, l2CacheBytes,
                l3CacheBytes, governor, cpuCoreFreqMhz, cpuCoreTemps, memoryUsedGb,
                memoryTotalGb, memoryAvailableGb, memoryFreeGb, memoryCachedGb,
                memoryBuffersGb, memoryPressureSome10, memoryPressureFull10,
                swapUsedGb, swapTotalGb, diskUsedPercent, diskTotalGb, diskFreeGb,
                diskName, diskModel, diskTempC, diskReadMbps, diskWriteMbps,
                diskReadIops, diskWriteIops, diskUtilPercent, temperatureC, fanRpm,
                sensorReadings, networkRxMbps, networkTxMbps, networkInterface, networkIp,
                networkRxBytes, networkTxBytes, networkRxErrors, networkTxErrors,
                networkRxDrops, networkTxDrops, networkMac, networkState,
                networkSpeedMbps, processes, alerts, topProcesses, topMemoryProcesses,
                allProcesses, memoryModules, software, securityChecks,
                securityCheckedAt, softwareCheckedAt, collectorName,
                nextWarnings, loading, true, batteryPercent, batteryStatus, batteryMinutes, fileSystems);
    }

    public static SystemSnapshot failed(String message) {
        return builder().failed(true).warnings(List.of(message == null ? "collector error" : message)).build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public record ProcessSample(int pid, String name, double cpuPercent, double memoryMb,
                                String user, String command, String state, int threads) {
    }

    public record MemoryModuleSample(String slot, double sizeGb, Integer speedMhz,
                                     String type, String manufacturer, String partNumber) {
    }

    public record SensorReading(String chip, String name, String kind, double value, String unit) {
    }

    public record FileSystemSample(String mountPoint, String device, double totalGb,
                                   double freeGb, double usedPercent) {
        public FileSystemSample {
            mountPoint = mountPoint == null ? "" : mountPoint;
            device = device == null ? "" : device;
        }
    }

    public record SoftwareInfo(String family, String version, String build, String kernel, String arch,
                               String packageManager, int packageCount, int pendingUpdates,
                               String javaVersion, String javaVendor, String javaHome) {
        public SoftwareInfo {
            family = family == null ? "" : family;
            version = version == null ? "" : version;
            build = build == null ? "" : build;
            kernel = kernel == null ? "" : kernel;
            arch = arch == null ? "" : arch;
            packageManager = packageManager == null ? "" : packageManager;
            javaVersion = javaVersion == null ? "" : javaVersion;
            javaVendor = javaVendor == null ? "" : javaVendor;
            javaHome = javaHome == null ? "" : javaHome;
        }

        public static SoftwareInfo empty() {
            return new SoftwareInfo("", "", "", "", "", "", -1, -1,
                    "", "", "");
        }
    }

    public record SecurityCheck(String name, String status, String detail) {
        public SecurityCheck {
            name = name == null ? "" : name;
            status = status == null ? "UNKNOWN" : status;
            detail = detail == null ? "" : detail;
        }
    }

    public static final class Builder {
        private Instant capturedAt = Instant.now();
        private String host = "—";
        private String os = "—";
        private String uptime = "—";
        private double cpuLoad;
        private double[] cpuCores = new double[0];
        private double cpuMhz;
        private int physicalCores;
        private int logicalCores;
        private String cpuModel = "";
        private String cpuVendor = "";
        private String cpuSocket = "";
        private long l2CacheBytes;
        private long l3CacheBytes;
        private String governor = "";
        private double[] cpuCoreFreqMhz = new double[0];
        private double[] cpuCoreTemps = new double[0];
        private double memoryUsedGb;
        private double memoryTotalGb;
        private double memoryAvailableGb;
        private double memoryFreeGb;
        private double memoryCachedGb;
        private double memoryBuffersGb;
        private double memoryPressureSome10;
        private double memoryPressureFull10;
        private double swapUsedGb;
        private double swapTotalGb;
        private double diskUsedPercent;
        private double diskTotalGb;
        private double diskFreeGb;
        private String diskName = "";
        private String diskModel = "";
        private double diskTempC;
        private double diskReadMbps = -1;
        private double diskWriteMbps = -1;
        private double diskReadIops = -1;
        private double diskWriteIops = -1;
        private double diskUtilPercent = -1;
        private double temperatureC;
        private Integer fanRpm;
        private List<SensorReading> sensorReadings = List.of();
        private double networkRxMbps;
        private double networkTxMbps;
        private String networkInterface = "";
        private String networkIp = "";
        private long networkRxBytes = -1;
        private long networkTxBytes = -1;
        private long networkRxErrors = -1;
        private long networkTxErrors = -1;
        private long networkRxDrops = -1;
        private long networkTxDrops = -1;
        private String networkMac = "";
        private String networkState = "";
        private double networkSpeedMbps = -1;
        private int processes;
        private int alerts;
        private List<ProcessSample> topProcesses = List.of();
        private List<ProcessSample> topMemoryProcesses = List.of();
        private List<ProcessSample> allProcesses = List.of();
        private List<MemoryModuleSample> memoryModules = List.of();
        private SoftwareInfo software = SoftwareInfo.empty();
        private List<SecurityCheck> securityChecks = List.of();
        private Instant securityCheckedAt;
        private Instant softwareCheckedAt;
        private String collectorName = "";
        private List<String> warnings = new ArrayList<>();
        private boolean loading;
        private boolean failed;
        private double batteryPercent = -1;
        private String batteryStatus = "";
        private double batteryMinutes = -1;
        private List<FileSystemSample> fileSystems = List.of();

        public Builder capturedAt(Instant value) { capturedAt = value; return this; }
        public Builder host(String value) { host = value; return this; }
        public Builder os(String value) { os = value; return this; }
        public Builder uptime(String value) { uptime = value; return this; }
        public Builder cpuLoad(double value) { cpuLoad = value; return this; }
        public Builder cpuCores(double[] value) { cpuCores = value; return this; }
        public Builder cpuMhz(double value) { cpuMhz = value; return this; }
        public Builder physicalCores(int value) { physicalCores = value; return this; }
        public Builder logicalCores(int value) { logicalCores = value; return this; }
        public Builder cpuModel(String value) { cpuModel = value; return this; }
        public Builder cpuVendor(String value) { cpuVendor = value; return this; }
        public Builder cpuSocket(String value) { cpuSocket = value; return this; }
        public Builder l2CacheBytes(long value) { l2CacheBytes = value; return this; }
        public Builder l3CacheBytes(long value) { l3CacheBytes = value; return this; }
        public Builder governor(String value) { governor = value; return this; }
        public Builder cpuCoreFreqMhz(double[] value) { cpuCoreFreqMhz = value; return this; }
        public Builder cpuCoreTemps(double[] value) { cpuCoreTemps = value; return this; }
        public Builder memoryUsedGb(double value) { memoryUsedGb = value; return this; }
        public Builder memoryTotalGb(double value) { memoryTotalGb = value; return this; }
        public Builder memoryAvailableGb(double value) { memoryAvailableGb = value; return this; }
        public Builder memoryFreeGb(double value) { memoryFreeGb = value; return this; }
        public Builder memoryCachedGb(double value) { memoryCachedGb = value; return this; }
        public Builder memoryBuffersGb(double value) { memoryBuffersGb = value; return this; }
        public Builder memoryPressureSome10(double value) { memoryPressureSome10 = value; return this; }
        public Builder memoryPressureFull10(double value) { memoryPressureFull10 = value; return this; }
        public Builder swapUsedGb(double value) { swapUsedGb = value; return this; }
        public Builder swapTotalGb(double value) { swapTotalGb = value; return this; }
        public Builder diskUsedPercent(double value) { diskUsedPercent = value; return this; }
        public Builder diskTotalGb(double value) { diskTotalGb = value; return this; }
        public Builder diskFreeGb(double value) { diskFreeGb = value; return this; }
        public Builder diskName(String value) { diskName = value; return this; }
        public Builder diskModel(String value) { diskModel = value; return this; }
        public Builder diskTempC(double value) { diskTempC = value; return this; }
        public Builder diskReadMbps(double value) { diskReadMbps = value; return this; }
        public Builder diskWriteMbps(double value) { diskWriteMbps = value; return this; }
        public Builder diskReadIops(double value) { diskReadIops = value; return this; }
        public Builder diskWriteIops(double value) { diskWriteIops = value; return this; }
        public Builder diskUtilPercent(double value) { diskUtilPercent = value; return this; }
        public Builder temperatureC(double value) { temperatureC = value; return this; }
        public Builder fanRpm(Integer value) { fanRpm = value; return this; }
        public Builder sensorReadings(List<SensorReading> value) { sensorReadings = value == null ? List.of() : value; return this; }
        public Builder networkRxMbps(double value) { networkRxMbps = value; return this; }
        public Builder networkTxMbps(double value) { networkTxMbps = value; return this; }
        public Builder networkInterface(String value) { networkInterface = value; return this; }
        public Builder networkIp(String value) { networkIp = value; return this; }
        public Builder networkRxBytes(long value) { networkRxBytes = value; return this; }
        public Builder networkTxBytes(long value) { networkTxBytes = value; return this; }
        public Builder networkRxErrors(long value) { networkRxErrors = value; return this; }
        public Builder networkTxErrors(long value) { networkTxErrors = value; return this; }
        public Builder networkRxDrops(long value) { networkRxDrops = value; return this; }
        public Builder networkTxDrops(long value) { networkTxDrops = value; return this; }
        public Builder networkMac(String value) { networkMac = value; return this; }
        public Builder networkState(String value) { networkState = value; return this; }
        public Builder networkSpeedMbps(double value) { networkSpeedMbps = value; return this; }
        public Builder processes(int value) { processes = value; return this; }
        public Builder alerts(int value) { alerts = value; return this; }
        public Builder topProcesses(List<ProcessSample> value) { topProcesses = value == null ? List.of() : value; return this; }
        public Builder topMemoryProcesses(List<ProcessSample> value) { topMemoryProcesses = value == null ? List.of() : value; return this; }
        public Builder allProcesses(List<ProcessSample> value) { allProcesses = value == null ? List.of() : value; return this; }
        public Builder memoryModules(List<MemoryModuleSample> value) { memoryModules = value == null ? List.of() : value; return this; }
        public Builder software(SoftwareInfo value) { software = value == null ? SoftwareInfo.empty() : value; return this; }
        public Builder securityChecks(List<SecurityCheck> value) { securityChecks = value == null ? List.of() : value; return this; }
        public Builder securityCheckedAt(Instant value) { securityCheckedAt = value; return this; }
        public Builder softwareCheckedAt(Instant value) { softwareCheckedAt = value; return this; }
        public Builder collectorName(String value) { collectorName = value == null ? "" : value; return this; }
        public Builder warnings(List<String> value) { warnings = value == null ? new ArrayList<>() : new ArrayList<>(value); return this; }
        public Builder addWarning(String value) { if (value != null) warnings.add(value); return this; }
        public Builder loading(boolean value) { loading = value; return this; }
        public Builder failed(boolean value) { failed = value; return this; }
        public Builder batteryPercent(double value) { batteryPercent = value; return this; }
        public Builder batteryStatus(String value) { batteryStatus = value == null ? "" : value; return this; }
        public Builder batteryMinutes(double value) { batteryMinutes = value; return this; }
        public Builder fileSystems(List<FileSystemSample> value) { fileSystems = value == null ? List.of() : value; return this; }

        public SystemSnapshot build() {
            return new SystemSnapshot(capturedAt, host, os, uptime, cpuLoad, cpuCores, cpuMhz,
                    physicalCores, logicalCores, cpuModel, cpuVendor, cpuSocket, l2CacheBytes,
                    l3CacheBytes, governor, cpuCoreFreqMhz, cpuCoreTemps, memoryUsedGb,
                    memoryTotalGb, memoryAvailableGb, memoryFreeGb, memoryCachedGb,
                    memoryBuffersGb, memoryPressureSome10, memoryPressureFull10,
                    swapUsedGb, swapTotalGb, diskUsedPercent, diskTotalGb, diskFreeGb,
                    diskName, diskModel, diskTempC, diskReadMbps, diskWriteMbps,
                    diskReadIops, diskWriteIops, diskUtilPercent, temperatureC, fanRpm,
                    sensorReadings, networkRxMbps, networkTxMbps, networkInterface, networkIp,
                    networkRxBytes, networkTxBytes, networkRxErrors, networkTxErrors,
                    networkRxDrops, networkTxDrops, networkMac, networkState,
                    networkSpeedMbps, processes, alerts, topProcesses, topMemoryProcesses,
                    allProcesses, memoryModules, software, securityChecks,
                    securityCheckedAt, softwareCheckedAt, collectorName,
                    warnings, loading, failed, batteryPercent, batteryStatus, batteryMinutes, fileSystems);
        }
    }
}
