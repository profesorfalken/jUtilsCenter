package org.jutils.center.ui.pages;

import org.jutils.center.CenterApp;
import org.jutils.center.core.Privacy;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.i18n.I18n;
import org.jutils.center.i18n.UiText;
import org.jutils.center.ui.PageId;
import org.jutils.center.ui.PageView;
import org.jutils.center.ui.Theme;
import org.jutils.center.ui.layout.KpiRow;
import org.jutils.center.ui.live.Sparkline;
import org.jutils.center.ui.status.HealthVerdictStrip;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.input.KeyCode;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.text.Font;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

public final class OverviewPage implements PageView {

    private final VBox node;
    private final HealthVerdictStrip verdict;
    private final MetricCard cpuCard;
    private final MetricCard memCard;
    private final MetricCard diskCard;
    private final MetricCard tempCard;
    private final MetricCard batteryCard;
    private final CenterApp app;
    private final Label hostValue;
    private final Label osValue;
    private final Label uptimeValue;
    private final Label availableValue;
    private final Label processesValue;
    private final Label alertsValue;
    private final VBox loadingBox;
    private final javafx.scene.control.ProgressIndicator loadingSpinner;
    private final HBox errorActions;
    private final Label loadingTitle;
    private final Label loadingSub;
    private Boolean lastStale;
    private final List<Node> content;
    private SystemSnapshot lastSnapshot;
    private MultiSeriesChart chart;
    private final Label cpuLegend = label("", "micro");
    private final Label memLegend = label("", "micro");
    private final Label netLegend = label("", "micro");
    private final Label secCounts = label("", "kv-val");
    private final Label postureUnit = label("", "card-unit");
    private final HBox postureBar = new HBox(3);
    private final VBox topCpuRows = new VBox(4);
    private final VBox topMemRows = new VBox(4);

