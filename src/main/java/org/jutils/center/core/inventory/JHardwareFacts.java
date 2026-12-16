package org.jutils.center.core.inventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jutils.center.core.SystemSnapshot;
import org.jutils.jhardware.HardwareInfo;
import org.jutils.jhardware.model.DiskInfo;
import org.jutils.jhardware.model.MemoryInfo;
import org.jutils.jhardware.model.MemoryModule;
import org.jutils.jhardware.model.NetworkInfo;
import org.jutils.jhardware.model.NetworkInterfaceInfo;
import org.jutils.jhardware.model.OSInfo;
import org.jutils.jhardware.model.ProcessorInfo;
import org.jutils.jhardware.model.StorageInfo;

/** jHardware inventory; OSHI provides the remaining live metrics. */
public final class JHardwareFacts {

    public record Facts(String host, String os, String cpuModel, String cpuVendor,
                        String cpuSocket, long l2CacheBytes, long l3CacheBytes,
                        int physicalCores, int logicalCores, double mhz,
                        long memoryTotalBytes, long swapTotalBytes,
                        String diskName, String diskModel, long diskSizeBytes,
                        String netIface, String netIp, String netMac,
                        long uptimeSeconds, List<SystemSnapshot.MemoryModuleSample> modules) {
        public static Facts empty() {
            return new Facts("", "", "", "", "", 0, 0, 0, 0, 0, 0, 0,
                    "", "", 0, "", "", "", -1, List.of());
        }
    }

    private JHardwareFacts() {
    }

    public static Facts read(String preferredDisk, String preferredNet, List<String> warnings) {
        Facts cpu = cpu(warnings);
        Facts os = os(warnings);
        Facts memory = memory(warnings);
        Facts disk = disk(preferredDisk, warnings);
        Facts net = network(preferredNet, warnings);
        return new Facts(
                first(os.host(), ""),
                first(os.os(), ""),
                first(cpu.cpuModel(), ""),
                first(cpu.cpuVendor(), ""),
                first(cpu.cpuSocket(), ""),
                cpu.l2CacheBytes(), cpu.l3CacheBytes(),
                cpu.physicalCores(), cpu.logicalCores(), cpu.mhz(),
                memory.memoryTotalBytes(), memory.swapTotalBytes(),
                disk.diskName(), disk.diskModel(), disk.diskSizeBytes(),
                net.netIface(), net.netIp(), net.netMac(),
                os.uptimeSeconds(),
                memory.modules());
    }

    private static Facts cpu(List<String> warnings) {
        try {
            ProcessorInfo p = HardwareInfo.getProcessorInfo();
            if (p == null) return Facts.empty();
            return new Facts("", "", text(p.getModelName()), text(p.getVendorId()),
                    text(p.getSocket()), nz(p.getL2CacheBytes()), nz(p.getL3CacheBytes()),
                    nz(p.getPhysicalCoresValue()), nz(p.getLogicalCoresValue()),
                    p.getMhzValue() == null ? 0 : p.getMhzValue(),
                    0, 0, "", "", 0, "", "", "", -1, List.of());
        } catch (RuntimeException | LinkageError e) {
            warnings.add("jHardware CPU: " + shortError(e));
            return Facts.empty();
        }
    }

    private static Facts os(List<String> warnings) {
        try {
            OSInfo o = HardwareInfo.getOSInfo();
            if (o == null) return Facts.empty();
            String name = text(o.getName());
            String version = text(o.getVersion());
            String os = (name + " " + version).trim();
            return new Facts(text(o.getHostname()), os, "", "", "", 0, 0, 0, 0, 0,
                    0, 0, "", "", 0, "", "", "", nz(o.getUptimeSeconds()), List.of());
        } catch (RuntimeException | LinkageError e) {
            warnings.add("jHardware OS: " + shortError(e));
            return Facts.empty();
        }
    }

