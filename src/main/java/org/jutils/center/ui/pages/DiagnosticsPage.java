package org.jutils.center.ui.pages;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.jutils.center.CenterApp;
import org.jutils.center.i18n.I18n;
import org.jutils.center.i18n.UiText;
import org.jutils.center.core.Privacy;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.core.SystemSnapshot.SoftwareInfo;
import org.jutils.center.ui.PageView;
import org.jutils.center.ui.layout.KpiRow;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Self-diagnostics: collector, freshness, warnings and Java runtime. */
public final class DiagnosticsPage implements PageView {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private final CenterApp app;
    private final VBox node = new VBox(14);
    private SystemSnapshot lastSnapshot;
    private final Label updated = new Label();
    private final InfoCard collectorCard = new InfoCard("COLLECTOR");
    private final InfoCard ageCard = new InfoCard("SNAPSHOT AGE");
    private final InfoCard warningsCard = new InfoCard("WARNINGS");
    private final InfoCard processesCard = new InfoCard("PROCESSES");
    private final Label collectorValue = valueLabel();
    private final Label capturedValue = valueLabel();
    private final Label intervalValue = valueLabel();
    private final Label inventoryValue = valueLabel();
    private final Label processesValue = valueLabel();
    private final Label warningsValue = valueLabel();
    private final Label errorValue = valueLabel();
    private final Label javaValue = valueLabel();
    private final Label vendorValue = valueLabel();
    private final Label javaHomeValue = valueLabel();
    private final Label osValue = valueLabel();
    private final Label archValue = valueLabel();
    private final VBox warningRows = new VBox(0);
    private final Label warningEmpty = new Label("No collector warnings in the current snapshot.");