    public OverviewPage(CenterApp app, SystemSnapshot s) {
        this.app = app;
        verdict = new HealthVerdictStrip(app);
        node = new VBox(14);
        node.getStyleClass().add("page");
        node.setMinWidth(0);

        cpuCard = new MetricCard("", I18n.get("overview.card.cpu"), "%");
        memCard = new MetricCard("", I18n.get("overview.card.memory"), "GiB");
        diskCard = new MetricCard("", I18n.get("overview.card.storage"), "%");
        tempCard = new MetricCard("", I18n.get("overview.card.temp"), "°C");
        batteryCard = new MetricCard("", I18n.get("overview.card.battery"), "%");

        cpuCard.setDrill(() -> app.showPage(PageId.CPU));
        memCard.setDrill(() -> app.showPage(PageId.MEMORY));
        diskCard.setDrill(() -> app.showPage(PageId.STORAGE));
        tempCard.setDrill(() -> app.showPage(PageId.SENSORS));
        applySparkColors(app.theme());

        KpiRow metrics = new KpiRow(cpuCard, memCard, diskCard, tempCard, batteryCard);

        VBox topCard = card("TOP", I18n.get("overview.top.title"), "TOP 5");
        VBox topBody = body();
        VBox topCpuCol = new VBox(6, label(I18n.get("overview.top.cpu"), "card-title"), topCpuRows);
        VBox topMemCol = new VBox(6, label(I18n.get("overview.top.memory"), "card-title"), topMemRows);
        topBody.getChildren().addAll(topCpuCol, topMemCol);
        topCard.getChildren().add(topBody);
        topCard.setMaxWidth(Double.MAX_VALUE);
        updateTopConsumers(s);

        chart = new MultiSeriesChart(app.theme());
        VBox chartCard = card("LIVE", I18n.get("overview.chart.title"), "2 MIN");
        VBox chartBody = body();
        HBox legendRow = new HBox(16, cpuLegend, memLegend, netLegend);
        chartBody.getChildren().addAll(legendRow, chart);
        chart.widthProperty().bind(chartBody.widthProperty());
        chartCard.getChildren().add(chartBody);
        HBox.setHgrow(chartCard, Priority.ALWAYS);
        chart.updateFrom(s);

        VBox postureCard = card("SEC", I18n.get("overview.posture.title"), postureUnit);
        VBox postureBody = body();
        secCounts.setWrapText(true);
        postureBar.setMaxWidth(Double.MAX_VALUE);
        postureBody.getChildren().addAll(secCounts, postureBar);
        postureCard.getChildren().add(postureBody);
        updatePosture(s);

        VBox sideBox = new VBox(16, topCard, postureCard);
        sideBox.setPrefWidth(370);
        sideBox.setMinWidth(0);
        HBox wideChartRow = new HBox(16);
        wideChartRow.setMaxWidth(Double.MAX_VALUE);
        VBox narrowChartRow = new VBox(16);
        narrowChartRow.setMaxWidth(Double.MAX_VALUE);
        javafx.scene.layout.StackPane chartRow = new javafx.scene.layout.StackPane();
        chartRow.setMaxWidth(Double.MAX_VALUE);
        chartRow.setMinWidth(0);
        java.util.function.Consumer<Boolean> applyChartRow = wide -> {
            if (wide) {
                narrowChartRow.getChildren().removeAll(chartCard, sideBox);
                wideChartRow.getChildren().setAll(chartCard, sideBox);
                chartRow.getChildren().setAll(wideChartRow);
            } else {
                wideChartRow.getChildren().removeAll(chartCard, sideBox);
                narrowChartRow.getChildren().setAll(chartCard, sideBox);
                chartRow.getChildren().setAll(narrowChartRow);
            }
        };
        node.widthProperty().addListener((obs, old, width) -> applyChartRow.accept(width.doubleValue() >= 1150));
        applyChartRow.accept(false);

        VBox system = card("SYS", I18n.get("overview.system.title"), I18n.get("overview.system.unit"));
        VBox systemBody = body();
        hostValue = label(Privacy.value(s.host(), app.privacyMode()), "kv-val");
        osValue = label(s.os(), "kv-val");
        uptimeValue = label(s.uptime(), "kv-val");
        availableValue = label(fmt1(s.memoryAvailableGb()), "kv-val");
        processesValue = label(String.valueOf(s.processes()), "kv-val");
        alertsValue = label(I18n.format("overview.alerts.value", s.alerts()), "kv-val");
        FlowPane identity = new FlowPane(10, 6);
        identity.getChildren().addAll(
                kvInline(I18n.get("overview.row.host"), hostValue), sep(),
                kvInline(I18n.get("overview.row.os"), osValue), sep(),
                kvInline(I18n.get("overview.row.uptime"), uptimeValue), sep(),
                kvInline(I18n.get("overview.row.available"), availableValue), sep(),
                kvInline(I18n.get("overview.row.processes"), processesValue), sep(),
                kvInline(I18n.get("overview.row.alerts"), alertsValue));
        systemBody.getChildren().add(identity);
        system.getChildren().add(systemBody);

        system.setMaxWidth(Double.MAX_VALUE);

        loadingTitle = label(I18n.get("overview.loading"), "loading-title");
        loadingSub = label(I18n.get("overview.loading.sub"), "loading-sub");
        Button openDiagnostics = new Button(I18n.get("overview.openDiagnostics"));
        openDiagnostics.getStyleClass().add("btn");
        openDiagnostics.setOnAction(e -> app.showPage(PageId.DIAGNOSTICS));
        Button restartSampling = new Button(I18n.get("diagnostics.restart"));
        restartSampling.getStyleClass().add("btn");
        restartSampling.setOnAction(e -> {
            restartSampling.setDisable(true);
            new Timeline(new KeyFrame(javafx.util.Duration.seconds(3), ev -> restartSampling.setDisable(false))).play();
            app.restartSampling();
        });
        errorActions = new HBox(8, openDiagnostics, restartSampling);
        errorActions.setVisible(false);
        errorActions.setManaged(false);
        loadingSpinner = new javafx.scene.control.ProgressIndicator();
        loadingSpinner.setMaxSize(42, 42);
        loadingSpinner.setProgress(-1);
        VBox.setMargin(loadingSpinner, new Insets(6, 0, 10, 0));
        loadingBox = new VBox(4, loadingTitle, loadingSub, loadingSpinner, errorActions);
        loadingBox.setAlignment(Pos.CENTER_LEFT);
        loadingBox.getStyleClass().add("loading-banner");
        loadingBox.setMaxWidth(Double.MAX_VALUE);
        content = List.of(verdict, metrics, chartRow, system);
        node.getChildren().add(loadingBox);
        node.getChildren().addAll(content);
        applyLoading(s.loading());
        updateMetrics(s);
        verdict.update(s);
    }

