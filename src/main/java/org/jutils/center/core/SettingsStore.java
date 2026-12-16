package org.jutils.center.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Locale;
import java.util.Properties;

import org.jutils.center.i18n.Language;
import org.jutils.center.ui.Theme;

/** Local persistence of theme and CRT in $XDG_CONFIG_HOME/jUtilsCenter/settings.properties. */
public final class SettingsStore {

    private final Path directory;
    private final Path file;
    private final Properties props = new Properties();

    public SettingsStore() {
        this(configDirectory());
    }

    SettingsStore(Path directory) {
        this.directory = directory;
        this.file = directory.resolve("settings.properties");
        load();
    }

    private static Path configDirectory() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("win")) {
            String appData = System.getenv("APPDATA");
            Path base = appData != null && !appData.isBlank() && Path.of(appData).isAbsolute()
                    ? Path.of(appData)
                    : Path.of(System.getProperty("user.home"), "AppData", "Roaming");
            return base.resolve("jUtilsCenter");
        }
        if (os.contains("mac") || os.contains("darwin")) {
            return Path.of(System.getProperty("user.home"), "Library", "Application Support", "jUtilsCenter");
        }
        String xdg = System.getenv("XDG_CONFIG_HOME");
        Path base = xdg != null && !xdg.isBlank() && Path.of(xdg).isAbsolute()
                ? Path.of(xdg)
                : Path.of(System.getProperty("user.home"), ".config");
        return base.resolve("jUtilsCenter");
    }

    private void load() {
        if (Files.isSymbolicLink(directory) || Files.isSymbolicLink(file)) {
            log("SETTINGS_IGNORED_SYMLINK=" + file);
            return;
        }
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) {
            return;
        }
        try (InputStream in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
            props.load(in);
        } catch (IOException | RuntimeException e) {
            log("SETTINGS_READ_ERROR=" + e.getClass().getSimpleName());
        }
    }

    public Theme theme(Theme fallback) {
        String value = props.getProperty("theme");
        if (value == null) {
            return fallback;
        }
        try {
            return Theme.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    public boolean crt(boolean fallback) {
        String value = props.getProperty("crt");
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        return fallback;
    }

    public Language language(Language fallback) {
        return Language.fromCode(props.getProperty("language"), fallback);
    }

    public void saveLanguage(Language language) {
        props.setProperty("language", language.code());
        save();
    }

    public boolean privacy(boolean fallback) {
        String value = props.getProperty("privacy");
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        return fallback;
    }

    public void savePrivacy(boolean on) {
        props.setProperty("privacy", Boolean.toString(on));
        save();
    }

    public void saveTheme(Theme theme) {
        props.setProperty("theme", theme.name());
        save();
    }

    public void saveCrt(boolean on) {
        props.setProperty("crt", Boolean.toString(on));
        save();
    }

    private void save() {
        if (Files.isSymbolicLink(directory) || Files.isSymbolicLink(file)) {
            log("SETTINGS_REFUSED_SYMLINK=" + file);
            return;
        }
        Path tmp = null;
        try {
            Files.createDirectories(directory);
            setPermissions(directory, "rwx------");
            tmp = Files.createTempFile(directory, ".settings-", ".tmp");
            setPermissions(tmp, "rw-------");
            try (OutputStream out = Files.newOutputStream(tmp,
                    StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                props.store(out, "jUtils Center settings");
            }
            try {
                Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            setPermissions(file, "rw-------");
            setPermissions(directory, "rwx------");
        } catch (IOException | RuntimeException e) {
            log("SETTINGS_WRITE_ERROR=" + e.getClass().getSimpleName());
            if (tmp != null) {
                try {
                    Files.deleteIfExists(tmp);
                } catch (IOException ignored) {
                    // Nothing else to do.
                }
            }
        }
    }

    private static void setPermissions(Path path, String permissions) {
        try {
            Files.setPosixFilePermissions(path, PosixFilePermissions.fromString(permissions));
        } catch (IOException | UnsupportedOperationException ignored) {
            // Non-POSIX filesystems keep their platform defaults.
        }
    }

    private static void log(String message) {
        System.err.println(message);
    }
}
