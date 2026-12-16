package org.jutils.center.ui.pages;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.jutils.center.CenterApp;
import org.jutils.center.core.Privacy;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.core.SystemSnapshot.SoftwareInfo;
import org.jutils.center.i18n.I18n;
import org.jutils.center.ui.PageView;
import org.jutils.center.ui.layout.KpiRow;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Software: OS, kernel, Java runtime and system packages. */
public final class SoftwarePage implements PageView {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private final VBox node = new VBox(14);
    private final Label updated = new Label();
    private final InfoCard osCard = new InfoCard("OPERATING SYSTEM", "");
    private final InfoCard kernelCard = new InfoCard("KERNEL", "");
    private final InfoCard javaCard = new InfoCard("JAVA", "");
    private final InfoCard packagesCard = new InfoCard("PACKAGES", "");
    private final Label familyValue = valueLabel();
    private final Label versionValue = valueLabel();
    private final Label buildValue = valueLabel();
    private final Label kernelValue = valueLabel();
    private final Label archValue = valueLabel();
    private final Label javaVersionValue = valueLabel();
    private final Label javaVendorValue = valueLabel();
    private final CenterApp app;
    private final Label javaHomeValue = valueLabel();
    private final Label packageManagerValue = valueLabel();
    private final Label packageCountValue = valueLabel();
    private final Label pendingValue = valueLabel();
    private final Button recheck;
    private boolean softwareBusy;
    private java.time.Instant softwareBaseline;
    private java.time.Instant softwareBusyAt;
    private boolean softwareTimedOut;
    private java.time.Instant softwareLastChecked;

    public SoftwarePage(CenterApp app, SystemSnapshot snapshot) {
        this.app = app;
        node.getStyleClass().add("page");
        node.setMinWidth(0);
        Label title = new Label("INVENTORY");
        title.getStyleClass().add("cpu-live-title");
        updated.getStyleClass().add("micro");
        recheck = new Button(I18n.get("security.recheck"));
        recheck.getStyleClass().add("btn");
        recheck.setOnAction(e -> {
            softwareBusy = true;
            softwareBaseline = softwareLastChecked;
            softwareBusyAt = java.time.Instant.now();
            softwareTimedOut = false;
            recheck.setDisable(true);
            updated.setText(org.jutils.center.i18n.UiText.t("CHECKING\u2026"));
            app.recheckSecurity();
        });
        FlowPane titleRow = new FlowPane(10, 8, title, updated, recheck);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        titleRow.prefWrapLengthProperty().bind(node.widthProperty());
        javafx.scene.text.Text subtitleText = new javafx.scene.text.Text("Operating system, kernel, Java runtime and packages.");
        subtitleText.getStyleClass().add("mono");
        javafx.scene.text.TextFlow subtitle = new javafx.scene.text.TextFlow(subtitleText);
        subtitle.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(240, node.widthProperty().subtract(48)));

        KpiRow kpis = new KpiRow(osCard, kernelCard, javaCard, packagesCard);

        VBox details = card("SYSTEM DETAIL", "OSHI");
        VBox detailsBody = body();
        detailsBody.getChildren().addAll(
                row("FAMILY", familyValue), row("VERSION", versionValue), row("BUILD", buildValue),
                row("KERNEL", kernelValue), row("ARCH", archValue),
                row("PACKAGE MANAGER", packageManagerValue), row("INSTALLED", packageCountValue),
                row("PENDING UPDATES", pendingValue),
                row("JAVA VERSION", javaVersionValue), row("JAVA VENDOR", javaVendorValue),
                row("JAVA HOME", javaHomeValue));
        VBox.setVgrow(details, Priority.ALWAYS);
        details.getChildren().add(detailsBody);

