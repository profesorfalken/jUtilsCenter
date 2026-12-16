package org.jutils.center;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.jutils.center.i18n.I18n;
import org.jutils.center.ui.PageId;
import org.jutils.center.ui.Theme;

class I18nTest {

    @Test
    void everyThemeAndPageKeyExists() {
        for (Theme theme : Theme.values()) {
            assertFalse(theme.tagline().isBlank(), theme.name());
            assertFalse(theme.tagline().startsWith("!"), theme.name());
        }
        for (PageId page : PageId.values()) {
            assertFalse(page.title().startsWith("!"), page.name());
            assertFalse(page.subtitle().startsWith("!"), page.name());
            assertFalse(page.description().startsWith("!"), page.name());
        }
    }

    @Test
    void missingKeyReturnsMarkerInsteadOfThrowing() {
        assertEquals("!does.not.exist!", I18n.get("does.not.exist"));
    }

    @Test
    void spanishBundleCoversEveryEnglishKey() throws Exception {
        java.util.Properties en = new java.util.Properties();
        try (var in = getClass().getResourceAsStream("/org/jutils/center/i18n/messages.properties")) {
            en.load(in);
        }
        java.util.Properties es = new java.util.Properties();
        try (var in = getClass().getResourceAsStream("/org/jutils/center/i18n/messages_es.properties")) {
            es.load(in);
        }
        java.util.Set<String> missing = new java.util.TreeSet<>(en.stringPropertyNames());
        missing.removeAll(es.stringPropertyNames());
        assertTrue(missing.isEmpty(), "missing Spanish keys: " + missing);
    }

    @Test
    void spanishBundleHasPageChrome() {
        I18n.setLocale(Locale.forLanguageTag("es"));
        assertFalse(I18n.get("page.overview.title").startsWith("!"));
        assertEquals("Resumen", I18n.get("page.overview.title"));
        assertFalse(I18n.get("settings.language").startsWith("!"));
    }

    @AfterEach
    void resetLocale() {
        I18n.setLocale(Locale.ENGLISH);
    }
}
