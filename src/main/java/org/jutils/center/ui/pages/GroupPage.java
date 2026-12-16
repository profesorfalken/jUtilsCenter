package org.jutils.center.ui.pages;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import org.jutils.center.CenterApp;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.ui.PageView;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Tab host for grouped destinations (IA phase 1): a single navigation
 * entry with several interchangeable child pages. Child PageId routes
 * are unchanged (F-keys, --page=, verdict targets); only the container changes.
 */
public final class GroupPage implements PageView {

    public record Tab(String key, String label, Supplier<PageView> factory) {
    }

    private final CenterApp app;
    private final VBox node = new VBox(14);
    private final StackPane slot = new StackPane();
    private final Map<String, Tab> tabs = new LinkedHashMap<>();
    private final Map<String, PageView> created = new LinkedHashMap<>();
    private final Map<String, ToggleButton> tabButtons = new LinkedHashMap<>();
    private final ToggleGroup toggleGroup = new ToggleGroup();
    private String activeKey;
    private PageView active;
    private boolean shown;

    public GroupPage(CenterApp app, java.util.List<Tab> tabList, String defaultKey) {
        this.app = app;
        node.getStyleClass().add("page");
        node.setMinWidth(0);
        HBox tabBar = new HBox(8);
        tabBar.getStyleClass().add("group-tabs");
        tabBar.setAlignment(Pos.CENTER_LEFT);
        for (Tab tab : tabList) {
            tabs.put(tab.key(), tab);
            ToggleButton button = new ToggleButton(tab.label());
            button.getStyleClass().addAll("btn", "group-tab");
            button.setToggleGroup(toggleGroup);
            button.setOnAction(e -> select(tab.key()));
            tabButtons.put(tab.key(), button);
            tabBar.getChildren().add(button);
        }
        VBox.setVgrow(slot, javafx.scene.layout.Priority.ALWAYS);
        node.getChildren().addAll(tabBar, slot);
        select(defaultKey);
    }

    public void select(String key) {
        if (key == null || key.equals(activeKey) || !tabs.containsKey(key)) {
            return;
        }
        Tab tab = tabs.get(key);
        PageView next = created.computeIfAbsent(key, k -> tab.factory().get());
        if (shown && active != null && active != next) {
            active.onHide();
        }
        active = next;
        activeKey = key;
        ToggleButton button = tabButtons.get(key);
        if (button != null) {
            button.setSelected(true);
        }
        slot.getChildren().setAll(next.node());
        app.onGroupTabChanged(this, key, next);
        if (shown) {
            next.onShow();
            next.refresh(app.currentSnapshot());
        }
    }

    public PageView activePage() {
        return active;
    }

    public String activeKey() {
        return activeKey;
    }

    @Override
    public Node node() {
        return node;
    }

    @Override
    public void refresh(SystemSnapshot snapshot) {
        if (active != null) {
            active.refresh(snapshot);
        }
    }

    @Override
    public void refreshFreshness() {
        if (active != null) {
            active.refreshFreshness();
        }
    }

    @Override
    public void onShow() {
        if (!shown) {
            shown = true;
            if (active != null) {
                active.onShow();
            }
        }
    }

    @Override
    public void onHide() {
        if (shown) {
            shown = false;
            if (active != null) {
                active.onHide();
            }
        }
    }

    @Override
    public boolean fillViewport() {
        return active != null && active.fillViewport();
    }
}