    private static Facts memory(List<String> warnings) {
        try {
            MemoryInfo m = HardwareInfo.getMemoryInfo();
            if (m == null) return Facts.empty();
            List<SystemSnapshot.MemoryModuleSample> modules = new ArrayList<>();
            for (MemoryModule module : m.getModules()) {
                modules.add(new SystemSnapshot.MemoryModuleSample(
                        text(module.getSlot()) .isBlank() ? "—" : text(module.getSlot()),
                        module.getSizeBytes() == null ? 0 : module.getSizeBytes() / (1024.0 * 1024.0 * 1024.0),
                        module.getSpeedMhz(), text(module.getType()), text(module.getManufacturer()),
                        text(module.getPartNumber())));
            }
            return new Facts("", "", "", "", "", 0, 0, 0, 0, 0,
                    nz(m.getTotalMemoryBytes()), nz(m.getSwapTotalBytes()),
                    "", "", 0, "", "", "", -1, List.copyOf(modules));
        } catch (RuntimeException | LinkageError e) {
            warnings.add("jHardware memory: " + shortError(e));
            return Facts.empty();
        }
    }

    private static Facts disk(String preferred, List<String> warnings) {
        try {
            StorageInfo storage = HardwareInfo.getStorageInfo();
            if (storage == null || storage.getDisks() == null || storage.getDisks().isEmpty()) {
                return Facts.empty();
            }
            DiskInfo chosen = null;
            String wanted = base(preferred);
            if (!wanted.isBlank()) {
                for (DiskInfo disk : storage.getDisks()) {
                    if (base(disk.getName()).equals(wanted)) {
                        chosen = disk;
                        break;
                    }
                }
            }
            if (chosen == null) {
                chosen = storage.getDisks().stream()
                        .max((a, b) -> Long.compare(nz(a.getSizeBytes()), nz(b.getSizeBytes())))
                        .orElse(storage.getDisks().get(0));
            }
            return new Facts("", "", "", "", "", 0, 0, 0, 0, 0, 0, 0,
                    text(chosen.getName()), text(chosen.getModel()), nz(chosen.getSizeBytes()),
                    "", "", "", -1, List.of());
        } catch (RuntimeException | LinkageError e) {
            warnings.add("jHardware storage: " + shortError(e));
            return Facts.empty();
        }
    }

    private static Facts network(String preferred, List<String> warnings) {
        try {
            NetworkInfo info = HardwareInfo.getNetworkInfo();
            if (info == null || info.getNetworkInterfaces() == null || info.getNetworkInterfaces().isEmpty()) {
                return Facts.empty();
            }
            NetworkInterfaceInfo chosen = null;
            if (preferred != null && !preferred.isBlank()) {
                for (NetworkInterfaceInfo nic : info.getNetworkInterfaces()) {
                    if (preferred.equals(nic.getName())) {
                        chosen = nic;
                        break;
                    }
                }
            }
            if (chosen == null) {
                for (NetworkInterfaceInfo nic : info.getNetworkInterfaces()) {
                    if (nic.getIpv4() != null && !nic.getIpv4().isBlank()
                            && !"lo".equals(nic.getName())) {
                        chosen = nic;
                        break;
                    }
                }
            }
            if (chosen == null) chosen = info.getNetworkInterfaces().get(0);
            return new Facts("", "", "", "", "", 0, 0, 0, 0, 0, 0, 0,
                    "", "", 0, text(chosen.getName()), text(chosen.getIpv4()),
                    text(chosen.getMacAddress()), -1, List.of());
        } catch (RuntimeException | LinkageError e) {
            warnings.add("jHardware network: " + shortError(e));
            return Facts.empty();
        }
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }

    private static long nz(Long value) {
        return value == null ? 0 : value;
    }

    private static int nz(Integer value) {
        return value == null ? 0 : value;
    }

    private static String first(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String base(String path) {
        if (path == null) return "";
        int slash = path.lastIndexOf('/');
        return (slash >= 0 ? path.substring(slash + 1) : path).trim().toLowerCase(Locale.ROOT);
    }

    private static String shortError(Throwable error) {
        String message = error.getMessage();
        return message == null || message.isBlank() ? error.getClass().getSimpleName() : message;
    }
}
