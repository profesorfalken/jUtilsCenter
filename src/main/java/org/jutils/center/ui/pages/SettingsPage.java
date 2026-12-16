package org.jutils.center.ui.pages;

import org.jutils.center.CenterApp;
import org.jutils.center.Scale;
import org.jutils.center.i18n.I18n;
import org.jutils.center.i18n.Language;
import org.jutils.center.i18n.UiText;
import org.jutils.center.ui.PageView;
import org.jutils.center.ui.Theme;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

public final class SettingsPage implements PageView {

    private final CenterApp app;
    private final VBox node;
    private final ComboBox<Theme> themeSelect;
    private final ComboBox<Language> languageSelect;
    private final ToggleButton privacy;

    public SettingsPage(CenterApp app) {
        this.app = app;
        node = new VBox(14);
        node.getStyleClass().add("page");
        node.setMinWidth(0);

        VBox card = card("SET", I18n.get("settings.title"), I18n.get("settings.unit"));
        VBox body = body();

        themeSelect = new ComboBox<>(FXCollections.observableArrayList(Theme.values()));
        themeSelect.getStyleClass().add("theme-select");
        themeSelect.setAccessibleText("Theme selector");
        themeSelect.setValue(app.theme());
        themeSelect.setOnAction(e -> {
            Theme selected = themeSelect.getValue();
            if (selected != null && selected != app.theme()) {
                app.applyTheme(selected);
            }
        });

        languageSelect = new ComboBox<>(FXCollections.observableArrayList(Language.values()));
        languageSelect.getStyleClass().add("theme-select");
        languageSelect.setAccessibleText(I18n.get("settings.language"));
        languageSelect.setValue(app.language());
        languageSelect.setOnAction(e -> {
            Language selected = languageSelect.getValue();
            if (selected != null) app.applyLanguage(selected);
        });

        privacy = new ToggleButton(I18n.get(app.privacyMode() ? "settings.privacyOn" : "settings.privacyOff"));
        privacy.getStyleClass().add("crt-toggle");
        privacy.setSelected(app.privacyMode());
        privacy.setOnAction(e -> {
            app.setPrivacyMode(privacy.isSelected());
            privacy.setText(I18n.get(privacy.isSelected() ? "settings.privacyOn" : "settings.privacyOff"));
        });

        body.getChildren().addAll(
                settingRow(I18n.get("settings.theme"), themeSelect),
                desc(I18n.get("settings.themeDesc")),
                settingRow(I18n.get("settings.language"), languageSelect),
                desc(I18n.get("settings.languageDesc")),
                settingRow(I18n.get("settings.privacy"), privacy),
                desc(I18n.get("settings.privacyDesc")),
                settingRow(I18n.get("settings.scale"),
                        label(Scale.value() + " / " + UiText.t(Scale.source()), "kv-val")));
        card.setMaxWidth(920);
        VBox.setVgrow(card, javafx.scene.layout.Priority.ALWAYS);
        card.getChildren().add(body);
        node.getChildren().add(card);
    }

    @Override
    public Node node() {
        return node;
    }

    @Override
    public void onShow() {
        sync(app.theme());
        privacy.setSelected(app.privacyMode());
    }

    public void sync(Theme theme) {
        if (themeSelect.getValue() != theme) {
            themeSelect.setValue(theme);
        }
        languageSelect.setValue(app.language());
    }

    private Label desc(String text) {
        Label l = label(text, "micro");
        l.setWrapText(true);
        l.setMaxWidth(760);
        l.setPadding(new Insets(0, 0, 4, 92));
        return l;
    }

    private HBox settingRow(String key, Node control) {
        Label k = label(key, "kv-key");
        k.setMinWidth(82);
        k.setLabelFor(control);
        control.setAccessibleText(key);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(10, k, spacer, control);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private VBox card(String index, String title, String unit) {
        VBox card = new VBox();
        card.getStyleClass().add("card");
        HBox head = new HBox(8,
                label(index, "card-index"),
                label(title, "card-title"),
                spacer(),
                label(unit, "card-unit"));
        head.getStyleClass().add("card-head");
        head.setAlignment(Pos.CENTER_LEFT);
        card.getChildren().add(head);
        return card;
    }

    private VBox body() {
        VBox body = new VBox(10);
        body.setPadding(new Insets(14, 0, 0, 0));
        return body;
    }

    private Region rule() {
        Region r = new Region();
        r.getStyleClass().add("rule");
        return r;
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private static Label label(String text, String style) {
        Label l = new Label(text);
        l.getStyleClass().add(style);
        return l;
    }
}
