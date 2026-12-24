package org.jutils.center;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detects the monitor scale and sets glass.gtk.uiScale BEFORE
 * the JavaFX Application class is loaded. It must not reference any JavaFX class.
 */
public final class Scale {

    private static boolean configured;
    private static String value = "1.0";
    private static String source = "fallback";

    private Scale() {
    }

    public static synchronized void configure(String[] args) {
        if (configured) {
            return;
        }
        configured = true;

        String requested = null;
        for (String arg : args) {
            if (arg.startsWith("--scale=")) {
                requested = arg.substring("--scale=".length()).trim();
            }
        }

        String existing = System.getProperty("glass.gtk.uiScale");
        if (existing != null) {
            value = existing;
            source = "system-property";
            print();
            return;
        }

        String detected = null;
        if (requested != null && !requested.equalsIgnoreCase("auto")) {
            detected = normalizeScale(requested);
            source = detected == null ? "override-invalid" : "override";
            if (detected == null) {
                System.out.println("SCALE_OVERRIDE_INVALID=" + requested);
            }
        } else if (System.getenv("HYPRLAND_INSTANCE_SIGNATURE") != null) {
            detected = detectHyprlandScale();
            source = "hyprland";
        }
        if (detected == null) {
            detected = detectXftScale();
            source = "xft-dpi";
        }
        if (detected == null) {
            detected = "1.0";
            source = "fallback";
        }

        System.setProperty("glass.gtk.uiScale", detected);
        value = detected;
        print();
    }

    public static String value() {
        return value;
    }

    public static String source() {
        return source;
    }

    private static void print() {
        System.out.println("SCALE_VALUE=" + value);
        System.out.println("SCALE_SOURCE=" + source);
        System.out.flush();
    }

    private static String resolveTool(String name) {
        for (String dir : new String[]{"/usr/bin", "/bin", "/usr/local/bin"}) {
            java.nio.file.Path candidate = java.nio.file.Path.of(dir, name);
            if (java.nio.file.Files.isExecutable(candidate)) {
                return candidate.toString();
            }
        }
        return null;
    }

    private static String detectHyprlandScale() {
        try {
            String hyprctl = resolveTool("hyprctl");
            if (hyprctl == null) {
                return null;
            }
            Process p = new ProcessBuilder(hyprctl, "monitors").redirectErrorStream(true)
                    .redirectInput(ProcessBuilder.Redirect.from(new java.io.File("/dev/null"))).start();
            if (!p.waitFor(400, TimeUnit.MILLISECONDS)) {
                p.destroyForcibly();
                return null;
            }
            String out = new String(p.getInputStream().readNBytes(65536), StandardCharsets.UTF_8);
            String lastScale = null;
            for (String line : out.split("\\R")) {
                String t = line.trim();
                if (t.startsWith("scale:")) {
                    lastScale = t.substring("scale:".length()).trim();
                }
                if (t.equals("focused: yes") && lastScale != null) {
                    return normalizeScale(lastScale);
                }
            }
        } catch (Exception e) {
            System.out.println("SCALE_DETECT_ERROR=" + e);
        }
        return null;
    }

    private static String detectXftScale() {
        try {
            String xrdb = resolveTool("xrdb");
            if (xrdb == null) {
                return null;
            }
            Process p = new ProcessBuilder(xrdb, "-query").redirectErrorStream(true)
                    .redirectInput(ProcessBuilder.Redirect.from(new java.io.File("/dev/null"))).start();
            if (!p.waitFor(400, TimeUnit.MILLISECONDS)) {
                p.destroyForcibly();
                return null;
            }
            String out = new String(p.getInputStream().readNBytes(65536), StandardCharsets.UTF_8);
            Matcher m = Pattern.compile("Xft\\.dpi:\\s*([0-9.]+)").matcher(out);
            if (m.find()) {
                double dpi = Double.parseDouble(m.group(1));
                return normalizeScale(String.valueOf(dpi / 96.0));
            }
        } catch (Exception e) {
            System.out.println("SCALE_DETECT_ERROR=" + e);
        }
        return null;
    }

    private static String normalizeScale(String raw) {
        try {
            double v = Double.parseDouble(raw.replace(',', '.'));
            if (!Double.isFinite(v) || v < 0.5 || v > 4.0) {
                return null;
            }
            return String.format(Locale.ROOT, "%.2f", v);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