    @Override
    public Node node() {
        return node;
    }

    @Override
    public void refreshFreshness() {
        if (lastSnapshot == null) {
            return;
        }
        double age = lastSnapshot.capturedAt() == null ? -1
                : java.time.Duration.between(lastSnapshot.capturedAt(), java.time.Instant.now()).toMillis() / 1000.0;
        boolean stale = age > 6;
        if (lastStale == null || lastStale != stale) {
            lastStale = stale;
            verdict.update(lastSnapshot);
        }
    }

    public void setTheme(Theme theme) {
        applySparkColors(theme);
        if (chart != null) {
            chart.setChartTheme(theme);
        }
    }

    private void applySparkColors(Theme theme) {
        boolean signal = theme == Theme.SIGNAL;
        cpuCard.setSparkColor(signal ? Color.web("#3ECF8E") : Color.web("#38E1FF"));
        memCard.setSparkColor(signal ? Color.web("#B6F09C") : Color.web("#FF8A3D"));
        diskCard.setSparkColor(signal ? Color.web("#FFB224") : Color.web("#C4B5FD"));
        tempCard.setSparkColor(signal ? Color.web("#FF8A3D") : Color.web("#3ECF8E"));
        batteryCard.setSparkColor(signal ? Color.web("#3ECF8E") : Color.web("#FFB224"));
    }

    public void refresh(SystemSnapshot snapshot) {
        lastSnapshot = snapshot;
        applyLoading(snapshot.loading());
        verdict.update(snapshot);
        updateTopConsumers(snapshot);
        chart.updateFrom(snapshot);
        updatePosture(snapshot);
        hostValue.setText(Privacy.value(snapshot.host(), app.privacyMode()));
        osValue.setText(snapshot.os());
        uptimeValue.setText(snapshot.uptime());
        availableValue.setText(snapshot.memoryAvailableGb() < 0
                ? "—" : fmt1(snapshot.memoryAvailableGb()) + " GiB");
        processesValue.setText(String.valueOf(snapshot.processes()));
        alertsValue.setText(I18n.format("overview.alerts.value", snapshot.alerts()));
        updateMetrics(snapshot);
    }

    private void applyLoading(boolean loading) {
        if (loading) {
            loadingTitle.setText(I18n.get("overview.loading"));
            loadingSub.setText(I18n.get("overview.loading.sub"));
        }
        errorActions.setVisible(false);
        errorActions.setManaged(false);
        loadingSpinner.setProgress(loading ? -1 : 0);
        loadingSpinner.setVisible(loading);
        loadingSpinner.setManaged(loading);
        loadingBox.setVisible(loading);
        loadingBox.setManaged(loading);
        for (Node node : content) {
            node.setVisible(!loading);
            node.setManaged(!loading);
        }
    }

    public void showError(String message) {
        loadingTitle.setText(I18n.get("overview.error"));
        loadingSub.setText(message == null || message.isBlank() ? I18n.get("overview.error.sub")
                : Privacy.scrub(message, app != null && app.privacyMode()));
        errorActions.setVisible(true);
        errorActions.setManaged(true);
        loadingSpinner.setProgress(0);
        loadingSpinner.setVisible(false);
        loadingSpinner.setManaged(false);
        loadingBox.setVisible(true);
        loadingBox.setManaged(true);
        for (Node node : content) {
            node.setVisible(false);
            node.setManaged(false);
        }
    }

