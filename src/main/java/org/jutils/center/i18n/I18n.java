package org.jutils.center.i18n;

import java.text.MessageFormat;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.ResourceBundle;

/**
 * English is the default UI language. Add messages_xx.properties for other
 * locales and switch with I18n.setLocale(Locale).
 */
public final class I18n {

    private static final String BUNDLE = "org.jutils.center.i18n.messages";
    private static Locale locale = Locale.ENGLISH;
    private static ResourceBundle bundle = ResourceBundle.getBundle(BUNDLE, locale);

    private I18n() {
    }

    public static String get(String key) {
        try {
            return bundle.getString(key);
        } catch (MissingResourceException e) {
            System.err.println("I18N_MISSING_KEY=" + key);
            return "!" + key + "!";
        }
    }

    public static String format(String key, Object... args) {
        return MessageFormat.format(get(key), args);
    }

    public static void setLocale(Locale next) {
        locale = next == null ? Locale.ENGLISH : next;
        bundle = ResourceBundle.getBundle(BUNDLE, locale);
    }

    public static Locale locale() {
        return locale;
    }
}