        javafx.scene.text.Text noteText = new javafx.scene.text.Text("Package counts come from pacman where available; pending updates are probed "
                + "via pacman, apt or dnf (see Security). An unknown value means the probe could not read it, "
                + "not that it is zero.");
        javafx.scene.text.TextFlow note = new javafx.scene.text.TextFlow(noteText);
        noteText.getStyleClass().add("micro");
        note.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(240, node.widthProperty().subtract(48)));

        node.getChildren().addAll(titleRow, subtitle, kpis, details, note);
                refresh(snapshot);
    }

    @Override
    public Node node() {
        return node;
    }

    @Override
    public void refreshFreshness() {
        if (softwareBusy && softwareBusyAt != null
                && java.time.Duration.between(softwareBusyAt, java.time.Instant.now()).toSeconds() > 17) {
            softwareBusy = false;
            softwareBusyAt = null;
            softwareTimedOut = true;
            recheck.setDisable(false);
            updated.setText("ERROR \u2014 "
                    + (softwareLastChecked == null ? "\u2014" : TIME.format(softwareLastChecked)));
        }
    }

    @Override
    public void refresh(SystemSnapshot s) {
        boolean probeFailed = s.warnings().stream().anyMatch(
                w -> w.contains("software probe"));
        if (softwareBusy && softwareBusyAt != null
                && java.time.Duration.between(softwareBusyAt, java.time.Instant.now()).toSeconds() > 17) {
            softwareBusy = false;
            softwareBusyAt = null;
            recheck.setDisable(false);
            probeFailed = true;
            softwareTimedOut = true;
        }
        if (softwareTimedOut) {
            if (s.softwareCheckedAt() != null
                    && !s.softwareCheckedAt().equals(softwareBaseline)) {
                softwareTimedOut = false;
                probeFailed = s.warnings().stream().anyMatch(
                        w -> w.contains("software probe"));
            } else {
                probeFailed = true;
            }
        }
        if (s.softwareCheckedAt() != null) {
            softwareLastChecked = s.softwareCheckedAt();
        }
        if (softwareBusy) {
            if (probeFailed || (s.softwareCheckedAt() != null
                    && !s.softwareCheckedAt().equals(softwareBaseline))) {
                softwareBusy = false;
                softwareBusyAt = null;
                recheck.setDisable(false);
            } else {
                recheck.setDisable(true);
            }
        }
        updated.setText(softwareBusy
                ? org.jutils.center.i18n.UiText.t("CHECKING\u2026")
                : (probeFailed
                        ? "ERROR \u2014 " + (s.softwareCheckedAt() == null ? "\u2014" : TIME.format(s.softwareCheckedAt()))
                        : "CHECKED " + (s.softwareCheckedAt() == null ? "\u2014" : TIME.format(s.softwareCheckedAt()))));
        SoftwareInfo sw = s.software();
        familyValue.setText(sw.family().isBlank() ? "—" : sw.family());
        versionValue.setText(sw.version().isBlank() ? "—" : sw.version());
        buildValue.setText(sw.build().isBlank() ? "—" : sw.build());
        kernelValue.setText(sw.kernel().isBlank() ? "—" : sw.kernel());
        archValue.setText(sw.arch().isBlank() ? "—" : sw.arch());
        javaVersionValue.setText(sw.javaVersion().isBlank() ? "—" : sw.javaVersion());
        javaVendorValue.setText(sw.javaVendor().isBlank() ? "—" : sw.javaVendor());
        javaHomeValue.setText(sw.javaHome().isBlank() ? "—" : Privacy.value(sw.javaHome(), app.privacyMode()));
        packageManagerValue.setText(sw.packageManager().isBlank() ? "—" : sw.packageManager());
        packageCountValue.setText(sw.packageCount() < 0 ? "—" : String.valueOf(sw.packageCount()));
        pendingValue.setText(sw.pendingUpdates() < 0 ? "—" : String.valueOf(sw.pendingUpdates()));

        osCard.update(sw.family().isBlank() ? "—" : sw.family(), sw.version().isBlank() ? "not reported" : sw.version(), 0);
        kernelCard.update(sw.kernel().isBlank() ? "—" : sw.kernel(), sw.arch().isBlank() ? "not reported" : sw.arch(), 0);
        javaCard.update(sw.javaVersion().isBlank() ? "—" : sw.javaVersion(), sw.javaVendor().isBlank() ? "runtime" : sw.javaVendor(), 0);
        packagesCard.update(sw.packageCount() < 0 ? "—" : String.valueOf(sw.packageCount()),
                sw.packageManager().isBlank() ? "not available" : sw.packageManager(), 0);

        recheck.setDisable(softwareBusy);
    }

    private VBox card(String index, String unit) {
        VBox card = new VBox();
        card.getStyleClass().add("card");
        HBox head = new HBox(8, label(index, "card-index"), spacer(), label(unit, "card-unit"));
        head.getStyleClass().add("card-head");
        card.getChildren().add(head);
        return card;
    }

    private VBox body() {
        VBox body = new VBox(8);
        body.setPadding(new Insets(12, 0, 0, 0));
        return body;
    }

    private HBox row(String key, Label value) {
        HBox row = new HBox(8, label(key, "kv-key"), spacer(), value);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Label valueLabel() {
        Label l = new Label("—");
        l.getStyleClass().add("mono");
        return l;
    }

    private static Label label(String text, String style) {
        Label l = new Label(text);
        l.getStyleClass().add(style);
        return l;
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private final class InfoCard extends VBox {
        private final Label value = label("—", "metric");
        private final Label sub = label("", "micro");

        InfoCard(String title, String unit) {
            getStyleClass().add("card");
            HBox head = new HBox(8, label(title, "card-title"), spacer(), label(unit, "card-unit"));
            head.getStyleClass().add("card-head");
            VBox body = body();
            body.getChildren().addAll(value, sub);
            getChildren().addAll(head, body);
            setMaxWidth(Double.MAX_VALUE);
        }

        void update(String current, String subtitle, double ignored) {
            value.setText(current);
            sub.setText(subtitle);
        }
    }
}
