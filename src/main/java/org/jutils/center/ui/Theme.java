package org.jutils.center.ui;

import org.jutils.center.i18n.I18n;

public enum Theme {
    COMMAND("COMMAND", "theme-command", "theme.command"),
    SIGNAL("SIGNAL", "theme-signal", "theme.signal");

    private final String displayName;
    private final String styleClass;
    private final String taglineKey;

    Theme(String displayName, String styleClass, String taglineKey) {
        this.displayName = displayName;
        this.styleClass = styleClass;
        this.taglineKey = taglineKey;
    }

    public String displayName() {
        return displayName;
    }

    public String styleClass() {
        return styleClass;
    }

    public String tagline() {
        return I18n.get(taglineKey);
    }

    @Override
    public String toString() {
        return displayName;
    }
}
