package org.jutils.center.ui.pages;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.jutils.center.CenterApp;
import org.jutils.center.core.Privacy;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.i18n.I18n;
import org.jutils.center.ui.PageView;
import org.jutils.center.ui.layout.KpiRow;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Real physical memory: composition, PSI pressure, swap, modules and top consumers. */
public final class MemoryPage implements PageView {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private final VBox node = new VBox(14);
    private final Label updated = new Label();
    private final MemoryCard usedCard = new MemoryCard("USED", "GiB");
    private final MemoryCard availableCard = new MemoryCard("AVAILABLE", "GiB");
    private final MemoryCard cachedCard = new MemoryCard("CACHED", "GiB");
    private final MemoryCard swapCard = new MemoryCard("SWAP", "GiB");
    private final Label totalValue = valueLabel();
    private final Label usedValue = valueLabel();
    private final Label availableValue = valueLabel();
    private final Label freeValue = valueLabel();
    private final Label cachedValue = valueLabel();
    private final Label buffersValue = valueLabel();
    private final Label swapValue = valueLabel();
    private final Label psiSome = valueLabel();
    private final Label psiFull = valueLabel();
    private final ProgressBar usedBar = new ProgressBar();
    private final ProgressBar cachedBar = new ProgressBar();
    private final ProgressBar freeBar = new ProgressBar();
    private final CenterApp app;
    private final VBox consumerRows = new VBox(0);
    private final VBox moduleRows = new VBox(0);
    private final Label pressureNote = new Label();
    private final Label consumersNote = new Label();
    private final Label modulesNote = new Label();

    public MemoryPage(CenterApp app, SystemSnapshot snapshot) {
        this.app = app;
        node.getStyleClass().add("page");
        node.setMinWidth(0);
        VBox header = new VBox(4);
        Label title = new Label("MEMORY / USE");
        title.getStyleClass().add("cpu-live-title");
        updated.getStyleClass().add("micro");
        HBox titleRow = new HBox(10, title, spacer(), updated);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        header.getChildren().addAll(titleRow, label("Physical memory, reclaimable cache, swap and pressure.", "mono"));

        KpiRow kpis = new KpiRow(usedCard, availableCard, cachedCard, swapCard);

        VBox composition = card("COMPOSITION", "OSHI / MEMINFO");
        VBox compositionBody = body();
        compositionBody.getChildren().addAll(
                statRow("TOTAL", totalValue),
                statRow("USED", usedValue),
                bar(usedBar),
                statRow("AVAILABLE", availableValue),
                statRow("FREE", freeValue),
                bar(freeBar),
                statRow("CACHED", cachedValue),
                bar(cachedBar),
                statRow("BUFFERS", buffersValue),
                statRow("SWAP USED", swapValue));
        composition.getChildren().add(compositionBody);

        VBox pressure = card("PRESSURE", "PSI / AVG10");
        VBox pressureBody = body();
        pressureBody.getChildren().addAll(
                statRow("SOME", psiSome),
                statRow("FULL", psiFull),
                pressureNote);
        pressureNote.getStyleClass().add("micro");
        pressureNote.setWrapText(true);
        pressure.getChildren().add(pressureBody);

        VBox consumers = card("TOP CONSUMERS", "RSS / TOP 5");
        VBox consumersBody = body();
        HBox consumerHead = new HBox(10,
                header("PID", 52), header("PROCESS", 150), header("CPU", 70),
                header("MEM", 86), header("USER", 90));
        consumersBody.getChildren().addAll(consumerHead, consumerRows, consumersNote);
        consumersNote.getStyleClass().add("micro");
        consumersNote.setWrapText(true);
        consumers.getChildren().add(consumersBody);

        VBox modules = card("PHYSICAL MODULES", "OSHI / 60S");
        VBox modulesBody = body();
        HBox moduleHead = new HBox(8,
                header("SLOT", 90), header("SIZE", 50), header("SPEED", 62),
                header("TYPE", 55), header("VENDOR", 80));
        modulesBody.getChildren().addAll(moduleHead, moduleRows, modulesNote);
        modulesNote.getStyleClass().add("micro");
        modulesNote.setWrapText(true);
        modules.getChildren().add(modulesBody);

        FlowPane lower = new FlowPane(12, 12);
        lower.prefWrapLengthProperty().bind(node.widthProperty());
        for (Region r : new Region[]{composition, pressure, consumers, modules}) r.setMinWidth(0);
        node.widthProperty().addListener((obs, old, w) -> {
            if (w.doubleValue() > 0) {
                double a = w.doubleValue();
                composition.setPrefWidth(Math.min(300, a));
                pressure.setPrefWidth(Math.min(220, a));
                consumers.setPrefWidth(Math.min(480, a));
                modules.setPrefWidth(Math.min(360, a));
            }
        });
        lower.getChildren().addAll(composition, pressure, consumers, modules);
        composition.setPrefWidth(300);
        pressure.setPrefWidth(220);
        consumers.setPrefWidth(480);
        modules.setPrefWidth(360);
        composition.setMaxWidth(Double.MAX_VALUE);
        pressure.setMaxWidth(Double.MAX_VALUE);
        consumers.setMaxWidth(Double.MAX_VALUE);
        modules.setMaxWidth(Double.MAX_VALUE);

        javafx.scene.text.Text noteText = new javafx.scene.text.Text("USED = TOTAL − AVAILABLE. AVAILABLE is OSHI memory available (MemAvailable on Linux): "
                + "memory the kernel estimates can be reclaimed for new workloads. Cached pages are reclaimable "
                + "and may appear as used. All values are GiB; on Linux free/cached/buffers and PSI are extras "
                + "from /proc. On Windows/macOS those extras are N/A.");
        noteText.getStyleClass().add("micro");
        javafx.scene.text.TextFlow note = new javafx.scene.text.TextFlow(noteText);
        note.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(240, node.widthProperty().subtract(48)));