    public DiagnosticsPage(CenterApp app, SystemSnapshot snapshot) {
        this.app = app;
        node.getStyleClass().add("page");
        node.setMinWidth(0);
        Label title = new Label("SELF-CHECK / COLLECTOR");
        title.getStyleClass().add("cpu-live-title");
        updated.getStyleClass().add("micro");
        Button clearError = new Button(I18n.get("diagnostics.clearError"));
        clearError.getStyleClass().add("btn");
        clearError.setOnAction(e -> {
            if (app != null) app.clearLastError();
            errorValue.setText(I18n.get("diagnostics.none"));
        });
        Button copyReport = new Button(I18n.get("diagnostics.copyReport"));
        copyReport.getStyleClass().add("btn");
        copyReport.setOnAction(e -> copyReport());
        Button restart = new Button(I18n.get("diagnostics.restart"));
        restart.getStyleClass().add("btn");
        restart.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                    I18n.get("diagnostics.restartConfirm"),
                    ButtonType.YES, ButtonType.NO);
            confirm.setTitle(I18n.get("diagnostics.restartConfirmTitle"));
            confirm.setHeaderText(null);
            if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) {
                return;
            }
            restart.setDisable(true);
            new Timeline(new KeyFrame(javafx.util.Duration.seconds(3), ev -> restart.setDisable(false))).play();
            if (app != null) app.restartSampling();
        });
        FlowPane titleRow = new FlowPane(10, 8, title, updated, clearError, copyReport, restart);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        titleRow.prefWrapLengthProperty().bind(node.widthProperty());
        javafx.scene.text.Text subtitleText = new javafx.scene.text.Text("Collector health, snapshot freshness, warnings and runtime environment.");
        subtitleText.getStyleClass().add("mono");
        javafx.scene.text.TextFlow subtitle = new javafx.scene.text.TextFlow(subtitleText);
        subtitle.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(240, node.widthProperty().subtract(48)));

        KpiRow kpis = new KpiRow(collectorCard, ageCard, warningsCard, processesCard);

        VBox source = card("DATA SOURCE", "SNAPSHOT");
        VBox sourceBody = body();
        sourceBody.getChildren().addAll(
                row("COLLECTOR", collectorValue),
                row("CAPTURED", capturedValue),
                row("SAMPLE INTERVAL", intervalValue),
                row("INVENTORY CACHE", inventoryValue),
                row("PROCESS CACHE", processesValue),
                row("WARNINGS", warningsValue),
                row("LAST ERROR", errorValue));
        source.getChildren().add(sourceBody);

        VBox warnings = card("COLLECTOR WARNINGS", "RAW");
        VBox warningBody = body();
        warningEmpty.getStyleClass().add("micro");
        warningRows.getChildren().add(warningEmpty);
        warningBody.getChildren().add(warningRows);
        warnings.getChildren().add(warningBody);

        VBox runtime = card("RUNTIME", "JAVA / OS");
        VBox runtimeBody = body();
        runtimeBody.getChildren().addAll(
                row("JAVA", javaValue),
                row("VENDOR", vendorValue),
                row("JAVA HOME", javaHomeValue),
                row("OS", osValue),
                row("ARCH", archValue));
        runtime.getChildren().add(runtimeBody);

        FlowPane lower = new FlowPane(12, 12);
        lower.prefWrapLengthProperty().bind(node.widthProperty());
        for (Region r : new Region[]{source, warnings, runtime}) r.setMinWidth(0);
        node.widthProperty().addListener((obs, old, w) -> {
            if (w.doubleValue() > 0) {
                double a = w.doubleValue();
                source.setPrefWidth(Math.min(460, a));
                warnings.setPrefWidth(Math.min(600, a));
                runtime.setPrefWidth(Math.min(460, a));
            }
        });
        lower.getChildren().addAll(source, warnings, runtime);
        source.setPrefWidth(460);
        warnings.setPrefWidth(600);
        runtime.setPrefWidth(460);
        for (Region r : new Region[]{source, warnings, runtime}) {
            r.setMaxWidth(Double.MAX_VALUE);
        }

        javafx.scene.text.Text noteText = new javafx.scene.text.Text("This page diagnoses the application and its collector, not the whole OS. "
                + "Warnings are intentionally kept verbatim so missing sensors, permissions or platform "
                + "features are visible; no warning is converted into a fake value. Data freshness is "
                + "measured against the snapshot timestamp.");
        javafx.scene.text.TextFlow note = new javafx.scene.text.TextFlow(noteText);
        noteText.getStyleClass().add("micro");
        note.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(240, node.widthProperty().subtract(48)));

        node.getChildren().addAll(titleRow, subtitle, kpis, lower, note);
                refresh(snapshot);
    }

    @Override
    public Node node() {
        return node;
    }

    @Override
    public void refresh(SystemSnapshot s) {
        lastSnapshot = s;
                updated.setText("UPDATED " + (s.capturedAt() == null ? "—" : TIME.format(s.capturedAt())));
        String collector = s.collectorName().isBlank() ? "—" : s.collectorName();
        long age = s.capturedAt() == null ? -1 : Math.max(0, Duration.between(s.capturedAt(), Instant.now()).toSeconds());
        int warningCount = s.warnings().size();
        String humanCollector = isDemo(collector) ? I18n.get("diagnostics.demo") : I18n.get("diagnostics.live");
        collectorValue.setText("—".equals(collector) ? collector : humanCollector);
        capturedValue.setText(s.capturedAt() == null ? "—" : TIME.format(s.capturedAt()));
        intervalValue.setText("2000 ms");
        inventoryValue.setText("60 s");
        processesValue.setText("5 s");
        warningsValue.setText(String.valueOf(warningCount));
        collectorCard.update(humanCollector, UiText.t(isDemo(collector) ? "mock backend" : "real backend"), 1);
        ageCard.update(age < 0 ? "—" : age + " s", UiText.t(age > 6 ? "stale" : "fresh"), age > 6 ? 0.2 : 1);
        warningsCard.update(String.valueOf(warningCount), UiText.t(warningCount == 0 ? "clean" : "see list"), warningCount == 0 ? 1 : 0.3);
        processesCard.update(String.valueOf(s.allProcesses().size()), UiText.t("in snapshot"), 0.5);

        warningRows.getChildren().clear();
        List<String> warnings = s.warnings();
        if (warnings.isEmpty()) {
            warningRows.getChildren().add(warningEmpty);
        } else {
            for (String warning : warnings) {
                Label line = new Label("• " + Privacy.scrub(warning, app != null && app.privacyMode()));
                line.getStyleClass().add("mono");
                line.setWrapText(true);
                warningRows.getChildren().add(line);
            }
        }

        SoftwareInfo software = s.software();
        javaValue.setText(software.javaVersion().isBlank()
                ? System.getProperty("java.version", "—") : software.javaVersion());
        vendorValue.setText(software.javaVendor().isBlank()
                ? System.getProperty("java.vendor", "—") : software.javaVendor());
        javaHomeValue.setText(Privacy.value(software.javaHome().isBlank()
                ? shortPath(System.getProperty("java.home", "—")) : shortPath(software.javaHome()),
                app != null && app.privacyMode()));
        osValue.setText(software.family().isBlank()
                ? System.getProperty("os.name", "—") + " " + System.getProperty("os.version", "")
                : software.family() + " " + software.version());
        archValue.setText(software.arch().isBlank()
                ? System.getProperty("os.arch", "—") : software.arch());
        String error = app == null ? "" : app.lastCollectorErrorDetail();
        errorValue.setText(error == null || error.isBlank() ? I18n.get("diagnostics.none")
                : Privacy.scrub(error, app != null && app.privacyMode()));
    }

    @Override
    public void refreshFreshness() {
        if (lastSnapshot != null) {
            long age = lastSnapshot.capturedAt() == null ? -1
                    : Math.max(0, Duration.between(lastSnapshot.capturedAt(), Instant.now()).toSeconds());
            ageCard.update(age < 0 ? "—" : age + " s", UiText.t(age > 6 ? "stale" : "fresh"),
                    age > 6 ? 0.2 : 1);
            String error = app == null ? "" : app.lastCollectorErrorDetail();
            errorValue.setText(error == null || error.isBlank() ? I18n.get("diagnostics.none")
                : Privacy.scrub(error, app != null && app.privacyMode()));
        }
    }

    private static boolean isDemo(String collector) {
        return collector != null && collector.toLowerCase(Locale.ROOT).contains("mock");
    }

    private void copyReport() {
        if (lastSnapshot == null) return;
        boolean privacy = app != null && app.privacyMode();
        StringBuilder sb = new StringBuilder();
        sb.append("jUtils Center diagnostics\n");
        sb.append("captured: ").append(lastSnapshot.capturedAt()).append('\n');
        sb.append("collector: ").append(lastSnapshot.collectorName()).append('\n');
        sb.append("warnings: ").append(lastSnapshot.warnings().size()).append('\n');
        for (String w : lastSnapshot.warnings()) {
            sb.append("- ").append(Privacy.scrub(w, privacy)).append('\n');
        }
        String error = app == null ? "" : app.lastCollectorErrorDetail();
        sb.append("last error: ").append(error == null || error.isBlank() ? "none"
                : Privacy.scrub(error, privacy)).append('\n');
        ClipboardContent content = new ClipboardContent();
        content.putString(sb.toString());
        Clipboard.getSystemClipboard().setContent(content);
    }

    private static String shortPath(String path) {
        String home = System.getProperty("user.home", "");
        if (!home.isBlank() && path.startsWith(home)) {
            return "~" + path.substring(home.length());
        }
        return path;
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
        private final javafx.scene.control.ProgressBar bar = new javafx.scene.control.ProgressBar();

        InfoCard(String title) {
            getStyleClass().add("card");
            HBox head = new HBox(8, label(title, "card-title"), spacer(), label("SELF-CHECK", "card-unit"));
            head.getStyleClass().add("card-head");
            bar.getStyleClass().add("bar");
            bar.setMaxWidth(Double.MAX_VALUE);
            bar.setVisible(false);
            bar.setManaged(false);
            VBox body = new VBox(8);
            body.setPadding(new Insets(12, 0, 0, 0));
            body.getChildren().addAll(value, bar, sub);
            getChildren().addAll(head, body);
            setMaxWidth(Double.MAX_VALUE);
        }

        void update(String current, String subtitle, double pct) {
            value.setText(current);
            sub.setText(subtitle);
            bar.setProgress(Math.max(0, Math.min(1, pct)));
        }
    }
}
