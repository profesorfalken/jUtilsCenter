package org.jutils.center;

public final class CenterBootstrap {

    private CenterBootstrap() {
    }

    public static void main(String[] args) {
        for (String arg : args) {
            if ("--help".equals(arg) || "-h".equals(arg)) {
                System.out.println("jUtils Center 0.3.1");
                System.out.println("Usage: jutils-center [--theme=command|signal] [--mock]");
                System.out.println("                    [--page=overview|cpu|memory|storage|network|sensors|processes|software|security|diagnostics|settings]");
                System.out.println("                    [--fullscreen] [--scale=1.25] [--auto-exit=0]");
                return;
            }
            if ("--version".equals(arg)) {
                System.out.println("jUtils Center 0.3.1");
                return;
            }
        }
        String osName = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        boolean linux = osName.contains("linux");
        if (linux) {
            String display = System.getenv("DISPLAY");
            if (display == null || display.isBlank()) {
                System.err.println("jUtils Center requires an X11/XWayland display (DISPLAY) on Linux.");
                System.err.println("This JavaFX build does not run on native Wayland yet.");
                System.exit(1);
            }
            Scale.configure(args);
        }
        CenterApp.main(args);
    }
}
