package org.jutils.center.core;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.Executors;
import java.util.function.Supplier;


import com.profesorfalken.jsensors.JSensors;
import com.profesorfalken.jsensors.model.components.Component;
import com.profesorfalken.jsensors.model.components.Components;
import com.profesorfalken.jsensors.model.components.Cpu;
import com.profesorfalken.jsensors.model.components.Disk;
import com.profesorfalken.jsensors.model.sensors.Fan;
import com.profesorfalken.jsensors.model.sensors.Load;
import com.profesorfalken.jsensors.model.sensors.Temperature;

import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.GlobalMemory;
import oshi.hardware.HWDiskStore;
import oshi.hardware.HardwareAbstractionLayer;
import oshi.hardware.NetworkIF;
import oshi.hardware.PowerSource;
import oshi.hardware.PhysicalMemory;
import oshi.hardware.VirtualMemory;
import oshi.software.os.FileSystem;
import oshi.software.os.OSFileStore;
import oshi.software.os.OSProcess;
import oshi.software.os.OperatingSystem;
import org.jutils.center.core.software.PackageProbe;
import org.jutils.center.core.inventory.JHardwareFacts;
import org.jutils.jprocesses.JProcesses;
import org.jutils.jprocesses.model.ProcessInfo;

/** Cross-platform OSHI-based collector; Linux extras only when available. */
public final class OshiCollector implements Collector, AutoCloseable {

    private static final long GIB = 1024L * 1024L * 1024L;
    private static final long INVENTORY_TTL_MS = 60_000;
    private static final long PROCESS_TTL_MS = 5_000;
    private static final long SENSOR_TTL_MS = 5_000;
    private static final Pattern CORE_NAME =
            Pattern.compile(".*core\\s*#?\\s*(\\d+).*", Pattern.CASE_INSENSITIVE);

    private final boolean linux = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux");
    private final JHardwareLiveMetrics jHardwareLive = JHardwareLiveMetrics.create();
    private final SystemInfo systemInfo = new SystemInfo();
    private final HardwareAbstractionLayer hal = systemInfo.getHardware();
    private final OperatingSystem os = systemInfo.getOperatingSystem();
    private final CentralProcessor processor = hal.getProcessor();
    private final GlobalMemory memory = hal.getMemory();

    private long[] previousCpuTicks;
    private long[][] previousCoreTicks;
    private boolean warmedUp;

    private Inventory inventory;
    private long inventoryAt;

    private long previousNetAt;
    private long previousNetRx = -1;
    private long previousNetTx = -1;
    private String previousNetName = "";

    private String previousDiskName = "";
    private long previousDiskAt;
    private long previousReadBytes = -1;
    private long previousWriteBytes = -1;
    private long previousReads = -1;
    private long previousWrites = -1;
    private long previousTransferTime = -1;

    private ProcessCache processCache;
    private volatile SystemSnapshot.SoftwareInfo softwareCache;
    private volatile long softwareAt;
    private volatile List<SystemSnapshot.SecurityCheck> securityCache;
    private volatile long securityAt;
    private SensorData sensorCache;
    private long sensorAt;
    private String physicalVolumeCache = "";
    private String physicalNameCache = "";
    private long physicalCacheAt;
    private List<String> inventoryWarnings = List.of();
    private List<String> sensorWarnings = List.of();
    private List<String> processWarnings = List.of();
    private volatile List<String> softwareWarnings = List.of();
    private volatile List<String> securityWarnings = List.of();
    private static final long PROBE_TIMEOUT_MS = 15_000;
    private static final long PROBE_BACKOFF_MS = 30_000;
    private final Object softwareLock = new Object();
    private final Object securityLock = new Object();
    private volatile ExecutorService softwarePool = newProbePool("jutils-software-probe");
    private volatile ExecutorService securityPool = newProbePool("jutils-security-probe");
    private volatile ExecutorService sectionPool = newSectionPool();
    private final Object poolSwapLock = new Object();
    private final Object sectionLock = new Object();
    private final java.util.concurrent.atomic.AtomicInteger inventoryGeneration = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger sensorsGeneration = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger cpuGeneration = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger diskGeneration = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger networkGeneration = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger processesGeneration = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger memoryGeneration = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger batteryGeneration = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger filesystemsGeneration = new java.util.concurrent.atomic.AtomicInteger();
    private final java.util.concurrent.atomic.AtomicInteger liveGeneration = new java.util.concurrent.atomic.AtomicInteger();
    private final ThreadLocal<java.util.concurrent.atomic.AtomicInteger> sectionGenerationRef = new ThreadLocal<>();
    private final ThreadLocal<Integer> sectionGenerationValue = new ThreadLocal<>();

    private static ExecutorService newSectionPool() {
        return Executors.newFixedThreadPool(4, r -> {
            Thread thread = new Thread(r, "jutils-section");
            thread.setDaemon(true);
            return thread;
        });
    }

