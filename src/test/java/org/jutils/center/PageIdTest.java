package org.jutils.center;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;
import org.jutils.center.ui.PageId;

class PageIdTest {

    @Test
    void exposesStableFKeyShortcuts() {
        assertEquals("F1", PageId.OVERVIEW.shortcut());
        assertEquals("F2", PageId.CPU.shortcut());
        assertEquals("F10", PageId.DIAGNOSTICS.shortcut());
        assertEquals("F11", PageId.SETTINGS.shortcut());
    }

    @Test
    void hasTranslatedMetadataForEveryPage() {
        for (PageId page : PageId.values()) {
            assertFalse(page.title().isBlank(), page.name());
            assertFalse(page.subtitle().isBlank(), page.name());
            assertFalse(page.description().isBlank(), page.name());
        }
    }
}
