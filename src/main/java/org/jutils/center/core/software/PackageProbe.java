package org.jutils.center.core.software;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import org.jutils.center.core.process.CommandRunner;

/** Count of installed packages and pending updates, unprivileged. */
public final class PackageProbe {

    private PackageProbe() {
    }

    public record Result(String manager, int installed, int pending) {
        public static Result unknown() {
            return new Result("", -1, -1);
        }
    }

    public static Result probe(List<String> warnings) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("linux")) {
            return Result.unknown();
        }
        if (commandExists("pacman")) {
            CommandRunner.Result installed = CommandRunner.run(2_000, "pacman", "-Q");
            if (installed.timedOut() || installed.exitCode() != 0) {
                warnings.add("package probe: pacman -Q failed");
                return Result.unknown();
            }
            CommandRunner.Result pending = CommandRunner.run(2_000, "pacman", "-Qu");
            if (pending.timedOut() || pending.truncated()
                    || (pending.exitCode() != 0 && pending.exitCode() != 1)) {
                warnings.add("package probe: pacman -Qu failed");
                return new Result("pacman", count(installed.output()), -1);
            }
            return new Result("pacman", count(installed.output()), count(pending.output()));
        }
        if (commandExists("dpkg-query")) {
            CommandRunner.Result installed = CommandRunner.run(2_000, "dpkg-query", "-W", "-f=${binary:Package}\\n");
            if (installed.timedOut() || installed.exitCode() != 0) {
                warnings.add("package probe: dpkg-query failed");
                return Result.unknown();
            }
            return new Result("dpkg", count(installed.output()), -1);
        }
        if (commandExists("rpm")) {
            CommandRunner.Result installed = CommandRunner.run(2_000, "rpm", "-qa");
            if (installed.timedOut() || installed.exitCode() != 0) {
                warnings.add("package probe: rpm failed");
                return Result.unknown();
            }
            return new Result("rpm", count(installed.output()), -1);
        }
        return Result.unknown();
    }

    private static int count(String output) {
        return (int) output.lines().filter(line -> !line.isBlank()).count();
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
}