    private boolean sectionCurrent() {
        java.util.concurrent.atomic.AtomicInteger ref = sectionGenerationRef.get();
        Integer value = sectionGenerationValue.get();
        return ref == null || value == null || ref.get() == value;
    }
    private final ScheduledExecutorService probeTimeout = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "jutils-probe-timeout");
        thread.setDaemon(true);
        return thread;
    });
    private volatile boolean softwareRefreshing;
    private volatile boolean securityRefreshing;
    private final AtomicInteger softwareGeneration = new AtomicInteger();
    private final AtomicInteger securityGeneration = new AtomicInteger();
    private static ExecutorService newProbePool(String name) {
        return Executors.newFixedThreadPool(2, r -> {
            Thread thread = new Thread(r, name);
            thread.setDaemon(true);
            return thread;
        });
    }

    private volatile long softwareNextAttemptAt;
    private volatile long securityNextAttemptAt;
    private Map<Integer, OSProcess> previousProcesses = Map.of();
    private long previousProcessAt;

    private volatile boolean closed;

    public OshiCollector() {
    }

    @Override
    public void onResume() {
        synchronized (sectionLock) {
            cpuGeneration.incrementAndGet();
            diskGeneration.incrementAndGet();
            networkGeneration.incrementAndGet();
            processesGeneration.incrementAndGet();
            sensorsGeneration.incrementAndGet();
            inventoryGeneration.incrementAndGet();
            warmedUp = false;
            previousCpuTicks = null;
            previousCoreTicks = null;
            previousNetAt = 0;
            previousNetRx = -1;
            previousNetTx = -1;
            previousNetName = "";
            previousDiskName = "";
            previousDiskAt = 0;
            previousReadBytes = -1;
            previousWriteBytes = -1;
            previousReads = -1;
            previousWrites = -1;
            previousTransferTime = -1;
            previousProcesses = Map.of();
            previousProcessAt = 0;
            processCache = null;
            sensorCache = null;
            processWarnings = List.of();
            sensorWarnings = List.of();
        }
        // A native call that ignores cancellation can pin a section-pool slot
        // forever; recreating the pools on resume prevents permanent degradation.
        resetPools();
    }

    @Override
    public void resetPools() {
        synchronized (poolSwapLock) {
            resetPoolsLocked();
        }
    }

    private void resetPoolsLocked() {
        synchronized (sectionLock) {
            inventoryGeneration.incrementAndGet();
            sensorsGeneration.incrementAndGet();
            cpuGeneration.incrementAndGet();
            memoryGeneration.incrementAndGet();
            diskGeneration.incrementAndGet();
            networkGeneration.incrementAndGet();
            processesGeneration.incrementAndGet();
            batteryGeneration.incrementAndGet();
            filesystemsGeneration.incrementAndGet();
            liveGeneration.incrementAndGet();
        }
        jHardwareLive.reset();
        ExecutorService oldSection = sectionPool;
        if (!closed) sectionPool = newSectionPool();
        oldSection.shutdownNow();
        synchronized (softwareLock) {
            softwareGeneration.incrementAndGet();
            softwareRefreshing = false;
            softwareNextAttemptAt = 0;
        }
        ExecutorService oldSoftware = softwarePool;
        if (!closed) softwarePool = newProbePool("jutils-software-probe");
        oldSoftware.shutdownNow();
        synchronized (securityLock) {
            securityGeneration.incrementAndGet();
            securityRefreshing = false;
            securityNextAttemptAt = 0;
        }
        ExecutorService oldSecurity = securityPool;
        if (!closed) securityPool = newProbePool("jutils-security-probe");
        oldSecurity.shutdownNow();
    }

    @Override
    public void invalidateProbes() {
        synchronized (securityLock) {
            securityGeneration.incrementAndGet();
            securityCache = null;
            securityAt = 0;
            securityNextAttemptAt = 0;
            securityRefreshing = false;
            securityWarnings = List.of();
        }
        synchronized (softwareLock) {
            softwareGeneration.incrementAndGet();
            softwareCache = null;
            softwareAt = 0;
            softwareNextAttemptAt = 0;
            softwareRefreshing = false;
            softwareWarnings = List.of();
        }
    }

    private <T> T section(String name, long timeoutMs, Supplier<T> task, T fallback,
                          List<String> warnings,
                          java.util.concurrent.atomic.AtomicInteger generationRef) {
        if (closed) return fallback;
        int generation;
        synchronized (sectionLock) {
            generation = generationRef.incrementAndGet();
        }
        Future<T> future;
        ExecutorService pool = sectionPool;
        try {
            future = pool.submit(() -> {
                sectionGenerationRef.set(generationRef);
                sectionGenerationValue.set(generation);
                try {
                    return task.get();
                } finally {
                    sectionGenerationRef.remove();
                    sectionGenerationValue.remove();
                }
            });
        } catch (RuntimeException e) {
            synchronized (warnings) {
                warnings.add(name + ": " + shortError(e));
            }
            return fallback;
        }
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            synchronized (sectionLock) {
                generationRef.incrementAndGet();
            }
            future.cancel(true);
            synchronized (warnings) {
                warnings.add(name + " timed out");
            }
            return fallback;
        } catch (java.util.concurrent.ExecutionException e) {
            synchronized (sectionLock) {
                generationRef.incrementAndGet();
            }
            synchronized (warnings) {
                warnings.add(name + ": " + shortError(e.getCause() == null ? e : e.getCause()));
            }
            return fallback;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            synchronized (sectionLock) {
                generationRef.incrementAndGet();
            }
            future.cancel(true);
            synchronized (warnings) {
                warnings.add(name + " interrupted");
            }
            return fallback;
        }
    }

    private static void mergeWarnings(List<String> warnings, List<String> sectionWarnings) {
        synchronized (sectionWarnings) {
            warnings.addAll(sectionWarnings);
        }
    }

    private Inventory fallbackInventory() {
        return inventory != null ? inventory : new Inventory("—", "—", "", "", "", 0, 0, "",
                0, 0, -1, 0, 0, "", "", 0, "", "", "", 0, List.of());
    }

    @Override
    public SystemSnapshot collect() {
        if (closed) {
            throw new IllegalStateException("collector is closed");
        }
        Instant now = Instant.now();
        List<String> warnings = new ArrayList<>();
        List<String> inventoryWarnings = Collections.synchronizedList(new ArrayList<>());
        Inventory inv = section("inventory", 1_200,
                () -> inventory(now, inventoryWarnings), fallbackInventory(), inventoryWarnings,
                inventoryGeneration);
        mergeWarnings(warnings, inventoryWarnings);
        List<String> sensorWarningsNow = Collections.synchronizedList(new ArrayList<>());
        SensorData sensors = section("sensors", 1_000,
                () -> sensors(sensorWarningsNow),
                sensorCache != null ? sensorCache : new SensorData(0, 0, null, 0, new double[0], List.of()),
                sensorWarningsNow, sensorsGeneration);
        mergeWarnings(warnings, sensorWarningsNow);

        List<String> liveWarnings = Collections.synchronizedList(new ArrayList<>());
        JHardwareLiveMetrics.Reading live = jHardwareLive.available()
                ? section("live-metrics", 600, jHardwareLive::sample, null, liveWarnings, liveGeneration)
                : null;
        mergeWarnings(warnings, liveWarnings);
        List<String> cpuWarnings = Collections.synchronizedList(new ArrayList<>());
        CpuSample cpu = section("cpu", 900, () -> cpuSample(sensors, cpuWarnings, live),
                new CpuSample(-1, new double[0], new double[0], -1), cpuWarnings, cpuGeneration);
        mergeWarnings(warnings, cpuWarnings);
        List<String> memoryWarnings = Collections.synchronizedList(new ArrayList<>());
        MemorySample mem = section("memory", 500, () -> memorySample(memoryWarnings, live),
                new MemorySample(-1, -1, -1, -1, -1, -1, -1, -1, -1, -1, -1),
                memoryWarnings, memoryGeneration);
        mergeWarnings(warnings, memoryWarnings);
        List<String> diskWarnings = Collections.synchronizedList(new ArrayList<>());
        DiskSample disk = section("disk", 900, () -> diskSample(inv, sensors, now, diskWarnings),
                new DiskSample(-1, -1, -1, -1, -1, -1, -1, -1, inv.diskName(), inv.diskModel(), 0),
                diskWarnings, diskGeneration);
        mergeWarnings(warnings, diskWarnings);
        List<String> networkWarnings = Collections.synchronizedList(new ArrayList<>());
        NetworkSample net = section("network", 900, () -> networkSample(inv, now, networkWarnings),
                new NetworkSample(-1, -1, inv.netIface(), inv.netIp(), -1, -1, -1, -1, -1, -1,
                        inv.netMac(), "", -1),
                networkWarnings, networkGeneration);
        mergeWarnings(warnings, networkWarnings);
        List<String> processWarningsNow = Collections.synchronizedList(new ArrayList<>());
        ProcessSampleSet procs = section("processes", 1_100,
                () -> processes(now, processWarningsNow),
                processCache != null ? processCache.value() : new ProcessSampleSet(0, List.of(), List.of(), List.of()),
                processWarningsNow, processesGeneration);
        mergeWarnings(warnings, processWarningsNow);
        List<String> batteryWarnings = Collections.synchronizedList(new ArrayList<>());
        BatterySample battery = section("battery", 300, () -> batterySample(batteryWarnings),
                new BatterySample(-1, "", -1), batteryWarnings, batteryGeneration);
        mergeWarnings(warnings, batteryWarnings);
        List<String> fsWarnings = Collections.synchronizedList(new ArrayList<>());
        List<SystemSnapshot.FileSystemSample> fileSystems = section("filesystems", 400,
                () -> fileSystemsSample(fsWarnings), List.of(), fsWarnings, filesystemsGeneration);
        mergeWarnings(warnings, fsWarnings);
        SystemSnapshot.SoftwareInfo software = software(now, warnings);
        List<SystemSnapshot.SecurityCheck> security = security(now, warnings);

        double temp = sensors.cpuTemp() > 0 ? sensors.cpuTemp() : 0;
        int alerts = HealthRules.countAlerts(cpu.overall(), mem.percent(), disk.usedPercent(), temp,
                mem.pressureSome(), mem.swapTotalGb() > 0
                        ? mem.swapUsedGb() * 100.0 / mem.swapTotalGb() : 0);
        return SystemSnapshot.builder()
                .capturedAt(now)
                .host(inv.host())
                .os(inv.os())
                .uptime(uptime(os.getSystemUptime()))
                .cpuLoad(cpu.overall())
                .cpuCores(cpu.cores())
                .cpuMhz(cpu.mhz())
                .physicalCores(inv.physicalCores())
                .logicalCores(inv.logicalCores())
                .cpuModel(inv.cpuModel())
                .cpuVendor(inv.cpuVendor())
                .cpuSocket(inv.cpuSocket())
                .l2CacheBytes(inv.l2CacheBytes())
                .l3CacheBytes(inv.l3CacheBytes())
                .governor(inv.governor())
                .cpuCoreFreqMhz(cpu.coreFreqMhz())
                .cpuCoreTemps(sensors.coreTemps())
                .memoryUsedGb(mem.usedGb())
                .memoryTotalGb(mem.totalGb())
                .memoryAvailableGb(mem.availableGb())
                .memoryFreeGb(mem.freeGb())
                .memoryCachedGb(mem.cachedGb())
                .memoryBuffersGb(mem.buffersGb())
                .memoryPressureSome10(mem.pressureSome())
                .memoryPressureFull10(mem.pressureFull())
                .swapUsedGb(mem.swapUsedGb())
                .swapTotalGb(mem.swapTotalGb())
                .diskUsedPercent(disk.usedPercent())
                .diskTotalGb(disk.totalGb())
                .diskFreeGb(disk.freeGb())
                .diskName(disk.name())
                .diskModel(disk.model())
                .diskTempC(disk.tempC())
                .diskReadMbps(disk.readMbps())
                .diskWriteMbps(disk.writeMbps())
                .diskReadIops(disk.readIops())
                .diskWriteIops(disk.writeIops())
                .diskUtilPercent(disk.utilPercent())
                .temperatureC(temp)
                .fanRpm(sensors.fanRpm() == null ? null : sensors.fanRpm().intValue())
                .sensorReadings(sensors.readings())
                .networkRxMbps(net.rxMbps())
                .networkTxMbps(net.txMbps())
                .networkInterface(net.name())
                .networkIp(net.ip())
                .networkRxBytes(net.rxBytes())
                .networkTxBytes(net.txBytes())
                .networkRxErrors(net.rxErrors())
                .networkTxErrors(net.txErrors())
                .networkRxDrops(net.rxDrops())
                .networkTxDrops(net.txDrops())
                .networkMac(net.mac())
                .networkState(net.state())
                .networkSpeedMbps(net.speedMbps())
                .processes(procs.count())
                .alerts(alerts)
                .topProcesses(procs.top())
                .topMemoryProcesses(procs.topMemory())
                .allProcesses(procs.all())
                .memoryModules(inv.modules())
                .software(software)
                .securityChecks(security)
                .securityCheckedAt(securityAt > 0 ? Instant.ofEpochMilli(securityAt) : null)
                .softwareCheckedAt(softwareAt > 0 ? Instant.ofEpochMilli(softwareAt) : null)
                .collectorName("OSHI 6.9.3 + jHardware 1.4.0 + jProcesses 1.7.0 + jSensors 4.0.1")
                .warnings(dedupe(warnings))
                .loading(false)
                .batteryPercent(battery.percent())
                .batteryStatus(battery.status())
                .batteryMinutes(battery.minutes())
                .fileSystems(fileSystems)
                .build();
    }

    private static long[][] cloneTicks(long[][] ticks) {
        if (ticks == null) return new long[0][];
        long[][] copy = new long[ticks.length][];
        for (int i = 0; i < ticks.length; i++) {
            copy[i] = ticks[i] == null ? new long[0] : ticks[i].clone();
        }
        return copy;
    }

    static double averageMhz(long[] frequencies) {
        if (frequencies == null || frequencies.length == 0) {
            return -1;
        }
        double sum = 0;
        int count = 0;
        for (long frequency : frequencies) {
            if (frequency > 0) {
                sum += frequency / 1_000_000.0;
                count++;
            }
        }
        return count == 0 ? -1 : sum / count;
    }

    private CpuSample cpuSample(SensorData sensors, List<String> warnings, JHardwareLiveMetrics.Reading live) {
        if (live != null && live.cpu() != null && live.cpu().loadPercent() >= 0
                && live.cpu().coreLoadPercents().length > 0) {
            try {
                JHardwareLiveMetrics.Cpu reading = live.cpu();
                double[] cores = reading.coreLoadPercents();
                long[] frequencies = new long[0];
                try {
                    long[] current = processor.getCurrentFreq();
                    if (current != null) frequencies = current;
                } catch (RuntimeException | LinkageError e) {
                    warnings.add("OSHI CPU frequency: " + shortError(e));
                }
                double[] coreFreq = new double[cores.length];
                for (int i = 0; i < frequencies.length && i < coreFreq.length; i++) {
                    coreFreq[i] = frequencies[i] / 1_000_000.0;
                }
                double mhz = reading.mhz();
                if (mhz <= 0) mhz = averageMhz(frequencies);
                if (mhz <= 0) {
                    try {
                        mhz = processor.getMaxFreq() / 1_000_000.0;
                    } catch (RuntimeException | LinkageError e) {
                        warnings.add("OSHI CPU max frequency: " + shortError(e));
                    }
                }
                return new CpuSample(clamp(reading.loadPercent(), 0, 100), cores, coreFreq, mhz);
            } catch (RuntimeException | LinkageError e) {
                warnings.add("jHardware CPU: " + shortError(e));
            }
        }
        try {
            long[] ticks = processor.getSystemCpuLoadTicks();
            long[][] coreTicks = processor.getProcessorCpuLoadTicks();
            double overall;
            double[] cores = new double[coreTicks.length];
            if (!warmedUp) {
                // Use the pre-sleep ticks as the baseline; the existing code
                // discarded them and published a fake 0% first sample.
                long[] warmTicks = ticks.clone();
                long[][] warmCoreTicks = cloneTicks(coreTicks);
                try {
                    Thread.sleep(250);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                ticks = processor.getSystemCpuLoadTicks();
                coreTicks = processor.getProcessorCpuLoadTicks();
                overall = processor.getSystemCpuLoadBetweenTicks(warmTicks) * 100.0;
                cores = new double[coreTicks.length];
                double[] loads = processor.getProcessorCpuLoadBetweenTicks(warmCoreTicks);
                for (int i = 0; i < Math.min(loads.length, cores.length); i++) {
                    cores[i] = loads[i] * 100.0;
                }
                synchronized (sectionLock) {
                    if (sectionCurrent()) warmedUp = true;
                }
            } else {
                overall = previousCpuTicks == null ? -1
                        : processor.getSystemCpuLoadBetweenTicks(previousCpuTicks) * 100.0;
                if (previousCoreTicks != null && previousCoreTicks.length == coreTicks.length) {
                    double[] loads = processor.getProcessorCpuLoadBetweenTicks(previousCoreTicks);
                    for (int i = 0; i < Math.min(loads.length, cores.length); i++) {
                        cores[i] = loads[i] * 100.0;
                    }
                }
            }
            synchronized (sectionLock) {
                if (sectionCurrent()) {
                    previousCpuTicks = ticks.clone();
                    previousCoreTicks = cloneTicks(coreTicks);
                }
            }
            long[] frequencies = processor.getCurrentFreq();
            if (frequencies == null) {
                frequencies = new long[0];
            }
            double[] coreFreq = new double[cores.length];
            for (int i = 0; i < frequencies.length; i++) {
                if (i < coreFreq.length) {
                    coreFreq[i] = frequencies[i] / 1_000_000.0;
                }
            }
            double mhz = averageMhz(frequencies);
            if (mhz <= 0) {
                mhz = processor.getMaxFreq() / 1_000_000.0;
            }
            return new CpuSample(overall < 0 ? -1 : clamp(overall, 0, 100), cores, coreFreq, mhz);
        } catch (RuntimeException | LinkageError e) {
            warnings.add("OSHI CPU: " + shortError(e));
            return new CpuSample(-1, new double[0], new double[0], -1);
        }
    }

    private MemorySample memorySample(List<String> warnings, JHardwareLiveMetrics.Reading live) {
        if (live != null && live.memory() != null && live.memory().totalGb() > 0
                && live.memory().availableGb() >= 0) {
            JHardwareLiveMetrics.Memory m = live.memory();
            double free = m.freeGb();
            double cached = m.cachedGb();
            double buffers = m.buffersGb();
            double pressureSome = -1;
            double pressureFull = -1;
            if (linux) {
                try {
                    Map<String, Long> info = meminfo();
                    double reclaimable = kib(info.get("SReclaimable")) / (double) GIB;
                    if (cached >= 0) {
                        cached += reclaimable;
                    } else {
                        cached = (kib(info.get("Cached")) + reclaimable) / (double) GIB;
                    }
                    if (free < 0) free = kib(info.get("MemFree")) / (double) GIB;
                    if (buffers < 0) buffers = kib(info.get("Buffers")) / (double) GIB;
                    double[] pressure = pressure();
                    pressureSome = pressure[0];
                    pressureFull = pressure[1];
                } catch (IOException | RuntimeException e) {
                    warnings.add("/proc/meminfo extras: " + shortError(e));
                }
            }
            return new MemorySample(m.usedGb(), m.totalGb(), m.availableGb(), free, cached, buffers,
                    m.swapUsedGb(), m.swapTotalGb(), m.percent(), pressureSome, pressureFull);
        }
        long total = memory.getTotal();
        long available = memory.getAvailable();
        long used = Math.max(0, total - available);
        VirtualMemory swap = memory.getVirtualMemory();
        long swapTotal = swap == null ? 0 : swap.getSwapTotal();
        long swapUsed = swap == null ? -1 : swap.getSwapUsed();
        double free = -1;
        double cached = -1;
        double buffers = -1;
        double pressureSome = -1;
        double pressureFull = -1;
        if (linux) {
            try {
                Map<String, Long> info = meminfo();
                free = kib(info.get("MemFree")) / (double) GIB;
                cached = (kib(info.get("Cached")) + kib(info.get("SReclaimable"))) / (double) GIB;
                buffers = kib(info.get("Buffers")) / (double) GIB;
                double[] pressure = pressure();
                pressureSome = pressure[0];
                pressureFull = pressure[1];
            } catch (IOException | RuntimeException e) {
                warnings.add("/proc/meminfo extras: " + shortError(e));
            }
        }
        return new MemorySample(used / (double) GIB, total / (double) GIB, available / (double) GIB,
                free, cached, buffers, swapUsed < 0 ? -1 : swapUsed / (double) GIB,
                swapTotal / (double) GIB,
                total <= 0 ? -1 : 100.0 * used / total,
                pressureSome, pressureFull);
    }

    private DiskSample diskSample(Inventory inv, SensorData sensors, Instant now, List<String> warnings) {
        OSFileStore root = null;
        long total = -1;
        long free = -1;
        try {
            FileSystem fs = os.getFileSystem();
            root = chooseStore(fs.getFileStores());
            if (root != null) {
                total = root.getTotalSpace();
                free = root.getFreeSpace();
            }
        } catch (RuntimeException e) {
            warnings.add("OSHI filesystem: " + shortError(e));
        }
        HWDiskStore chosen = chooseDiskForStore(root, inv.diskName());
        double read = -1;
        double write = -1;
        double readIops = -1;
        double writeIops = -1;
        double util = -1;
        String name = chosen == null ? inv.diskName() : chosen.getName();
        String model = chosen == null ? inv.diskModel() : chosen.getModel();
        if (chosen != null) {
            try {
                chosen.updateAttributes();
                long dt = previousDiskAt > 0 ? now.toEpochMilli() - previousDiskAt : 0;
                if (dt > 0 && chosen.getName().equals(previousDiskName)
                        && previousReadBytes >= 0 && previousWriteBytes >= 0
                        && chosen.getReadBytes() >= previousReadBytes
                        && chosen.getWriteBytes() >= previousWriteBytes
                        && chosen.getReads() >= previousReads
                        && chosen.getWrites() >= previousWrites
                        && chosen.getTransferTime() >= previousTransferTime) {
                    double seconds = dt / 1000.0;
                    read = (chosen.getReadBytes() - previousReadBytes) / 1_000_000.0 / seconds;
                    write = (chosen.getWriteBytes() - previousWriteBytes) / 1_000_000.0 / seconds;
                    readIops = (chosen.getReads() - previousReads) / seconds;
                    writeIops = (chosen.getWrites() - previousWrites) / seconds;
                    util = (chosen.getTransferTime() - previousTransferTime) / (seconds * 1000.0) * 100.0;
                }
                synchronized (sectionLock) {
                if (sectionCurrent()) {
                    previousDiskName = chosen.getName();
                    previousDiskAt = now.toEpochMilli();
                    previousReadBytes = chosen.getReadBytes();
                    previousWriteBytes = chosen.getWriteBytes();
                    previousReads = chosen.getReads();
                    previousWrites = chosen.getWrites();
                    previousTransferTime = chosen.getTransferTime();
                }
                }
            } catch (RuntimeException e) {
                warnings.add("OSHI disk: " + shortError(e));
            }
        }
        if (total <= 0 || free < 0) {
            total = -1;
            free = -1;
        }
        double used = total <= 0 ? -1 : 100.0 * (total - free) / total;
        double diskTemp = diskTemperature(sensors.readings(), name);
        return new DiskSample(used < 0 ? -1 : clamp(used, 0, 100),
                total / (double) GIB, free < 0 ? -1 : free / (double) GIB,
                read, write, readIops, writeIops, util < 0 ? -1 : clamp(util, 0, 100),
                name, model, diskTemp);
    }

    private HWDiskStore chooseDiskForStore(OSFileStore root, String preferred) {
        try {
            List<HWDiskStore> disks = hal.getDiskStores();
            if (disks == null || disks.isEmpty()) return null;
            if (root != null) {
                String physical = physicalDiskName(root.getVolume());
                if (physical != null) {
                    for (HWDiskStore disk : disks) {
                        if (baseName(disk.getName()).equals(physical)) return disk;
                    }
                }
                for (HWDiskStore disk : disks) {
                    for (oshi.hardware.HWPartition partition : disk.getPartitions()) {
                        if (partition.getMountPoint() != null
                                && partition.getMountPoint().equals(root.getMount())) {
                            return disk;
                        }
                    }
                }
            }
            if (root != null) {
                return null;
            }
            if (preferred != null && !preferred.isBlank()) {
                for (HWDiskStore disk : disks) {
                    if (preferred.equals(disk.getName())) return disk;
                }
            }
            return disks.stream().max(Comparator.comparingLong(HWDiskStore::getSize))
                    .orElse(disks.get(0));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private String physicalDiskName(String volume) {
        if (volume == null || volume.isBlank()) return null;
        long now = System.currentTimeMillis();
        if (volume.equals(physicalVolumeCache) && now - physicalCacheAt < INVENTORY_TTL_MS) {
            return physicalNameCache;
        }
        String result = resolvePhysicalDiskName(volume);
        synchronized (sectionLock) {
            if (sectionCurrent()) {
                physicalVolumeCache = volume;
                physicalNameCache = result;
                physicalCacheAt = now;
            }
        }
        return result;
    }

    private String resolvePhysicalDiskName(String volume) {
        String path = volume;
        int bracket = path.indexOf('[');
        if (bracket >= 0) path = path.substring(0, bracket);
        String base = baseName(path);
        if (base.isBlank()) return null;
        try {
            if (volume.contains("/dev/mapper/")) {
                String mapper = base;
                try (java.nio.file.DirectoryStream<Path> blocks =
                             Files.newDirectoryStream(Path.of("/sys/class/block"), "dm-*")) {
                    for (Path block : blocks) {
                        String dmName = readText(block.resolve("dm/name").toString());
                        if (mapper.equals(dmName)) {
                            return followSlaves(block.getFileName().toString());
                        }
                    }
                }
            }
            if (base.startsWith("dm-")) {
                return followSlaves(base);
            }
            return stripPartition(base);
        } catch (RuntimeException | IOException e) {
            return null;
        }
    }

    private String followSlaves(String block) {
        Path slaves = Path.of("/sys/class/block", block, "slaves");
        try {
            if (Files.isDirectory(slaves)) {
                try (java.util.stream.Stream<Path> stream = Files.list(slaves)) {
                    for (Path slave : stream.toList()) {
                        String name = slave.getFileName().toString();
                        if (name.startsWith("dm-")) return followSlaves(name);
                        return stripPartition(name);
                    }
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return stripPartition(block);
    }

    static String stripPartition(String name) {
        if (name == null || name.isBlank()) return "";
        if (name.matches("nvme\\d+n\\d+p\\d+") || name.matches("mmcblk\\d+p\\d+")
                || name.matches("md\\d+p\\d+")) {
            return name.replaceAll("p\\d+$", "");
        }
        if (name.matches("(sd|vd|xvd)[a-z]+\\d+")) {
            return name.replaceAll("\\d+$", "");
        }
        return name;
    }

    private static String baseName(String path) {
        if (path == null) return "";
        int slash = path.lastIndexOf('/');
        return (slash >= 0 ? path.substring(slash + 1) : path).trim();
    }

    private static double diskTemperature(List<SystemSnapshot.SensorReading> readings, String diskName) {
        if (readings == null || readings.isEmpty()) return 0;
        String wanted = baseName(diskName);
        String family = wanted.startsWith("nvme") ? "nvme" : wanted.replaceAll("\\d+$", "");
        for (SystemSnapshot.SensorReading reading : readings) {
            if (!"TEMPERATURE".equals(reading.kind())) continue;
            String chip = (reading.chip() + " " + reading.name()).toLowerCase(Locale.ROOT);
            if ((!wanted.isBlank() && chip.contains(wanted))
                    || (!family.isBlank() && family.length() > 2 && chip.contains(family))) {
                return reading.value();
            }
        }
        return 0;
    }

    private NetworkSample networkSample(Inventory inv, Instant now, List<String> warnings) {
        NetworkIF chosen = chooseNetwork(inv.netIface());
        if (chosen == null) {
            return new NetworkSample(-1, -1, "", "", -1, -1, -1, -1, -1, -1, "", "", -1);
        }
        try {
            chosen.updateAttributes();
        } catch (RuntimeException e) {
            warnings.add("OSHI network: " + shortError(e));
        }
        long rx = chosen.getBytesRecv();
        long tx = chosen.getBytesSent();
        long dt = previousNetAt > 0 ? now.toEpochMilli() - previousNetAt : 0;
        double rxRate = -1;
        double txRate = -1;
        if (dt > 0 && chosen.getName().equals(previousNetName)
                && previousNetRx >= 0 && rx >= previousNetRx
                && previousNetTx >= 0 && tx >= previousNetTx) {
            double seconds = dt / 1000.0;
            rxRate = (rx - previousNetRx) / 1_000_000.0 / seconds;
            txRate = (tx - previousNetTx) / 1_000_000.0 / seconds;
        }
        synchronized (sectionLock) {
            if (sectionCurrent()) {
                previousNetAt = now.toEpochMilli();
                previousNetRx = rx;
                previousNetTx = tx;
                previousNetName = chosen.getName();
            }
        }
        String mac = safe(chosen.getMacaddr(), "");
        if (mac.isBlank()) mac = inv.netMac();
        String state = "";
        try {
            state = chosen.getIfOperStatus() == null ? "" : chosen.getIfOperStatus().name();
        } catch (RuntimeException ignored) {
        }
        String[] ips = chosen.getIPv4addr();
        String ip = ips != null && ips.length > 0 ? ips[0] : "";
        double speed = chosen.getSpeed() > 0 ? chosen.getSpeed() / 1_000_000.0 : -1;
        long txDrops = -1;
        if (linux) {
            long value = parseLong(readText("/sys/class/net/" + chosen.getName() + "/statistics/tx_dropped"));
            if (value >= 0) txDrops = value;
        }
        return new NetworkSample(rxRate, txRate, chosen.getName(), ip, rx, tx,
                chosen.getInErrors(), chosen.getOutErrors(), chosen.getInDrops(), txDrops,
                mac, state, speed);
    }

    private BatterySample batterySample(List<String> warnings) {
        try {
            List<PowerSource> sources = hal.getPowerSources();
            if (sources == null || sources.isEmpty()) {
                return new BatterySample(-1, "", -1);
            }
            PowerSource best = null;
            double bestPct = -1;
            for (PowerSource ps : sources) {
                double raw = ps.getRemainingCapacityPercent();
                double pct = raw < 0 ? -1 : (raw > 1 ? raw : raw * 100.0);
                if (pct > bestPct) {
                    bestPct = pct;
                    best = ps;
                }
            }
            if (best == null || bestPct < 0) {
                return new BatterySample(-1, "", -1);
            }
            String status;
            if (best.isCharging()) {
                status = "CHARGING";
            } else if (best.isDischarging()) {
                status = "DISCHARGING";
            } else if (bestPct >= 99) {
                status = "FULL";
            } else if (!best.isPowerOnLine()) {
                status = "DISCHARGING";
            } else {
                status = "UNKNOWN";
            }
            double secs = best.getTimeRemainingEstimated();
            double minutes = secs > 0 ? secs / 60.0 : -1;
            return new BatterySample(clamp(bestPct, 0, 100), status, minutes);
        } catch (RuntimeException | LinkageError e) {
            warnings.add("OSHI battery: " + shortError(e));
            return new BatterySample(-1, "", -1);
        }
    }

    private List<SystemSnapshot.FileSystemSample> fileSystemsSample(List<String> warnings) {
        try {
            List<SystemSnapshot.FileSystemSample> out = new ArrayList<>();
            for (OSFileStore store : os.getFileSystem().getFileStores()) {
                if (store == null) continue;
                long total = store.getTotalSpace();
                long free = store.getFreeSpace();
                if (total <= 0) continue;
                double used = free < 0 ? -1 : clamp(100.0 * (total - free) / total, 0, 100);
                out.add(new SystemSnapshot.FileSystemSample(
                        safe(store.getMount(), ""),
                        safe(store.getVolume(), ""),
                        total / (double) GIB,
                        free < 0 ? -1 : free / (double) GIB,
                        used));
            }
            out.sort(Comparator.comparing(SystemSnapshot.FileSystemSample::mountPoint));
            return out.size() > 16 ? List.copyOf(out.subList(0, 16)) : out;
        } catch (RuntimeException | LinkageError e) {
            warnings.add("OSHI filesystems: " + shortError(e));
            return List.of();
        }
    }

    private ProcessSampleSet processes(Instant now, List<String> warnings) {
        long ms = now.toEpochMilli();
        if (processCache != null && ms - processCache.at() < PROCESS_TTL_MS) {
            warnings.addAll(processWarnings);
            return processCache.value();
        }
        int warningMark = warnings.size();
        Map<Integer, ProcessInfo> legacyProcesses = new HashMap<>();
        try {
            for (ProcessInfo process : JProcesses.get().fastMode().listProcesses()) {
                int pid = parseInt(process.getPid());
                if (pid > 0) legacyProcesses.put(pid, process);
            }
        } catch (RuntimeException | LinkageError e) {
            warnings.add("jProcesses: " + shortError(e));
        }
        try {
            List<OSProcess> list = os.getProcesses();
            Map<Integer, OSProcess> current = new HashMap<>();
            List<SystemSnapshot.ProcessSample> samples = new ArrayList<>();
            for (OSProcess p : list) {
                int pid = p.getProcessID();
                OSProcess old = previousProcesses.get(pid);
                double cpu = old == null ? -1 : p.getProcessCpuLoadBetweenTicks(old) * 100.0;
                ProcessInfo legacy = legacyProcesses.get(pid);
                String name = legacy != null && legacy.getName() != null && !legacy.getName().isBlank()
                        ? legacy.getName() : safe(p.getName(), "?");
                String user = legacy != null && legacy.getUser() != null && !legacy.getUser().isBlank()
                        ? legacy.getUser() : safe(p.getUser(), "");
                String command = legacy != null ? legacy.getCommand() : "";
                if (command == null || command.isBlank()) command = p.getCommandLine();
                if (command == null || command.isBlank()) command = p.getPath();
                if (command == null || command.isBlank()) command = name;
                String state = p.getState() == null ? "?" : p.getState().name();
                double shownCpu = cpu < 0 ? -1 : cpu;
                samples.add(new SystemSnapshot.ProcessSample(pid, name, shownCpu,
                        p.getResidentSetSize() / 1_048_576.0, user,
                        command.length() > 300 ? command.substring(0, 300) : command,
                        state, p.getThreadCount()));
                current.put(pid, p);
            }
            synchronized (sectionLock) {
                if (!sectionCurrent()) {
                    return processCache != null ? processCache.value()
                            : new ProcessSampleSet(0, List.of(), List.of(), List.of());
                }
                previousProcesses = current;
                previousProcessAt = ms;
            }
            List<SystemSnapshot.ProcessSample> top = samples.stream()
                    .filter(p -> p.cpuPercent() >= 0)
                    .sorted(Comparator.comparingDouble(SystemSnapshot.ProcessSample::cpuPercent).reversed())
                    .limit(5).toList();
            List<SystemSnapshot.ProcessSample> topMemory = samples.stream()
                    .sorted(Comparator.comparingDouble(SystemSnapshot.ProcessSample::memoryMb).reversed())
                    .limit(5).toList();
            ProcessSampleSet value = new ProcessSampleSet(samples.size(), top, topMemory, List.copyOf(samples));
            synchronized (sectionLock) {
                if (sectionCurrent()) {
                    processWarnings = List.copyOf(warnings.subList(warningMark, warnings.size()));
                    processCache = new ProcessCache(ms, value);
                }
            }
            return value;
        } catch (RuntimeException | LinkageError e) {
            warnings.add("OSHI processes: " + shortError(e));
            if (processCache != null) {
                return processCache.value();
            }
            List<SystemSnapshot.ProcessSample> fallback = new ArrayList<>();
            for (ProcessInfo process : legacyProcesses.values()) {
                fallback.add(new SystemSnapshot.ProcessSample(
                        parseInt(process.getPid()), safe(process.getName(), "?"), -1,
                        parseDouble(process.getPhysicalMemory()) / 1024.0,
                        safe(process.getUser(), ""), safe(process.getCommand(), ""),
                        "UNKNOWN", 0));
            }
            ProcessSampleSet value = new ProcessSampleSet(fallback.size(), List.of(), List.of(),
                    List.copyOf(fallback));
            synchronized (sectionLock) {
                if (sectionCurrent()) {
                    processWarnings = List.copyOf(warnings.subList(warningMark, warnings.size()));
                }
            }
            return value;
        }
    }

    private SystemSnapshot.SoftwareInfo software(Instant now, List<String> warnings) {
        long ms = now.toEpochMilli();
        if (softwareCache != null && ms - softwareAt < INVENTORY_TTL_MS) {
            warnings.addAll(softwareWarnings);
            return softwareCache;
        }
        if (!softwareRefreshing && !closed && ms >= softwareNextAttemptAt) {
            launchSoftware();
        }
        if (softwareCache != null) {
            if (softwareRefreshing) {
                warnings.add("software: refreshing");
            }
            warnings.addAll(softwareWarnings);
            return softwareCache;
        }
        if (softwareRefreshing || ms >= softwareNextAttemptAt) {
            warnings.add("software: collecting");
        }
        warnings.addAll(softwareWarnings);
        return SystemSnapshot.SoftwareInfo.empty();
    }

    private void launchSoftware() {
        int generation;
        synchronized (softwareLock) {
            generation = softwareGeneration.incrementAndGet();
            softwareRefreshing = true;
        }
        AtomicReference<Future<?>> futureRef = new AtomicReference<>();
        ExecutorService pool = softwarePool;
        try {
            Future<?> future = pool.submit(() -> refreshSoftware(generation));
            futureRef.set(future);
            probeTimeout.schedule(() -> {
                boolean timedOut;
                synchronized (softwareLock) {
                    timedOut = !closed && generation == softwareGeneration.get() && softwareRefreshing;
                    if (timedOut) {
                        softwareGeneration.incrementAndGet();
                        softwareRefreshing = false;
                        softwareWarnings = List.of("software probe timed out");
                        softwareNextAttemptAt = System.currentTimeMillis() + PROBE_BACKOFF_MS;
                    }
                }
                if (timedOut) {
                    Future<?> task = futureRef.get();
                    if (task != null) task.cancel(true);
                    // Keep the bounded pool: generation fencing discards any
                    // late result; cancelling frees the slot when possible.
                }
            }, PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (RuntimeException e) {
            synchronized (softwareLock) {
                if (generation == softwareGeneration.get()) {
                    softwareRefreshing = false;
                    softwareWarnings = List.of("software probe: " + shortError(e));
                    softwareNextAttemptAt = System.currentTimeMillis() + PROBE_BACKOFF_MS;
                }
            }
        }
    }

    private void refreshSoftware(int generation) {
        try {
            List<String> sectionWarnings = new ArrayList<>();
            SystemSnapshot.SoftwareInfo result = readSoftware(sectionWarnings);
            synchronized (softwareLock) {
                if (!closed && generation == softwareGeneration.get()) {
                    softwareCache = result;
                    softwareWarnings = List.copyOf(sectionWarnings);
                    softwareAt = System.currentTimeMillis();
                    softwareNextAttemptAt = 0;
                    softwareRefreshing = false;
                }
            }
        } catch (RuntimeException | LinkageError e) {
            synchronized (softwareLock) {
                if (generation == softwareGeneration.get()) {
                    softwareWarnings = List.of("software probe: " + shortError(e));
                    softwareNextAttemptAt = System.currentTimeMillis() + PROBE_BACKOFF_MS;
                    softwareRefreshing = false;
                }
            }
        }
    }

    private SystemSnapshot.SoftwareInfo readSoftware(List<String> warnings) {
        OperatingSystem.OSVersionInfo version;
        try {
            version = os.getVersionInfo();
        } catch (RuntimeException e) {
            version = null;
        }
        PackageProbe.Result packages = PackageProbe.probe(warnings);
        SystemSnapshot.SoftwareInfo value = new SystemSnapshot.SoftwareInfo(
                safe(os.getFamily(), "—"),
                version == null ? "" : safe(version.getVersion(), ""),
                version == null ? "" : safe(version.getBuildNumber(), ""),
                System.getProperty("os.version", ""),
                System.getProperty("os.arch", ""),
                packages.manager(),
                packages.installed(),
                packages.pending(),
                System.getProperty("java.version", ""),
                System.getProperty("java.vendor", ""),
                System.getProperty("java.home", ""));
        return value;
    }

    private List<SystemSnapshot.SecurityCheck> security(Instant now, List<String> warnings) {
        long ms = now.toEpochMilli();
        if (securityCache != null && ms - securityAt < INVENTORY_TTL_MS) {
            warnings.addAll(securityWarnings);
            return securityCache;
        }
        if (!securityRefreshing && !closed && ms >= securityNextAttemptAt) {
            launchSecurity();
        }
        if (securityCache != null) {
            if (securityRefreshing) {
                warnings.add("security: refreshing");
            }
            warnings.addAll(securityWarnings);
            return securityCache;
        }
        if (securityRefreshing || ms >= securityNextAttemptAt) {
            warnings.add("security: collecting");
        }
        warnings.addAll(securityWarnings);
        return List.of();
    }

    private void launchSecurity() {
        int generation;
        synchronized (securityLock) {
            generation = securityGeneration.incrementAndGet();
            securityRefreshing = true;
        }
        AtomicReference<Future<?>> futureRef = new AtomicReference<>();
        ExecutorService pool = securityPool;
        try {
            Future<?> future = pool.submit(() -> refreshSecurity(generation));
            futureRef.set(future);
            probeTimeout.schedule(() -> {
                boolean timedOut;
                synchronized (securityLock) {
                    timedOut = !closed && generation == securityGeneration.get() && securityRefreshing;
                    if (timedOut) {
                        securityGeneration.incrementAndGet();
                        securityRefreshing = false;
                        securityWarnings = List.of("security probe timed out");
                        securityNextAttemptAt = System.currentTimeMillis() + PROBE_BACKOFF_MS;
                    }
                }
                if (timedOut) {
                    Future<?> task = futureRef.get();
                    if (task != null) task.cancel(true);
                    // Keep the bounded pool; see software probe timeout.
                }
            }, PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (RuntimeException e) {
            synchronized (securityLock) {
                if (generation == securityGeneration.get()) {
                    securityRefreshing = false;
                    securityWarnings = List.of("security probe: " + shortError(e));
                    securityNextAttemptAt = System.currentTimeMillis() + PROBE_BACKOFF_MS;
                }
            }
        }
    }

    private void refreshSecurity(int generation) {
        try {
            List<String> sectionWarnings = new ArrayList<>();
            List<SystemSnapshot.SecurityCheck> result =
                    org.jutils.center.core.security.SecurityProbe.probe(sectionWarnings);
            synchronized (securityLock) {
                if (!closed && generation == securityGeneration.get()) {
                    securityCache = result;
                    securityWarnings = List.copyOf(sectionWarnings);
                    securityAt = System.currentTimeMillis();
                    securityNextAttemptAt = 0;
                    securityRefreshing = false;
                }
            }
        } catch (RuntimeException | LinkageError e) {
            synchronized (securityLock) {
                if (generation == securityGeneration.get()) {
                    securityWarnings = List.of("security probe: " + shortError(e));
                    securityNextAttemptAt = System.currentTimeMillis() + PROBE_BACKOFF_MS;
                    securityRefreshing = false;
                }
            }
        }
    }

    private Inventory inventory(Instant now, List<String> warnings) {
        long ms = now.toEpochMilli();
        if (inventory != null && ms - inventoryAt < INVENTORY_TTL_MS) {
            warnings.addAll(inventoryWarnings);
            return inventory;
        }
        int warningMark = warnings.size();
        String host = "";
        try {
            host = os.getNetworkParams().getHostName();
        } catch (RuntimeException e) {
            warnings.add("OSHI hostname: " + shortError(e));
        }
        if (host == null || host.isBlank()) {
            host = localHost();
        }
        String osName = os.getFamily() + " " + os.getVersionInfo().getVersion();
        CentralProcessor.ProcessorIdentifier id = processor.getProcessorIdentifier();
        String model = safe(id.getName(), "CPU");
        String vendor = safe(id.getVendor(), "");
        long l2 = 0;
        long l3 = 0;
        try {
            for (CentralProcessor.ProcessorCache cache : processor.getProcessorCaches()) {
                if (cache.getLevel() == 2) l2 = Math.max(l2, cache.getCacheSize() * 1024L);
                if (cache.getLevel() == 3) l3 = Math.max(l3, cache.getCacheSize() * 1024L);
            }
        } catch (RuntimeException e) {
            warnings.add("OSHI caches: " + shortError(e));
        }
        if (linux && (l2 == 0 || l3 == 0)) {
            long[] sysfs = sysfsCaches();
            l2 = Math.max(l2, sysfs[0]);
            l3 = Math.max(l3, sysfs[1]);
        }
        String governor = linux ? readText("/sys/devices/system/cpu/cpu0/cpufreq/scaling_governor") : "";
        List<SystemSnapshot.MemoryModuleSample> modules = new ArrayList<>();
        try {
            for (PhysicalMemory module : memory.getPhysicalMemory()) {
                modules.add(new SystemSnapshot.MemoryModuleSample(
                        safe(module.getBankLabel(), "—"), module.getCapacity() / (double) GIB,
                        module.getClockSpeed() > 0 ? (int) module.getClockSpeed() : null,
                        safe(module.getMemoryType(), ""), safe(module.getManufacturer(), ""),
                        safe(module.getPartNumber(), "")));
            }
        } catch (RuntimeException e) {
            warnings.add("OSHI memory modules: " + shortError(e));
        }
        HWDiskStore disk = null;
        OSFileStore store = null;
        try {
            store = chooseStore(os.getFileSystem().getFileStores());
            disk = chooseDiskForStore(store, "");
        } catch (RuntimeException e) {
            warnings.add("OSHI inventory disk: " + shortError(e));
        }
        int processorPhysical = processor.getPhysicalProcessorCount();
        int processorLogical = processor.getLogicalProcessorCount();
        long memoryTotal = memory.getTotal();
        long swapTotal = memory.getVirtualMemory() == null ? 0 : memory.getVirtualMemory().getSwapTotal();
        String netMac = "";
        String diskName = disk == null ? "" : disk.getName();
        String diskModel = disk == null ? "" : disk.getModel();
        NetworkIF net = chooseNetwork("");
        String netName = net == null ? "" : net.getName();
        String netIp = "";
        if (net != null && net.getIPv4addr() != null && net.getIPv4addr().length > 0) {
            netIp = net.getIPv4addr()[0];
        }
        String socket = "";
        try {
            socket = readText("/sys/devices/system/cpu/cpu0/topology/physical_package_id");
            if ("0".equals(socket)) socket = "—";
        } catch (RuntimeException ignored) {
            socket = "";
        }
        JHardwareFacts.Facts facts = JHardwareFacts.read(diskName, netName, warnings);
        if (!facts.host().isBlank()) host = facts.host();
        if (!facts.os().isBlank()) osName = facts.os();
        if (!facts.cpuModel().isBlank()) model = facts.cpuModel();
        if (!facts.cpuVendor().isBlank()) vendor = facts.cpuVendor();
        if (!facts.cpuSocket().isBlank() && !"0".equals(facts.cpuSocket().trim())) {
            socket = facts.cpuSocket();
        }
        if (facts.l2CacheBytes() > 0) l2 = facts.l2CacheBytes();
        if (facts.l3CacheBytes() > 0) l3 = facts.l3CacheBytes();
        if (facts.physicalCores() > 0) {
            processorPhysical = facts.physicalCores();
        }
        if (facts.logicalCores() > 0) {
            processorLogical = facts.logicalCores();
        }
        if (facts.memoryTotalBytes() > 0) memoryTotal = facts.memoryTotalBytes();
        if (facts.swapTotalBytes() > 0) swapTotal = facts.swapTotalBytes();
        if (disk != null && !facts.diskModel().isBlank()) diskModel = facts.diskModel();
        if (!facts.netIface().isBlank()) netName = facts.netIface();
        if (!facts.netIp().isBlank()) netIp = facts.netIp();
        if (!facts.netMac().isBlank()) netMac = facts.netMac();
        if (!facts.modules().isEmpty()) modules = new ArrayList<>(facts.modules());
        long uptime = facts.uptimeSeconds() > 0 ? facts.uptimeSeconds() : os.getSystemUptime();
        Inventory builtInventory = new Inventory(host, osName, model, vendor, socket, l2, l3, governor,
                processorPhysical, processorLogical, processor.getMaxFreq() / 1_000_000.0,
                memoryTotal, swapTotal, diskName, diskModel,
                disk == null ? 0 : Math.max(disk.getSize(), facts.diskSizeBytes()),
                netName, netIp, netMac, uptime, List.copyOf(modules));
        synchronized (sectionLock) {
        if (sectionCurrent()) {
            inventory = builtInventory;
            inventoryWarnings = List.copyOf(warnings.subList(warningMark, warnings.size()));
            inventoryAt = ms;
        }
        }
        return inventory != null ? inventory : builtInventory;
    }

    private SensorData sensors(List<String> warnings) {
        long now = System.currentTimeMillis();
        if (sensorCache != null && now - sensorAt < SENSOR_TTL_MS) {
            warnings.addAll(sensorWarnings);
            return sensorCache;
        }
        int warningMark = warnings.size();
        double cpuTemp = 0;
        double packageTemp = 0;
        double diskTemp = 0;
        Double fan = null;
        double load = 0;
        List<Double> coreTemps = new ArrayList<>();
        List<SystemSnapshot.SensorReading> readings = new ArrayList<>();
        try {
            Components components = JSensors.get.components();
            if (components.cpus != null) {
                for (Cpu cpu : components.cpus) {
                    if (cpu.sensors == null) continue;
                    addReadings(readings, "CPU", cpu);
                    if (cpu.sensors.temperatures != null) {
                        for (Temperature t : cpu.sensors.temperatures) {
                            if (t.value == null || t.value <= 0) continue;
                            cpuTemp = Math.max(cpuTemp, t.value);
                            if (t.name != null && t.name.toLowerCase(Locale.ROOT).contains("package")) {
                                packageTemp = Math.max(packageTemp, t.value);
                            }
                            int core = coreIndex(t.name);
                            if (core >= 0) {
                                while (coreTemps.size() <= core) coreTemps.add(0.0);
                                coreTemps.set(core, t.value);
                            }
                        }
                    }
                    if (cpu.sensors.fans != null) {
                        for (Fan f : cpu.sensors.fans) {
                            if (f.value != null && f.value >= 0) {
                                fan = fan == null ? f.value : Math.max(fan, f.value);
                            }
                        }
                    }
                    if (cpu.sensors.loads != null) {
                        for (Load l : cpu.sensors.loads) {
                            if (l.value != null) load = Math.max(load, l.value);
                        }
                    }
                }
            }
            addComponents(readings, "GPU", components.gpus, warnings);
            addComponents(readings, "DISK", components.disks, warnings);
            addComponents(readings, "MOTHERBOARD", components.mobos, warnings);
            addComponents(readings, "OTHER", components.others, warnings);
            if (components.disks != null) {
                for (Disk disk : components.disks) {
                    if (disk.sensors == null || disk.sensors.temperatures == null) continue;
                    for (Temperature t : disk.sensors.temperatures) {
                        if (t.value != null) diskTemp = Math.max(diskTemp, t.value);
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            warnings.add("jSensors: " + shortError(e));
        }
        if (cpuTemp <= 0) {
            try {
                double value = hal.getSensors().getCpuTemperature();
                if (value > 0) {
                    cpuTemp = value;
                    packageTemp = value;
                    readings.add(new SystemSnapshot.SensorReading("OSHI", "CPU temperature", "TEMPERATURE", value, "°C"));
                }
            } catch (RuntimeException ignored) {
            }
        }
        if (packageTemp <= 0) packageTemp = cpuTemp;
        if (fan == null) {
            try {
                int[] fans = hal.getSensors().getFanSpeeds();
                if (fans != null && fans.length > 0 && fans[0] >= 0) {
                    fan = (double) fans[0];
                    readings.add(new SystemSnapshot.SensorReading("OSHI", "Fan 0", "FAN", fan, "rpm"));
                }
            } catch (RuntimeException ignored) {
            }
        }
        try {
            double voltage = hal.getSensors().getCpuVoltage();
            if (voltage > 0) {
                readings.add(new SystemSnapshot.SensorReading("OSHI", "CPU voltage", "VOLTAGE", voltage, "V"));
            }
        } catch (RuntimeException ignored) {
        }
        for (SystemSnapshot.SensorReading reading : readings) {
            if ("FAN".equals(reading.kind()) && reading.value() > 0) {
                fan = fan == null ? reading.value() : Math.max(fan, reading.value());
            }
        }
        double[] cores = coreTemps.stream().mapToDouble(Double::doubleValue).toArray();
        SensorData freshSensors = new SensorData(cpuTemp > 0 ? packageTemp : 0, diskTemp, fan, load, cores,
                List.copyOf(readings));
        synchronized (sectionLock) {
        if (sectionCurrent()) {
            sensorWarnings = List.copyOf(warnings.subList(warningMark, warnings.size()));
            sensorCache = freshSensors;
            sensorAt = now;
        }
        }
        return freshSensors;
    }

    private void addComponents(List<SystemSnapshot.SensorReading> readings, String fallbackChip,
                               List<? extends Component> components, List<String> warnings) {
        if (components == null) {
            return;
        }
        for (Component component : components) {
            if (component == null || component.sensors == null) {
                continue;
            }
            addReadings(readings, fallbackChip, component);
        }
    }

    private void addReadings(List<SystemSnapshot.SensorReading> readings, String fallbackChip,
                             Component component) {
        String chip = component.name == null || component.name.isBlank() ? fallbackChip : component.name;
        if (component.sensors.temperatures != null) {
            for (Temperature t : component.sensors.temperatures) {
                if (t.value != null && t.value > 0) {
                    readings.add(new SystemSnapshot.SensorReading(chip, safe(t.name, "Temperature"),
                            "TEMPERATURE", t.value, "°C"));
                }
            }
        }
        if (component.sensors.fans != null) {
            for (Fan f : component.sensors.fans) {
                if (f.value != null && f.value >= 0) {
                    readings.add(new SystemSnapshot.SensorReading(chip, safe(f.name, "Fan"),
                            "FAN", f.value, "rpm"));
                }
            }
        }
        if (component.sensors.loads != null) {
            for (Load l : component.sensors.loads) {
                if (l.value != null) {
                    readings.add(new SystemSnapshot.SensorReading(chip, safe(l.name, "Load"),
                            "LOAD", l.value, "%"));
                }
            }
        }
    }

    private double[] pressure() {
        try {
            double some = -1;
            double full = -1;
            for (String line : Files.readAllLines(Path.of("/proc/pressure/memory"))) {
                if (line.startsWith("some ")) some = avg10(line);
                if (line.startsWith("full ")) full = avg10(line);
            }
            return new double[]{some, full};
        } catch (IOException | RuntimeException e) {
            return new double[]{-1, -1};
        }
    }

    private static double avg10(String line) {
        for (String token : line.split("\\s+")) {
            if (token.startsWith("avg10=")) {
                try {
                    return Double.parseDouble(token.substring(6));
                } catch (NumberFormatException ignored) {
                    return -1;
                }
            }
        }
        return -1;
    }

    private static Map<String, Long> meminfo() throws IOException {
        Map<String, Long> values = new HashMap<>();
        for (String line : Files.readAllLines(Path.of("/proc/meminfo"))) {
            int colon = line.indexOf(':');
            if (colon < 0) continue;
            String key = line.substring(0, colon).trim();
            String[] parts = line.substring(colon + 1).trim().split("\\s+");
            try {
                values.put(key, Long.parseLong(parts[0]) * 1024L);
            } catch (RuntimeException ignored) {
            }
        }
        return values;
    }

    private OSFileStore chooseStore(List<OSFileStore> stores) {
        if (stores == null) return null;
        String root = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win") ? "C:\\" : "/";
        for (OSFileStore store : stores) {
            if (root.equals(store.getMount())) return store;
        }
        return null;
    }

    private HWDiskStore chooseDisk(String preferred) {
        try {
            List<HWDiskStore> disks = hal.getDiskStores();
            if (disks == null || disks.isEmpty()) return null;
            if (preferred != null && !preferred.isBlank()) {
                for (HWDiskStore disk : disks) {
                    if (preferred.equals(disk.getName())) return disk;
                }
            }
            return disks.stream().max(Comparator.comparingLong(HWDiskStore::getSize)).orElse(disks.get(0));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private NetworkIF chooseNetwork(String preferred) {
        try {
            List<NetworkIF> interfaces = hal.getNetworkIFs();
            if (interfaces == null || interfaces.isEmpty()) return null;
            if (preferred != null && !preferred.isBlank()) {
                for (NetworkIF nif : interfaces) {
                    if (preferred.equals(nif.getName())) return nif;
                }
            }
            String route = linux ? defaultRouteInterface() : "";
            if (!route.isBlank()) {
                for (NetworkIF nif : interfaces) {
                    if (route.equals(nif.getName())) return nif;
                }
            }
            NetworkIF best = null;
            int bestScore = -1;
            for (NetworkIF nif : interfaces) {
                String name = nif.getName() == null ? "" : nif.getName().toLowerCase(Locale.ROOT);
                if (name.startsWith("lo") || name.startsWith("docker") || name.startsWith("veth")
                        || name.startsWith("br-") || name.startsWith("virbr")
                        || name.startsWith("vmnet") || name.startsWith("utun")) {
                    continue;
                }
                boolean ipv4 = nif.getIPv4addr() != null && nif.getIPv4addr().length > 0;
                int score = ipv4 ? 10 : 0;
                if (name.startsWith("wl") || name.contains("wi-fi") || name.contains("wifi")
                        || name.startsWith("en") || name.startsWith("eth")) {
                    score += 5;
                }
                if (score > bestScore) {
                    best = nif;
                    bestScore = score;
                }
            }
            if (best != null) return best;
            for (NetworkIF nif : interfaces) {
                if (!nif.getName().startsWith("lo")) return nif;
            }
            return interfaces.get(0);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private String defaultRouteInterface() {
        try {
            for (String line : Files.readAllLines(Path.of("/proc/net/route"))) {
                String[] f = line.trim().split("\\s+");
                if (f.length >= 2 && "00000000".equals(f[1])) {
                    return f[0];
                }
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return "";
    }

    private long[] sysfsCaches() {
        long l2 = 0;
        long l3 = 0;
        for (int i = 0; i < 10; i++) {
            try {
                String base = "/sys/devices/system/cpu/cpu0/cache/index" + i;
                int level = Integer.parseInt(Files.readString(Path.of(base, "level")).trim());
                long bytes = parseCacheSize(Files.readString(Path.of(base, "size")).trim());
                if (level == 2) l2 = Math.max(l2, bytes);
                if (level == 3) l3 = Math.max(l3, bytes);
            } catch (IOException | RuntimeException ignored) {
            }
        }
        return new long[]{l2, l3};
    }

    private static long parseCacheSize(String value) {
        String v = value.trim().toUpperCase(Locale.ROOT);
        long multiplier = 1;
        if (v.endsWith("K")) {
            multiplier = 1024;
            v = v.substring(0, v.length() - 1);
        } else if (v.endsWith("M")) {
            multiplier = 1024 * 1024;
            v = v.substring(0, v.length() - 1);
        }
        try {
            return Long.parseLong(v.trim()) * multiplier;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static int coreIndex(String name) {
        if (name == null) return -1;
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.contains("package") || lower.contains("tctl") || lower.contains("tdie")) {
            return -1;
        }
        Matcher matcher = CORE_NAME.matcher(name);
        if (!matcher.matches()) {
            return -1;
        }
        int value;
        try {
            value = Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException e) {
            return -1;
        }
        // Windows/LibreHardwareMonitor uses "CPU Core #1" (1-based).
        return name.contains("#") ? value - 1 : value;
    }

    private static long kib(Long value) {
        return value == null ? 0 : value;
    }

    private static String uptime(long seconds) {
        long d = seconds / 86400;
        long h = seconds % 86400 / 3600;
        long m = seconds % 3600 / 60;
        return d > 0 ? d + "d " + String.format(Locale.ROOT, "%02dh %02dm", h, m)
                : String.format(Locale.ROOT, "%02dh %02dm", h, m);
    }

    private static String localHost() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            return "unknown";
        }
    }

    private String readText(String path) {
        try {
            return Files.readString(Path.of(path)).trim();
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static long parseLong(String value) {
        try {
            return Long.parseLong(value.trim());
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static double parseDouble(String value) {
        if (value == null) return 0;
        try {
            return Double.parseDouble(value.trim().replace(',', '.'));
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static String safe(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String shortError(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static List<String> dedupe(List<String> warnings) {
        Set<String> unique = new LinkedHashSet<>(warnings);
        return List.copyOf(unique);
    }

    @Override
    public void close() {
        closed = true;
        sectionPool.shutdownNow();
        softwarePool.shutdownNow();
        securityPool.shutdownNow();
        probeTimeout.shutdownNow();
        try {
            JSensors.get.close();
        } catch (RuntimeException | LinkageError ignored) {
        }
    }

    private record Inventory(String host, String os, String cpuModel, String cpuVendor,
                             String cpuSocket, long l2CacheBytes, long l3CacheBytes,
                             String governor, int physicalCores, int logicalCores, double mhz,
                             long memoryTotalBytes, long swapTotalBytes, String diskName,
                             String diskModel, long diskSizeBytes, String netIface,
                             String netIp, String netMac, long uptimeSeconds,
                             List<SystemSnapshot.MemoryModuleSample> modules) {
    }

    private record SensorData(double cpuTemp, double diskTemp, Double fanRpm,
                              double loadFallback, double[] coreTemps,
                              List<SystemSnapshot.SensorReading> readings) {
    }

    private record CpuSample(double overall, double[] cores, double[] coreFreqMhz, double mhz) {
    }

    private record MemorySample(double usedGb, double totalGb, double availableGb,
                                double freeGb, double cachedGb, double buffersGb,
                                double swapUsedGb, double swapTotalGb, double percent,
                                double pressureSome, double pressureFull) {
    }

    private record DiskSample(double usedPercent, double totalGb, double freeGb,
                              double readMbps, double writeMbps, double readIops,
                              double writeIops, double utilPercent, String name, String model,
                              double tempC) {
    }

    private record NetworkSample(double rxMbps, double txMbps, String name, String ip,
                                 long rxBytes, long txBytes, long rxErrors, long txErrors,
                                 long rxDrops, long txDrops, String mac, String state,
                                 double speedMbps) {
    }

    private record ProcessSampleSet(int count, List<SystemSnapshot.ProcessSample> top,
                                    List<SystemSnapshot.ProcessSample> topMemory,
                                    List<SystemSnapshot.ProcessSample> all) {
    }

    private record ProcessCache(long at, ProcessSampleSet value) {
    }

    private record BatterySample(double percent, String status, double minutes) {
    }
}
