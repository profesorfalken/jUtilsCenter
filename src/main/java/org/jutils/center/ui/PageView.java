package org.jutils.center.ui;

import org.jutils.center.core.SystemSnapshot;

import javafx.scene.Node;

/** Minimal page lifecycle: node, show/hide and refresh. */
public interface PageView {

    Node node();

    default void onShow() {
    }

    default void onHide() {
    }

    default void refresh(SystemSnapshot snapshot) {
    }

    default void refreshFreshness() {
    }

    /** Table pages: fill the viewport without page scrolling (one scroll per view). */
    default boolean fillViewport() {
        return false;
    }

    default void setTheme(org.jutils.center.ui.Theme theme) {
    }
}