    private void updateTopConsumers(SystemSnapshot snapshot) {
        fillTop(topCpuRows, snapshot.topProcesses(), true);
        fillTop(topMemRows, snapshot.topMemoryProcesses(), false);
    }

    private void fillTop(VBox rows, java.util.List<SystemSnapshot.ProcessSample> processes, boolean byCpu) {
        rows.getChildren().clear();
        if (processes == null || processes.isEmpty()) {
            rows.getChildren().add(label(I18n.get("overview.top.empty"), "micro"));
            return;
        }
        double maxValue = processes.stream().limit(5)
                .mapToDouble(p -> byCpu ? Math.max(0, p.cpuPercent()) : Math.max(0, p.memoryMb()))
                .max().orElse(0);
        for (SystemSnapshot.ProcessSample proc : processes.stream().limit(5).toList()) {
            double raw = byCpu ? proc.cpuPercent() : proc.memoryMb();
            String value = byCpu
                    ? (proc.cpuPercent() < 0 ? "\u2014" : fmt0(proc.cpuPercent()) + " %")
                    : fmt0(proc.memoryMb()) + " MiB";
            Label name = label(proc.name()
                    + (proc.pid() == ProcessHandle.current().pid() ? " " + I18n.get("processes.thisApp") : ""),
                    "kv-val");
            HBox.setHgrow(name, Priority.ALWAYS);
            ProgressBar mini = new ProgressBar(0);
            mini.getStyleClass().addAll("bar", "top-bar");
            mini.setProgress(maxValue > 0 && raw >= 0
                    ? Math.max(0, Math.min(1, raw / maxValue)) : 0);
            mini.setPrefWidth(110);
            mini.setMinWidth(60);
            Label val = label(value, "micro");
            HBox row = new HBox(10, name, mini, val);
            row.setCursor(Cursor.HAND);
            row.setOnMouseClicked(e -> app.openProcessesSearch(proc.name()));
            rows.getChildren().add(row);
        }
    }

    private void updateMetrics(SystemSnapshot snapshot) {
        double memPct = snapshot.memoryPercent();
        String ghz = snapshot.cpuMhz() <= 0 ? "—" : fmt2(snapshot.cpuMhz() / 1000.0);
        String fan = snapshot.fanRpm() == null ? "—" : String.valueOf(snapshot.fanRpm());
        String disk = snapshot.diskName().isBlank() ? "Disk" : snapshot.diskName();
        cpuCard.update(snapshot.cpuLoad() < 0 ? "—" : fmt0(snapshot.cpuLoad()),
                I18n.format("overview.cpu.sub", snapshot.physicalCores(), snapshot.logicalCores(), ghz),
                snapshot.cpuLoad() < 0 ? 0 : snapshot.cpuLoad() / 100.0);
        if (memPct < 0) {
            memCard.update("—", I18n.get("overview.memory.unavailable"), 0);
        } else {
            memCard.update(fmt1(snapshot.memoryUsedGb()),
                    I18n.format("overview.memory.sub", fmt1(snapshot.memoryTotalGb()), fmt0(memPct)),
                    memPct / 100.0);
        }
        if (snapshot.diskUsedPercent() < 0) {
            diskCard.update("—", I18n.get("overview.storage.unavailable"), 0);
        } else {
            diskCard.update(fmt0(snapshot.diskUsedPercent()),
                    I18n.format("overview.storage.sub.live", disk, fmt1(snapshot.diskFreeGb())),
                    snapshot.diskUsedPercent() / 100.0);
        }
        batteryCard.setBarVisible(false);
        if (snapshot.batteryPercent() < 0) {
            batteryCard.update("\u2014", I18n.get("overview.battery.none"), 0);
        } else {
            String status = snapshot.batteryStatus() == null || snapshot.batteryStatus().isBlank()
                    ? "" : UiText.t(snapshot.batteryStatus());
            String mins = snapshot.batteryMinutes() >= 0
                    ? " \u00b7 " + Math.round(snapshot.batteryMinutes()) + " min" : "";
            batteryCard.update(fmt0(snapshot.batteryPercent()),
                    I18n.format("overview.battery.sub", status + mins),
                    snapshot.batteryPercent() / 100.0);
        }
        tempCard.setBarVisible(false);
        if (snapshot.temperatureC() <= 0) {
            tempCard.update("—", I18n.get("overview.temp.unavailable"), 0);
        } else {
            tempCard.update(fmt0(snapshot.temperatureC()),
                    I18n.format("overview.temp.sub.live", fan),
                    snapshot.temperatureC() / 100.0);
        }
    }

