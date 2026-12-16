package org.jutils.center.ui;

import org.jutils.center.i18n.I18n;

public enum PageId {
    OVERVIEW("01", "overview"),
    CPU("02", "cpu"),
    MEMORY("03", "memory"),
    STORAGE("04", "storage"),
    NETWORK("05", "network"),
    SENSORS("06", "sensors"),
    PROCESSES("07", "processes"),
    SOFTWARE("08", "software"),
    SECURITY("09", "security"),
    DIAGNOSTICS("10", "diagnostics"),
    SETTINGS("11", "settings");

    private final String number;
    private final String key;

    PageId(String number, String key) {
        this.number = number;
        this.key = key;
    }

    public String number() {
        return number;
    }

    /** Shortcut label shown in navigation: F1, F2 ... F11 (one per leaf page). */
    public String shortcut() {
        try {
            return "F" + Integer.parseInt(number);
        } catch (NumberFormatException e) {
            return "F" + (ordinal() + 1);
        }
    }

    public String key() {
        return key;
    }

    public String title() {
        return I18n.get("page." + key + ".title");
    }

    public String subtitle() {
        return I18n.get("page." + key + ".subtitle");
    }

    public String description() {
        return I18n.get("page." + key + ".description");
    }

}
