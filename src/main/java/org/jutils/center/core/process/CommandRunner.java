package org.jutils.center.core.process;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Runs read-only commands with timeout, bounded output and a sanitized PATH. */
public final class CommandRunner {

    public record Result(int exitCode, String output, boolean timedOut, boolean truncated) {
        public static Result timeout() {
            return new Result(-1, "", true, false);
        }
    }

    private CommandRunner() {
    }

    public static Result run(long timeoutMs, String... command) {
        List<String> resolved = resolve(command);
        if (resolved == null) {
            return new Result(-1, "", false, false);
        }
        Process process = null;
        try {
            ProcessBuilder builder = new ProcessBuilder(resolved);
            Map<String, String> env = builder.environment();
            env.put("LC_ALL", "C");
            env.put("LANG", "C");
            process = builder.redirectErrorStream(true).start();
            try {
                process.getOutputStream().close();
            } catch (IOException ignored) {
            }
            final Process running = process;
            AtomicReference<String> captured = new AtomicReference<>("");
            Thread reader = new Thread(() -> captured.set(read(running.getInputStream())), "jutils-cmd-reader");
            reader.setDaemon(true);
            reader.start();
            boolean finished = process.waitFor(timeoutMs, TimeUnit.MILLISECONDS);
            if (!finished) {
                killTree(process);
                closeQuietly(process.getInputStream());
                reader.join(300);
                return Result.timeout();
            }
            reader.join(500);
            if (reader.isAlive()) {
                closeQuietly(process.getInputStream());
                reader.join(300);
            }
            if (reader.isAlive()) {
                return new Result(-1, "", false, true);
            }
            String output = captured.get();
            return new Result(process.exitValue(), output, false, output.endsWith("\n[truncated]"));
        } catch (Exception e) {
            if (process != null) {
                killTree(process);
            }
            return new Result(-1, "", false, false);
        }
    }

    private static List<String> resolve(String... command) {
        if (command == null || command.length == 0) {
            return null;
        }
        String executable = command[0];
        if (executable == null || executable.isBlank()) {
            return null;
        }
        List<String> result = new ArrayList<>();
        if (executable.contains(File.separator)) {
            Path path = Path.of(executable);
            if (!path.isAbsolute() || !Files.isExecutable(path)) {
                return null;
            }
            result.add(path.toString());
        } else {
            String path = System.getenv("PATH");
            if (path == null) {
                return null;
            }
            String found = null;
            for (String dir : path.split(File.pathSeparator)) {
                if (dir == null || dir.isBlank() || !Path.of(dir).isAbsolute()) {
                    continue;
                }
                Path candidate = Path.of(dir, executable);
                if (Files.isExecutable(candidate)) {
                    found = candidate.toString();
                    break;
                }
            }
            if (found == null) {
                return null;
            }
            result.add(found);
        }
        for (int i = 1; i < command.length; i++) {
            result.add(command[i]);
        }
        return result;
    }

    private static void killTree(Process process) {
        try {
            process.toHandle().descendants().forEach(handle -> {
                try {
                    handle.destroyForcibly();
                } catch (Exception ignored) {
                }
            });
        } catch (Exception ignored) {
        }
        try {
            process.destroyForcibly();
        } catch (Exception ignored) {
        }
    }

    private static void closeQuietly(InputStream input) {
        try {
            input.close();
        } catch (Exception ignored) {
        }
    }

    private static String read(InputStream input) {
        final int limit = 256 * 1024;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = input) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(buffer)) >= 0) {
                int keep = Math.min(read, Math.max(0, limit - total));
                if (keep > 0) {
                    out.write(buffer, 0, keep);
                    total += keep;
                }
                if (total >= limit) {
                    while (in.read(buffer) >= 0) {
                        // Drain so the process cannot block on a full pipe.
                    }
                    out.write("\n[truncated]".getBytes(StandardCharsets.UTF_8));
                    break;
                }
            }
            return out.toString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            return out.toString(StandardCharsets.UTF_8);
        }
    }
}