    private HBox kvInline(String key, Label value) {
        HBox box = new HBox(6, label(key.toUpperCase(Locale.ROOT), "card-title"), value);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private static Label sep() {
        return label("\u00b7", "micro");
    }

    private void updatePosture(SystemSnapshot snapshot) {
        var checks = snapshot.securityChecks();
        postureBar.getChildren().clear();
        if (checks.isEmpty()) {
            postureUnit.setText("");
            secCounts.setText(I18n.get("overview.posture.empty"));
            return;
        }
        long pass = checks.stream().filter(c -> "PASS".equals(c.status())).count();
        long warn = checks.stream().filter(c -> "WARN".equals(c.status())).count();
        long fail = checks.stream().filter(c -> "FAIL".equals(c.status())).count();
        long unknown = checks.stream().filter(c -> "UNKNOWN".equals(c.status())).count();
        long na = checks.stream().filter(c -> "N/A".equals(c.status())).count();
        postureUnit.setText(I18n.format("overview.posture.unit", checks.size()));
        String unknownText = unknown > 0 ? I18n.format("overview.posture.other", unknown) : "";
        String naText = na > 0 ? I18n.format("overview.posture.na", na) : "";
        secCounts.setText(I18n.format("overview.posture.counts", pass, warn, fail, unknownText, naText));
        addPostureSegment(pass, "#3ECF8E", checks.size());
        addPostureSegment(warn, "#FFB224", checks.size());
        addPostureSegment(fail, "#FF5C5C", checks.size());
        addPostureSegment(unknown, "#FF8A3D", checks.size());
        addPostureSegment(na, "#5B6B7A", checks.size());
    }

    private void addPostureSegment(long count, String color, int total) {
        if (count <= 0 || total <= 0) return;
        Region seg = new Region();
        seg.getStyleClass().add("posture-seg");
        seg.setStyle("-fx-background-color: " + color + ";");
        seg.setPrefHeight(10);
        seg.setPrefWidth(Math.max(6, 320.0 * count / total));
        postureBar.getChildren().add(seg);
    }

    private final class MultiSeriesChart extends Canvas {
        private final Deque<Double> cpu = new ArrayDeque<>();
        private final Deque<Double> mem = new ArrayDeque<>();
        private final Deque<Double> net = new ArrayDeque<>();
        private Theme chartTheme;
        private java.time.Instant lastAt;

        MultiSeriesChart(Theme theme) {
            this.chartTheme = theme;
            setWidth(760);
            setHeight(230);
            setMouseTransparent(true);
            applyLegendColors();
            widthProperty().addListener((obs, o, n) -> draw());
            heightProperty().addListener((obs, o, n) -> draw());
        }

        @Override
        public boolean isResizable() {
            return true;
        }

        @Override
        public double minWidth(double height) {
            return 0;
        }

        @Override
        public double prefWidth(double height) {
            return getWidth();
        }

        void setChartTheme(Theme theme) {
            chartTheme = theme;
            applyLegendColors();
            draw();
        }

        private void applyLegendColors() {
            cpuLegend.setStyle("-fx-text-fill:" + css(cpuColor()) + ";");
            memLegend.setStyle("-fx-text-fill:" + css(memColor()) + ";");
            netLegend.setStyle("-fx-text-fill:" + css(netColor()) + ";");
        }

        void updateFrom(SystemSnapshot snapshot) {
            if (snapshot == null || snapshot.capturedAt() == null
                    || snapshot.capturedAt().equals(lastAt)) {
                return;
            }
            lastAt = snapshot.capturedAt();
            double cpuV = snapshot.cpuLoad();
            double memPct = snapshot.memoryPercent();
            if (cpuV >= 0 && memPct >= 0) {
                push(cpu, clamp(cpuV));
                push(mem, clamp(memPct));
                push(net, clamp(Math.max(snapshot.networkRxMbps(), snapshot.networkTxMbps())));
            }
            cpuLegend.setText("\u25cf CPU " + (cpuV >= 0 ? Math.round(cpuV) + "%" : "\u2014"));
            memLegend.setText("\u25cf " + UiText.t("Memory") + " " + (memPct >= 0 ? Math.round(memPct) + "%" : "\u2014"));
            double netMax = Math.max(snapshot.networkRxMbps(), snapshot.networkTxMbps());
            netLegend.setText("\u25cf " + UiText.t("Network") + " "
                    + (netMax < 0 ? "\u2014" : fmt1(netMax) + " MB/s"));
            draw();
        }

        private void push(Deque<Double> deque, double value) {
            deque.addLast(value);
            while (deque.size() > 64) deque.pollFirst();
        }

        private double clamp(double v) {
            return Math.max(0, Math.min(100, v));
        }

        private static String css(Color c) {
            return String.format(Locale.ROOT, "#%02x%02x%02x",
                    (int) Math.round(c.getRed() * 255),
                    (int) Math.round(c.getGreen() * 255),
                    (int) Math.round(c.getBlue() * 255));
        }

        private Color cpuColor() {
            return chartTheme == Theme.SIGNAL ? Color.web("#3ECF8E") : Color.web("#38E1FF");
        }

        private Color memColor() {
            return chartTheme == Theme.SIGNAL ? Color.web("#B6F09C") : Color.web("#FF8A3D");
        }

        private Color netColor() {
            return chartTheme == Theme.SIGNAL ? Color.web("#FFB224") : Color.web("#3ECF8E");
        }

        private void draw() {
            GraphicsContext g = getGraphicsContext2D();
            double w = getWidth();
            double h = getHeight();
            g.clearRect(0, 0, w, h);
            if (w < 60 || h < 40) return;
            g.setStroke(Color.web("#FFFFFF", 0.07));
            g.setLineWidth(1);
            for (int i = 1; i < 4; i++) {
                double y = h * i / 4.0;
                g.strokeLine(0, y, w, y);
            }
            g.setFill(Color.web("#8A9BA8"));
            g.setFont(Font.font("IBM Plex Mono", 9));
            g.fillText("100", 4, 11);
            g.fillText("50", 4, h / 2.0 + 3);
            g.fillText("0", 4, h - 4);
            g.setStroke(Color.web("#FFB224", 0.55));
            g.setLineDashes(6, 6);
            double ty = h - (70.0 / 100.0) * h;
            g.strokeLine(0, ty, w, ty);
            g.setLineDashes();
            g.setFill(Color.web("#FFB224"));
            g.setFont(Font.font("IBM Plex Mono", 10));
            g.fillText("\u226570%", Math.max(8, w - 52), Math.max(12, ty - 6));
            series(g, cpu, cpuColor(), w, h, v -> Math.round(v) + "%");
            series(g, mem, memColor(), w, h, v -> Math.round(v) + "%");
            series(g, net, netColor(), w, h, v -> fmt1(v) + " MB/s");
        }

        private void series(GraphicsContext g, Deque<Double> values, Color color, double w, double h,
                java.util.function.DoubleFunction<String> endLabel) {
            if (values.size() < 2) return;
            double step = w / Math.max(1, Math.min(63, values.size() - 1));
            double offset = w - step * (values.size() - 1);
            g.beginPath();
            int i = 0;
            for (double v : values) {
                double x = offset + i * step;
                double y = h - (v / 100.0) * h;
                if (i == 0) g.moveTo(x, y); else g.lineTo(x, y);
                i++;
            }
            g.lineTo(w, h);
            g.lineTo(offset, h);
            g.closePath();
            g.setFill(new LinearGradient(0, 0, 0, h, false, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.color(color.getRed(), color.getGreen(), color.getBlue(), 0.38)),
                    new Stop(1, Color.color(color.getRed(), color.getGreen(), color.getBlue(), 0.02))));
            g.fill();
            g.beginPath();
            i = 0;
            for (double v : values) {
                double x = offset + i * step;
                double y = h - (v / 100.0) * h;
                if (i == 0) g.moveTo(x, y); else g.lineTo(x, y);
                i++;
            }
            g.setStroke(color);
            g.setLineWidth(2.5);
            g.stroke();
            double lastY = h - (values.peekLast() / 100.0) * h;
            g.setFill(color);
            g.fillOval(w - 4, lastY - 4, 8, 8);
            g.setFont(Font.font("IBM Plex Mono", 11));
            g.fillText(endLabel.apply(values.peekLast()),
                    Math.max(4, w - 92), Math.max(12, Math.min(h - 4, lastY - 8)));
        }
    }

