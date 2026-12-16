package org.jutils.center.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.jutils.center.i18n.Language;
import org.jutils.center.ui.Theme;

class SettingsStoreTest {

    @TempDir
    Path dir;

    @Test
    void savesAndReloadsThemeAndCrt() {
        SettingsStore store = new SettingsStore(dir);
        store.saveTheme(Theme.SIGNAL);
        store.saveCrt(false);

        SettingsStore reloaded = new SettingsStore(dir);
        assertEquals(Theme.SIGNAL, reloaded.theme(Theme.COMMAND));
        assertFalse(reloaded.crt(true));
        assertTrue(Files.isRegularFile(dir.resolve("settings.properties")));
    }

    @Test
    void savesLanguage() {
        SettingsStore store = new SettingsStore(dir);
        store.saveLanguage(Language.SPANISH);
        assertEquals(Language.SPANISH, new SettingsStore(dir).language(Language.ENGLISH));
    }

    @Test
    void invalidValuesFallBackToDefaults() throws Exception {
        Files.writeString(dir.resolve("settings.properties"), "theme=signal\ncrt=yes\n");
        SettingsStore store = new SettingsStore(dir);
        assertEquals(Theme.SIGNAL, store.theme(Theme.COMMAND));
        assertTrue(store.crt(true));
    }

    @Test
    void savesPrivacy() {
        SettingsStore store = new SettingsStore(dir);
        store.savePrivacy(true);
        assertTrue(new SettingsStore(dir).privacy(false));
    }

    @Test
    void malformedUnicodeDoesNotBreakStartup() throws Exception {
        Files.writeString(dir.resolve("settings.properties"), "theme=\\uZZZZ\n");
        SettingsStore store = new SettingsStore(dir);
        assertEquals(Theme.COMMAND, store.theme(Theme.COMMAND));
    }

    @Test
    void refusesToWriteThroughSymlink() throws Exception {
        Assumptions.assumeFalse(System.getProperty("os.name", "").toLowerCase().contains("win"),
                "symlink creation needs privileges on Windows");
        Path victim = dir.resolve("victim.txt");
        Files.writeString(victim, "do not touch");
        Path settings = dir.resolve("settings.properties");
        Files.createSymbolicLink(settings, victim);

        new SettingsStore(dir).saveTheme(Theme.SIGNAL);

        assertEquals("do not touch", Files.readString(victim));
        assertTrue(Files.isSymbolicLink(settings));
    }
}
