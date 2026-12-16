package org.jutils.center.core;

import java.util.Locale;

/** Selects the real collector; OSHI is the portable backend by default. */
public final class CollectorFactory {

    private CollectorFactory() {
    }

    public static Collector create(boolean mock) {
        if (mock) {
            return new MockCollector();
        }
        try {
            return new OshiCollector();
        } catch (RuntimeException | LinkageError e) {
            throw new IllegalStateException("No se pudo inicializar OSHI: " + e, e);
        }
    }

    public static boolean isLinux() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("linux");
    }

    public static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }

    public static boolean isMac() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        return os.contains("mac") || os.contains("darwin");
    }
}
