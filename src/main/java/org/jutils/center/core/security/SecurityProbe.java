package org.jutils.center.core.security;

import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jutils.center.core.SystemSnapshot.SecurityCheck;
import org.jutils.center.core.process.CommandRunner;

/** Read-only security checks; no sudo, setuid helpers or changes. */
public final class SecurityProbe {

    private static final long TIMEOUT_MS = 2_000;
    private static final long UPDATES_TIMEOUT_MS = 2_500;

    private SecurityProbe() {
    }

    public static List<SecurityCheck> probe(List<String> warnings) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("linux")) {
            return List.of(
                    new SecurityCheck("Secure Boot", "N/A", "not applicable on this platform"),
                    new SecurityCheck("TPM", "N/A", "not applicable on this platform"),
                    new SecurityCheck("Firewall", "N/A", "not applicable on this platform"),
                    new SecurityCheck("SSH daemon", "N/A", "not applicable on this platform"),
                    new SecurityCheck("AppArmor", "N/A", "not applicable on this platform"),
                    new SecurityCheck("SELinux", "N/A", "not applicable on this platform"),
                    new SecurityCheck("ASLR", "N/A", "not applicable on this platform"),
                    new SecurityCheck("Disk encryption", "N/A", "not applicable on this platform"),
                    new SecurityCheck("Pending updates", "N/A", "not applicable on this platform"));
        }
        List<SecurityCheck> checks = new ArrayList<>();
        checks.add(secureBoot());
        checks.add(tpm());
        checks.add(firewall(warnings));
        checks.add(ssh(warnings));
        checks.add(appArmor());
        checks.add(selinux());
        checks.add(aslr());
        checks.add(encryption(warnings));
        checks.add(updates(warnings));
        return checks;
    }

    private static SecurityCheck secureBoot() {
        Path dir = Path.of("/sys/firmware/efi/efivars");
        if (!Files.isDirectory(dir)) {
            return new SecurityCheck("Secure Boot", "UNKNOWN", "EFI variables are not exposed");
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "SecureBoot-*")) {
            for (Path file : stream) {
                byte[] value = Files.readAllBytes(file);
                if (value.length >= 5) {
                    return value[4] == 1
                            ? new SecurityCheck("Secure Boot", "PASS", "enabled")
                            : new SecurityCheck("Secure Boot", "WARN", "disabled (hardening gap)");
                }
            }
            return new SecurityCheck("Secure Boot", "UNKNOWN", "SecureBoot variable not readable");
        } catch (IOException | RuntimeException e) {
            return new SecurityCheck("Secure Boot", "UNKNOWN", e.getClass().getSimpleName());
        }
    }

    private static SecurityCheck tpm() {
        if (Files.isDirectory(Path.of("/sys/class/tpm/tpm0"))) {
            return new SecurityCheck("TPM", "WARN", "tpm0 present; enabled/owned state not verified");
        }
        return new SecurityCheck("TPM", "N/A", "no TPM reported by this platform");
    }

    private static SecurityCheck firewall(List<String> warnings) {
        CommandRunner.Result ufwActive = run("systemctl", "is-active", "ufw");
        boolean ufwEnabled = read("/etc/ufw/ufw.conf").contains("ENABLED=yes");
        if (ufwActive.exitCode() == 0) {
            return firewallFrom(true, ufwEnabled, true);
        }
        if (ufwActive.timedOut() || ufwActive.exitCode() < 0) {
            warnings.add("security: ufw state could not be read");
        }
        CommandRunner.Result firewalld = run("systemctl", "is-active", "firewalld");
        if (firewalld.exitCode() == 0) {
            return new SecurityCheck("Firewall", "PASS", "firewalld active");
        }
        return firewallFrom(false, ufwEnabled, commandExists("ufw") || commandExists("firewall-cmd"));
    }

    static SecurityCheck firewallFrom(boolean active, boolean enabled, boolean installed) {
        if (active) return new SecurityCheck("Firewall", "PASS", "firewall unit active");
        if (enabled) return new SecurityCheck("Firewall", "WARN",
                "enabled in config but unit is not active");
        if (installed) return new SecurityCheck("Firewall", "WARN", "firewall installed but not active");
        return new SecurityCheck("Firewall", "UNKNOWN", "no readable firewall backend");
    }

    private static SecurityCheck ssh(List<String> warnings) {
        boolean binary = commandExists("sshd") || Files.exists(Path.of("/etc/ssh/sshd_config"));
        if (!binary) {
            return new SecurityCheck("SSH daemon", "PASS", "OpenSSH not installed");
        }
        CommandRunner.Result units = run("systemctl", "is-active",
                "sshd.service", "ssh.service", "sshd.socket", "ssh.socket");
        if (units.timedOut()) {
            warnings.add("security: SSH unit check timed out");
        }
        return sshFromUnitOutput(units.output(), units.timedOut(), listenerOnPort22(), sshProcessRunning());
    }

    static SecurityCheck sshFromUnitOutput(String output, boolean timedOut, boolean listener, boolean processRunning) {
        boolean known = false;
        boolean active = false;
        if (output != null) {
            for (String line : output.split("\\R")) {
                String t = line.trim().toLowerCase(Locale.ROOT);
                switch (t) {
                    case "active", "activating", "deactivating" -> {
                        active = true;
                        known = true;
                    }
                    case "inactive", "failed" -> known = true;
                    default -> {
                    }
                }
            }
        }
        if (active || listener || processRunning) {
            return new SecurityCheck("SSH daemon", "WARN", "SSH process/listener is active; review exposure");
        }
        if (timedOut || !known) {
            return new SecurityCheck("SSH daemon", "UNKNOWN", "could not determine SSH units");
        }
        return new SecurityCheck("SSH daemon", "PASS", "SSH is not active");
    }

    private static boolean sshProcessRunning() {
        try (java.util.stream.Stream<Path> processes = Files.list(Path.of("/proc"))) {
            for (Path process : processes.toList()) {
                String name = process.getFileName().toString();
                if (!name.chars().allMatch(Character::isDigit)) continue;
                if ("sshd".equals(read(process.resolve("comm").toString()))) return true;
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return false;
    }

    private static boolean listenerOnPort22() {
        for (String file : List.of("/proc/net/tcp", "/proc/net/tcp6")) {
            try {
                for (String line : Files.readAllLines(Path.of(file))) {
                    String[] f = line.trim().split("\\s+");
                    if (f.length < 4 || !"0A".equalsIgnoreCase(f[3])) {
                        continue;
                    }
                    String local = f[1];
                    int colon = local.lastIndexOf(':');
                    if (colon >= 0 && "0016".equalsIgnoreCase(local.substring(colon + 1))) {
                        return true;
                    }
                }
            } catch (IOException | RuntimeException ignored) {
            }
        }
        return false;
    }

    private static SecurityCheck appArmor() {
        String enabled = read("/sys/module/apparmor/parameters/enabled");
        if (enabled.isBlank()) return new SecurityCheck("AppArmor", "N/A", "module not exposed");
        return "Y".equalsIgnoreCase(enabled)
                ? new SecurityCheck("AppArmor", "PASS", "enabled")
                : new SecurityCheck("AppArmor", "WARN", "disabled");
    }

    private static SecurityCheck selinux() {
        String enforce = read("/sys/fs/selinux/enforce");
        if (enforce.isBlank()) return new SecurityCheck("SELinux", "N/A", "not mounted or not present");
        return "1".equals(enforce)
                ? new SecurityCheck("SELinux", "PASS", "enforcing")
                : new SecurityCheck("SELinux", "WARN", "permissive");
    }

    private static SecurityCheck aslr() {
        String value = read("/proc/sys/kernel/randomize_va_space");
        if (value.isBlank()) return new SecurityCheck("ASLR", "UNKNOWN", "not reported");
        return switch (value) {
            case "2" -> new SecurityCheck("ASLR", "PASS", "full randomization");
            case "1" -> new SecurityCheck("ASLR", "WARN", "partial randomization");
            case "0" -> new SecurityCheck("ASLR", "FAIL", "disabled");
            default -> new SecurityCheck("ASLR", "UNKNOWN", "unexpected value " + value);
        };
    }

    private static SecurityCheck encryption(List<String> warnings) {
        String source = run("findmnt", "-n", "-o", "SOURCE", "/").output().trim();
        if (source.isBlank() || source.startsWith("overlay") || source.startsWith("tmpfs")) {
            return new SecurityCheck("Disk encryption", "UNKNOWN", "root backing device not resolved");
        }
        String normalized = normalizeSource(source);
        String uuid = cryptUuid(normalized);
        if (uuid != null) {
            return new SecurityCheck("Disk encryption", "PASS", "root dm device UUID is CRYPT");
        }
        CommandRunner.Result result = run("lsblk", "-s", "-n", "-o", "TYPE", normalized);
        if (result.timedOut() || result.exitCode() < 0) {
            warnings.add("security: lsblk timed out");
            return new SecurityCheck("Disk encryption", "UNKNOWN", "root device could not be inspected");
        }
        if (hasCryptAncestor(result.output())) {
            return new SecurityCheck("Disk encryption", "PASS", "root device has a crypt ancestor");
        }
        if (result.exitCode() != 0 || result.output().isBlank()) {
            return new SecurityCheck("Disk encryption", "UNKNOWN", "root device could not be inspected");
        }
        return new SecurityCheck("Disk encryption", "WARN", "root is not encrypted");
    }

    private static SecurityCheck updates(List<String> warnings) {
        if (commandExists("pacman")) {
            CommandRunner.Result result = run(UPDATES_TIMEOUT_MS, "pacman", "-Qu");
            return updatesFrom(result.output(), result.exitCode(), result.timedOut(), result.truncated());
        }
        if (commandExists("apt")) {
            CommandRunner.Result result = run(UPDATES_TIMEOUT_MS, "apt", "list", "--upgradable");
            return aptUpdatesFrom(result.output(), result.exitCode(), result.timedOut(), result.truncated());
        }
        if (commandExists("dnf")) {
            CommandRunner.Result result = run(UPDATES_TIMEOUT_MS, "dnf", "check-update", "--quiet");
            return dnfUpdatesFrom(result.output(), result.exitCode(), result.timedOut(), result.truncated());
        }
        return new SecurityCheck("Pending updates", "UNKNOWN", "package manager not supported");
    }

    static SecurityCheck aptUpdatesFrom(String output, int exitCode, boolean timedOut, boolean truncated) {
        if (timedOut || truncated || exitCode != 0) {
            return new SecurityCheck("Pending updates", "UNKNOWN", "apt list --upgradable failed");
        }
        long count = output == null ? 0 : output.lines().filter(line -> line.contains("upgradable from")).count();
        if (count == 0) {
            return new SecurityCheck("Pending updates", "PASS", "no updates reported");
        }
        return new SecurityCheck("Pending updates", "WARN", count + " package(s) pending");
    }

    static SecurityCheck dnfUpdatesFrom(String output, int exitCode, boolean timedOut, boolean truncated) {
        if (timedOut || truncated || exitCode < 0 || (exitCode != 0 && exitCode != 100)) {
            return new SecurityCheck("Pending updates", "UNKNOWN", "dnf check-update failed");
        }
        if (exitCode == 0) {
            return new SecurityCheck("Pending updates", "PASS", "no updates reported");
        }
        long count = output == null ? 0 : output.lines()
                .filter(line -> line.trim().split("\s+").length >= 3)
                .filter(line -> !line.startsWith("["))
                .count();
        if (count == 0) {
            return new SecurityCheck("Pending updates", "UNKNOWN", "dnf check-update output not parsed");
        }
        return new SecurityCheck("Pending updates", "WARN", count + " package(s) pending");
    }

    static SecurityCheck updatesFrom(String output, int exitCode, boolean timedOut, boolean truncated) {
        if (timedOut || exitCode < 0) {
            return new SecurityCheck("Pending updates", "UNKNOWN", "pacman -Qu timed out");
        }
        String value = output == null ? "" : output.trim();
        if (truncated || (exitCode != 0 && exitCode != 1)) {
            return new SecurityCheck("Pending updates", "UNKNOWN", "pacman -Qu failed");
        }
        if (value.toLowerCase(Locale.ROOT).startsWith("error")) {
            return new SecurityCheck("Pending updates", "UNKNOWN", "pacman -Qu failed");
        }
        if (value.isBlank()) {
            return new SecurityCheck("Pending updates", "PASS", "no updates reported");
        }
        long count = value.lines().filter(line -> !line.isBlank()).count();
        return new SecurityCheck("Pending updates", "WARN", count + " package(s) pending");
    }

    static boolean hasCryptAncestor(String output) {
        if (output == null) return false;
        return output.lines().map(String::trim).anyMatch("crypt"::equalsIgnoreCase);
    }

    private static String normalizeSource(String source) {
        String value = source.trim();
        int bracket = value.indexOf('[');
        if (bracket >= 0) value = value.substring(0, bracket);
        return value;
    }

    private static String cryptUuid(String source) {
        if (!source.startsWith("/dev/mapper/")) return null;
        String mapper = source.substring("/dev/mapper/".length());
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(Path.of("/sys/class/block"), "dm-*")) {
            for (Path block : stream) {
                if (!mapper.equals(read(block.resolve("dm/name").toString()))) continue;
                String uuid = read(block.resolve("dm/uuid").toString());
                if (uuid.toUpperCase(Locale.ROOT).startsWith("CRYPT-")) return uuid;
            }
        } catch (IOException | RuntimeException ignored) {
        }
        return null;
    }

    private static CommandRunner.Result run(String... command) {
        return run(TIMEOUT_MS, command);
    }

    private static CommandRunner.Result run(long timeoutMs, String... command) {
        return CommandRunner.run(timeoutMs, command);
    }

    private static boolean commandExists(String command) {
        String path = System.getenv("PATH");
        if (path == null) return false;
        for (String dir : path.split(File.pathSeparator)) {
            if (dir == null || dir.isBlank() || !Path.of(dir).isAbsolute()) continue;
            if (Files.isExecutable(Path.of(dir, command))) return true;
        }
        return false;
    }

    private static String read(String path) {
        try {
            return Files.readString(Path.of(path)).trim();
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }
}