        node.getChildren().addAll(header, kpis, lower, note);
                refresh(snapshot);
    }

    @Override
    public Node node() {
        return node;
    }

    @Override
    public void refresh(SystemSnapshot s) {
                updated.setText("UPDATED " + (s.capturedAt() == null ? "—" : TIME.format(s.capturedAt())));
        boolean known = s.memoryAvailableGb() >= 0 && s.memoryTotalGb() > 0;
        double pct = s.memoryPercent();

        usedCard.update(known ? fmt(s.memoryUsedGb()) : "—", known ? fmt(pct) + "% of memory" : "memory unavailable",
                known ? pct / 100.0 : 0);
        availableCard.update(known ? fmt(s.memoryAvailableGb()) : "—",
                known ? "MemAvailable" : "not reported", known ? s.memoryAvailableGb() / Math.max(1, s.memoryTotalGb()) : 0);
        cachedCard.update(s.memoryCachedGb() >= 0 ? fmt(s.memoryCachedGb()) : "—",
                "Cached (reclaimable)", s.memoryCachedGb() >= 0 ? s.memoryCachedGb() / Math.max(1, s.memoryTotalGb()) : 0);
        double swapPct = s.swapPercent();
        swapCard.update(s.swapTotalGb() <= 0 ? "N/A" : (s.swapUsedGb() < 0 ? "—" : fmt(s.swapUsedGb())),
                s.swapTotalGb() <= 0 ? "no swap" : (s.swapUsedGb() < 0 ? "unavailable" : "of " + fmt(s.swapTotalGb()) + " GiB"),
                swapPct < 0 ? 0 : swapPct / 100.0);

        totalValue.setText(known ? fmt(s.memoryTotalGb()) + " GiB" : "—");
        usedValue.setText(known ? fmt(s.memoryUsedGb()) + " GiB" : "—");
        availableValue.setText(known ? fmt(s.memoryAvailableGb()) + " GiB" : "—");
        freeValue.setText(s.memoryFreeGb() >= 0 ? fmt(s.memoryFreeGb()) + " GiB" : "—");
        cachedValue.setText(s.memoryCachedGb() >= 0 ? fmt(s.memoryCachedGb()) + " GiB" : "—");
        buffersValue.setText(s.memoryBuffersGb() < 0 ? "—"
                : s.memoryBuffersGb() < 0.05
                        ? fmt1(s.memoryBuffersGb() * 1024) + " MiB"
                        : fmt(s.memoryBuffersGb()) + " GiB");
        swapValue.setText(s.swapTotalGb() <= 0 ? "N/A"
                : s.swapUsedGb() < 0 ? "— / " + fmt(s.swapTotalGb()) + " GiB"
                        : fmt(s.swapUsedGb()) + " / " + fmt(s.swapTotalGb()) + " GiB");
        setProgress(usedBar, pct < 0 ? 0 : pct / 100.0);
        setProgress(cachedBar, s.memoryCachedGb() < 0 ? 0 : s.memoryCachedGb() / Math.max(1, s.memoryTotalGb()));
        setProgress(freeBar, s.memoryFreeGb() < 0 ? 0 : s.memoryFreeGb() / Math.max(1, s.memoryTotalGb()));

        boolean pressureKnown = s.memoryPressureSome10() >= 0 && s.memoryPressureFull10() >= 0;
        psiSome.setText(pressureKnown ? fmt1(s.memoryPressureSome10()) + " %" : "N/A");
        psiFull.setText(pressureKnown ? fmt1(s.memoryPressureFull10()) + " %" : "N/A");
        pressureNote.setText(pressureKnown
                ? "Some = at least one task stalled. Full = every task stalled. Higher is worse."
                : "/proc/pressure/memory is not available on this system.");
        pressureNote.getStyleClass().add("pressure-note");

        consumerRows.getChildren().clear();
        List<SystemSnapshot.ProcessSample> processes = s.topMemoryProcesses();
        if (processes.isEmpty()) {
            consumersNote.setText("No process data.");
        } else {
            consumersNote.setText("RSS is resident memory; shared pages can be counted more than once.");
            for (SystemSnapshot.ProcessSample p : processes) {
                consumerRows.getChildren().add(new HBox(10,
                        cell(String.valueOf(p.pid()), 52),
                        cell(p.name(), 150),
                        cell(p.cpuPercent() < 0 ? "—" : fmt0(p.cpuPercent()) + " %", 70),
                        cell(fmt0(p.memoryMb()) + " MiB", 86),
                        cell(p.user().isBlank() ? "—" : Privacy.value(p.user(), app.privacyMode()), 90)));
            }
        }

        moduleRows.getChildren().clear();
        List<SystemSnapshot.MemoryModuleSample> modules = s.memoryModules();
        if (modules.isEmpty()) {
            modulesNote.setText("Not reported by this platform.");
        } else {
            modulesNote.setText("Physical modules reported by OSHI; speed may be blank on some systems.");
            for (SystemSnapshot.MemoryModuleSample m : modules) {
                moduleRows.getChildren().add(new HBox(8,
                        cell(m.slot(), 90),
                        cell(m.sizeGb() <= 0 ? "—" : fmt(m.sizeGb()) + " GiB", 50),
                        cell(m.speedMhz() == null ? "—" : m.speedMhz() + " MT/s", 62),
                        cell(m.type().isBlank() ? "—" : m.type(), 55),
                        cell(m.manufacturer().isBlank() ? "—" : m.manufacturer(), 80)));
            }
        }
    }

    private void setProgress(ProgressBar bar, double value) {
        bar.setProgress(Math.max(0, Math.min(1, value)));
    }

    private VBox card(String index, String unit) {
        VBox card = new VBox();
        card.getStyleClass().add("card");
        HBox head = new HBox(8, label(index, "card-index"), spacer(), label(unit, "card-unit"));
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

    private HBox statRow(String key, Label value) {
        HBox row = new HBox(8, label(key, "kv-key"), spacer(), value);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private ProgressBar bar(ProgressBar bar) {
        bar.getStyleClass().add("bar");
        bar.setMaxWidth(Double.MAX_VALUE);
        return bar;
    }

    private static Label header(String text, double width) {
        Label label = new Label(text);
        label.getStyleClass().add("card-title");
        label.setMinWidth(width);
        label.setPrefWidth(width);
        return label;
    }

    private static Label cell(String text, double width) {
        Label label = new Label(text);
        label.getStyleClass().add("mono");
        label.setMinWidth(width);
        label.setPrefWidth(width);
        label.setMaxWidth(width);
        return label;
    }

    private static Label valueLabel() {
        Label label = new Label("—");
        label.getStyleClass().add("mono");
        return label;
    }

    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private static String fmt(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private static String fmt0(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }

    private static String fmt1(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private final class MemoryCard extends VBox {
        private final Label value = label("—", "metric");
        private final Label sub = label("", "micro");
        private final ProgressBar bar = new ProgressBar();

        MemoryCard(String title, String unit) {
            getStyleClass().add("card");
            HBox head = new HBox(8, label(title, "card-title"), spacer(), label(unit, "card-unit"));
            head.getStyleClass().add("card-head");
            HBox valueRow = new HBox(4, value, label(unit, "metric-unit"));
            valueRow.setAlignment(Pos.BOTTOM_LEFT);
            bar.getStyleClass().add("bar");
            bar.setMaxWidth(Double.MAX_VALUE);
            VBox body = body();
            body.getChildren().addAll(valueRow, bar, sub);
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