    private final class MetricCard extends VBox {
        private final Label value = label("0", "metric");
        private final ProgressBar bar = new ProgressBar(0);
        private final Sparkline spark = new Sparkline(180, 26, Color.web("#FF8A3D"));
        private final Label sub = label("", "micro");

        MetricCard(String index, String title, String unit) {
            getStyleClass().addAll("card", "metric-card");
            HBox head = index == null || index.isBlank()
                    ? new HBox(8, label(title, "card-title"), spacer(), label(unit, "card-unit"))
                    : new HBox(8,
                            label(index, "card-index"),
                            label(title, "card-title"),
                            spacer(),
                            label(unit, "card-unit"));
            head.getStyleClass().add("card-head");
            head.setAlignment(Pos.CENTER_LEFT);
            HBox valueRow = new HBox(4, value, label(unit, "metric-unit"));
            valueRow.setAlignment(Pos.BOTTOM_LEFT);
            bar.getStyleClass().add("bar");
            bar.setMaxWidth(Double.MAX_VALUE);
            bar.setVisible(false);
            bar.setManaged(false);
            widthProperty().addListener((obs, old, width) ->
                    spark.resizeTo(Math.max(80, width.doubleValue() - 32)));
            VBox body = body();
            body.getChildren().addAll(valueRow, spark, sub);
            getChildren().addAll(head, body);
            setMaxWidth(Double.MAX_VALUE);
        }

