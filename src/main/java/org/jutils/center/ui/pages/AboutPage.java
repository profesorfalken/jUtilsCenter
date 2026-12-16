package org.jutils.center.ui.pages;

import org.jutils.center.CenterApp;
import org.jutils.center.core.Privacy;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.i18n.I18n;
import org.jutils.center.ui.PageView;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** "About" tab of the System destination: machine identity and data sources. */
public final class AboutPage implements PageView {

    private final CenterApp app;
    private final VBox node = new VBox(14);
    private final Label appValue = value();
    private final Label versionValue = value();
    private final Label hostValue = value();
    private final Label osValue = value();
    private final Label cpuValue = value();
    private final Label coresValue = value();
    private final Label uptimeValue = value();
    private final Label javaValue = value();
    private final Label javafxValue = value();
    private final Label privacyValue = value();
    private final Label sourcesValue = value();

    public AboutPage(CenterApp app, SystemSnapshot snapshot) {
        this.app = app;
        node.getStyleClass().add("page");
        node.setMinWidth(0);
        appValue.setText("jUtils Center");
        versionValue.setText(version());
        javaValue.setText(System.getProperty("java.version", "—"));
        String fx = System.getProperty("javafx.version");
        javafxValue.setText(fx == null || fx.isBlank() ? "—" : fx);
        sourcesValue.setText("jHardware 1.2.0 · jProcesses 1.7.0 · jSensors 4.0.1 · OSHI 6.9.3");
        sourcesValue.setWrapText(true);

        VBox card = new VBox();
        card.getStyleClass().add("card");
        HBox head = new HBox(8,
                label("SYS", "card-index"),
                label(I18n.get("about.title"), "card-title"),
                spacer(),
                label(I18n.get("about.unit"), "card-unit"));
        head.getStyleClass().add("card-head");
        head.setAlignment(Pos.CENTER_LEFT);
        VBox body = new VBox(8,
                row(I18n.get("about.app"), appValue),
                row(I18n.get("about.version"), versionValue),
                row(I18n.get("about.host"), hostValue),
                row(I18n.get("about.os"), osValue),
                row(I18n.get("about.cpu"), cpuValue),
                row(I18n.get("about.cores"), coresValue),
                row(I18n.get("about.uptime"), uptimeValue),
                row(I18n.get("about.java"), javaValue),
                row(I18n.get("about.javafx"), javafxValue),
                row(I18n.get("about.privacy"), privacyValue),
                row(I18n.get("about.sources"), sourcesValue));
        body.setPadding(new Insets(12, 0, 0, 0));
        card.getChildren().addAll(head, body);
        card.setMaxWidth(860);
        node.getChildren().add(card);
        refresh(snapshot);
    }

    @Override
    public Node node() {
        return node;
    }

    @Override
    public void refresh(SystemSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        hostValue.setText(Privacy.value(snapshot.host(), app.privacyMode()));
        osValue.setText(snapshot.os() == null || snapshot.os().isBlank() ? "—" : snapshot.os());
        cpuValue.setText(snapshot.cpuModel() == null || snapshot.cpuModel().isBlank()
                ? "—" : snapshot.cpuModel());
        coresValue.setText(snapshot.physicalCores() + "P / " + snapshot.logicalCores() + "L");
        uptimeValue.setText(snapshot.uptime() == null || snapshot.uptime().isBlank()
                ? "—" : snapshot.uptime());
        privacyValue.setText(I18n.get(app.privacyMode() ? "settings.privacyOn" : "settings.privacyOff"));
    }

    private static String version() {
        Package pkg = AboutPage.class.getPackage();
        String v = pkg == null ? null : pkg.getImplementationVersion();
        return v == null || v.isBlank() ? "0.1.0-SNAPSHOT" : v;
    }

    private HBox row(String key, Label value) {
        Label k = label(key, "kv-key");
        k.setMinWidth(150);
        HBox row = new HBox(8, k, value);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Label value() {
        Label label = new Label("—");
        label.getStyleClass().add("kv-val");
        return label;
    }

    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }

    private static Region spacer() {
        Region region = new Region();
        HBox.setHgrow(region, javafx.scene.layout.Priority.ALWAYS);
        return region;
    }
}
