package org.jutils.center.core;

/** Redaction for privacy mode: it does not alter snapshot data. */
public final class Privacy {

    private Privacy() {
    }

    public static String value(String value, boolean enabled) {
        if (!enabled || value == null || value.isBlank() || "—".equals(value)) {
            return value;
        }
        return "•••";
    }

    /** Replaces home path, java.home and user name occurrences inside free text (warnings/errors). */
    public static String scrub(String text, boolean enabled) {
        if (!enabled || text == null || text.isBlank()) {
            return text;
        }
        String out = text;
        String home = System.getProperty("user.home");
        if (home != null && home.length() > 1) {
            out = out.replace(home, "\u2022\u2022\u2022");
        }
        String javaHome = System.getProperty("java.home");
        if (javaHome != null && javaHome.length() > 1) {
            out = out.replace(javaHome, "\u2022\u2022\u2022");
        }
        String user = System.getProperty("user.name");
        if (user != null && user.length() > 2) {
            out = out.replace(user, "\u2022\u2022\u2022");
        }
        return out;
    }

    public static String command(String value, boolean enabled) {
        if (!enabled || value == null || value.isBlank()) {
            return value;
        }
        String first = value.trim().split("\\s+", 2)[0];
        int slash = first.lastIndexOf('/');
        String exe = slash >= 0 ? first.substring(slash + 1) : first;
        return exe + " … [redacted]";
    }
}