        void setSparkColor(Color color) {
            spark.setColor(color);
        }

        void feedSpark(double value) {
            spark.add(value);
        }

        void setDrill(Runnable action) {
            setCursor(Cursor.HAND);
            setFocusTraversable(true);
            setOnMouseClicked(e -> action.run());
            setOnKeyPressed(e -> {
                if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) {
                    action.run();
                    e.consume();
                }
            });
        }

        void setBarVisible(boolean visible) {
            bar.setVisible(visible);
            bar.setManaged(visible);
        }

        void update(String current, String subtitle, double pct) {
            value.setText(current);
            sub.setText(subtitle);
            double clamped = Math.max(0, Math.min(1, pct));
            bar.setProgress(clamped);
            spark.add(clamped * 100.0);
        }
    }

    private static String fmt0(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }

    private static String fmt1(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String fmt2(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private VBox card(String index, String title, String unit) {
        return card(index, title, label(unit, "card-unit"));
    }

    private VBox card(String index, String title, Label unitLabel) {
        VBox card = new VBox();
        card.getStyleClass().add("card");
        HBox head = new HBox(8,
                label(index, "card-index"),
                label(title, "card-title"),
                spacer(),
                unitLabel);
        head.getStyleClass().add("card-head");
        head.setAlignment(Pos.CENTER_LEFT);
        card.getChildren().add(head);
        return card;
    }

    private VBox body() {
        VBox body = new VBox(8);
        body.setPadding(new Insets(12, 0, 0, 0));
        return body;
    }

    private HBox row(String key, Label value) {
        Label k = label(key, "kv-key");
        k.setMinWidth(78);
        HBox row = new HBox(8, k, value);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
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
