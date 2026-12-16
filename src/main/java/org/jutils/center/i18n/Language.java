package org.jutils.center.i18n;

import java.util.Locale;

/** Bundled UI languages; collector technical texts are not translated. */
public enum Language {
    ENGLISH("en", "English", Locale.ENGLISH),
    SPANISH("es", "Español", Locale.forLanguageTag("es"));

    private final String code;
    private final String label;
    private final Locale locale;

    Language(String code, String label, Locale locale) {
        this.code = code;
        this.label = label;
        this.locale = locale;
    }

    public String code() {
        return code;
    }

    public String label() {
        return label;
    }

    public Locale locale() {
        return locale;
    }

    @Override
    public String toString() {
        return label;
    }

    public static Language fromCode(String value, Language fallback) {
        if (value == null) return fallback;
        for (Language language : values()) {
            if (language.code.equalsIgnoreCase(value.trim()) || language.name().equalsIgnoreCase(value.trim())) {
                return language;
            }
        }
        return fallback;
    }
}
