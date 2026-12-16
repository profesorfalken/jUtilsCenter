package org.jutils.center.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class UiTextTest {

    @Test
    void translatesKnownPageLabels() {
        I18n.setLocale(Locale.forLanguageTag("es"));
        assertEquals("MEMORIA / USO", UiText.t("MEMORY / USE"));
        assertEquals("Abrir Seguridad (F9)", UiText.t("Open Security (F9)"));
        assertEquals("COMPROBANDO", UiText.t("CHECKING"));
    }

    @Test
    void unknownTextStaysEnglish() {
        I18n.setLocale(Locale.forLanguageTag("es"));
        assertEquals("demo-workstation", UiText.t("demo-workstation"));
    }

    @Test
    void uiTsvHasNoDuplicateKeys() throws Exception {
        java.util.Set<String> keys = new java.util.HashSet<>();
        java.util.List<String> duplicates = new java.util.ArrayList<>();
        try (var in = getClass().getResourceAsStream("/org/jutils/center/i18n/ui-es.tsv");
             var reader = new java.io.BufferedReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String key = line.split("\t", 2)[0];
                if (!keys.add(key)) duplicates.add(key);
            }
        }
        assertEquals(java.util.List.of(), duplicates);
    }

    @AfterEach
    void reset() {
        I18n.setLocale(Locale.ENGLISH);
    }

    @Test
    void translatesHealthReasonsAndChipGrammar() {
        I18n.setLocale(Locale.forLanguageTag("es"));
        assertEquals("Memoria 90% usado", UiText.t("Memory 90% used"));
        assertEquals("RENDIMIENTO EN VIGILANCIA", UiText.t("PERFORMANCE WATCH"));
        assertEquals("SEGURIDAD EN REVISIÓN", UiText.t("SECURITY REVIEW"));
        assertEquals("Datos: 2 aviso(s) del colector", UiText.t("Data: 2 collector warning(s)"));
    }
}
