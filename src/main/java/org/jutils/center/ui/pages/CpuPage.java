package org.jutils.center.ui.pages;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jutils.center.CenterApp;
import org.jutils.center.core.Privacy;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.core.HealthThresholds;
import org.jutils.center.i18n.I18n;
import org.jutils.center.ui.PageView;
import org.jutils.center.ui.Theme;
import org.jutils.center.ui.live.Sparkline;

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
import javafx.scene.paint.Color;

/** CPU page with real data, refreshed by SystemDataService. */
public final class CpuPage implements PageView {

    private final CenterApp app;
    private final VBox node = new VBox(14);
    private final Label modelValue = valueLabel();
    private final Label coresValue = valueLabel();
    private final Label socketValue = valueLabel();
    private final Label governorValue = valueLabel();
    private final Label cacheValue = valueLabel();
    private final Label frequencyValue = valueLabel();
    private final Label temperatureValue = valueLabel();
    private final Label updatedValue = new Label();
    private final Sparkline history;
    private final Label historyNow = valueLabel();
    private final FlowPane coreGrid = new FlowPane(10, 10);
    private final List<CoreCard> coreCards = new ArrayList<>();
    private final VBox processRows = new VBox(0);
    private Theme theme;
    private int coreCount;
    private java.time.Instant lastHistoryAt;

    public CpuPage(CenterApp app, SystemSnapshot snapshot) {
        this.app = app;
        this.theme = app.theme();
        node.getStyleClass().add("page");
        node.setMinWidth(0);

        VBox hero = new VBox(10);
        hero.getStyleClass().addAll("card", "cpu-hero");

        Label title = new Label(I18n.get("cpu.live"));
        title.getStyleClass().add("cpu-live-title");
        updatedValue.getStyleClass().add("micro");
        HBox titleRow = new HBox(10, title, spacer(), updatedValue);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        modelValue.getStyleClass().add("cpu-model");
        modelValue.setText(snapshot.cpuModel().isBlank() ? I18n.get("cpu.na") : snapshot.cpuModel());

        FlowPane meta = new FlowPane(18, 10,
                meta(I18n.get("cpu.meta.cores"), coresValue),
                meta(I18n.get("cpu.meta.frequency"), frequencyValue),
                meta(I18n.get("cpu.meta.temperature"), temperatureValue),
                meta(I18n.get("cpu.meta.governor"), governorValue),
                meta(I18n.get("cpu.meta.cache"), cacheValue),
                meta(I18n.get("cpu.meta.socket"), socketValue));
        meta.prefWrapLengthProperty().bind(node.widthProperty());

        updatedValue.getStyleClass().add("micro");
        hero.getChildren().addAll(titleRow, modelValue, meta);

        VBox coreSection = new VBox(10);
        coreSection.getStyleClass().add("card");
        HBox coreHead = header(I18n.get("cpu.cores.title"), I18n.get("cpu.cores.sub"));
        coreGrid.prefWrapLengthProperty().bind(node.widthProperty());
        coreSection.getChildren().addAll(coreHead, coreGrid);

        history = new Sparkline(520, 150, sparkColor());
        history.setMouseTransparent(true);
        history.setAutoScale(true);
        VBox historyCard = new VBox(10);
        historyCard.getStyleClass().addAll("card", "cpu-history");
        HBox historyHead = header(I18n.get("cpu.history.title"), I18n.get("cpu.history.sub"));
        HBox historyValueRow = new HBox(8, historyNow, smaller(I18n.get("cpu.history.hint")));
        historyValueRow.setAlignment(Pos.BASELINE_LEFT);
        historyCard.getChildren().addAll(historyHead, history, historyValueRow);

        VBox processCard = new VBox(0);
        processCard.getStyleClass().addAll("card", "cpu-processes");
        HBox processHead = header(I18n.get("cpu.processes.title"), I18n.get("cpu.processes.sub"));
        processHead.setPadding(new Insets(0, 0, 10, 0));
        HBox processHeader = processRow(I18n.get("cpu.process.pid"),
                I18n.get("cpu.process.name"), I18n.get("cpu.process.cpu"),
                I18n.get("cpu.process.mem"), I18n.get("cpu.process.user"));
        processHeader.getStyleClass().add("process-header");
        processCard.getChildren().addAll(processHead, processHeader, processRows);

        FlowPane lower = new FlowPane(12, 12);
        lower.getChildren().addAll(historyCard, processCard);
        HBox.setHgrow(historyCard, Priority.ALWAYS);
        HBox.setHgrow(processCard, Priority.ALWAYS);
        lower.prefWrapLengthProperty().bind(node.widthProperty());
        historyCard.setMinWidth(0);
        processCard.setMinWidth(0);
        node.widthProperty().addListener((obs, old, w) -> {
            if (w.doubleValue() > 0) {
                history.resizeTo(Math.max(160, Math.min(520, w.doubleValue() - 64)));
            }
        });

        node.getChildren().addAll(hero, coreSection, lower);
        rebuildCores(snapshot);
        refresh(snapshot);
    }

    @Override
    public Node node() {
        return node;
    }

    @Override
    public void refresh(SystemSnapshot snapshot) {
                modelValue.setText(snapshot.cpuModel().isBlank() ? I18n.get("cpu.na") : snapshot.cpuModel());
        coresValue.setText(snapshot.physicalCores() + "P / " + snapshot.logicalCores() + "L");
        String socket = snapshot.cpuSocket();
        socketValue.setText(socket.isBlank() || "0".equals(socket.trim()) ? "—" : socket);
        governorValue.setText(snapshot.governor().isBlank() ? "—" : snapshot.governor());
        cacheValue.setText(cache(snapshot.l2CacheBytes(), snapshot.l3CacheBytes()));
        frequencyValue.setText(fmtFreq(snapshot.cpuCoreFreqMhz(), snapshot.cpuMhz()));
        temperatureValue.setText(snapshot.temperatureC() <= 0 ? "—" : fmt0(snapshot.temperatureC()) + " °C");
        updatedValue.setText(I18n.format("cpu.updated.at", CAPTURED.format(snapshot.capturedAt())));
        historyNow.setText(snapshot.cpuLoad() < 0 ? "—" : fmt0(snapshot.cpuLoad()) + " %");
        if (lastHistoryAt == null || !lastHistoryAt.equals(snapshot.capturedAt())) {
            if (snapshot.cpuLoad() >= 0) history.add(snapshot.cpuLoad());
            lastHistoryAt = snapshot.capturedAt();
        }

        if (snapshot.logicalCores() != coreCount) {
            rebuildCores(snapshot);
        }
        double[] loads = snapshot.cpuCores();
        double[] freqs = snapshot.cpuCoreFreqMhz();
        double[] temps = snapshot.cpuCoreTemps();
        for (int i = 0; i < coreCards.size(); i++) {
            double load = i < loads.length ? loads[i] : -1;
            double freq = i < freqs.length ? freqs[i] : -1;
            double temp = i < temps.length ? temps[i] : 0;
            coreCards.get(i).update(load, freq, temp);
        }
        rebuildProcesses(snapshot.topProcesses());
    }

    public void setTheme(Theme next) {
        theme = next;
        history.setColor(sparkColor());
        for (CoreCard card : coreCards) {
            card.applyTheme();
        }
    }

    private void rebuildCores(SystemSnapshot snapshot) {
        coreCount = Math.max(1, snapshot.logicalCores());
        coreGrid.getChildren().clear();
        coreCards.clear();
        for (int i = 0; i < coreCount; i++) {
            CoreCard card = new CoreCard(i);
            coreCards.add(card);
            coreGrid.getChildren().add(card);
        }
    }

    private void rebuildProcesses(List<SystemSnapshot.ProcessSample> processes) {
        processRows.getChildren().clear();
        if (processes.isEmpty()) {
            Label empty = new Label(I18n.get("cpu.processes.empty"));
            empty.getStyleClass().add("micro");
            processRows.getChildren().add(empty);
            return;
        }
        for (SystemSnapshot.ProcessSample process : processes) {
            String cpu = process.cpuPercent() < 0 ? "—" : fmt0(process.cpuPercent()) + " %";
            HBox row = processRow(String.valueOf(process.pid()), process.name(),
                    cpu, fmt0(process.memoryMb()) + " MiB", Privacy.value(process.user(), app.privacyMode()));
            row.getStyleClass().add("process-row");
            processRows.getChildren().add(row);
        }
    }

    private HBox processRow(String pid, String name, String cpu, String mem, String user) {
        Label pidLabel = new Label(pid);
        pidLabel.getStyleClass().add("process-pid");
        pidLabel.setMinWidth(70);
        Label nameLabel = new Label(name);
        nameLabel.getStyleClass().add("process-name");
        nameLabel.setMinWidth(150);
        HBox.setHgrow(nameLabel, Priority.ALWAYS);
        Label cpuLabel = cell(cpu, 80);
        Label memLabel = cell(mem, 90);
        Label userLabel = cell(user, 110);
        HBox row = new HBox(8, pidLabel, nameLabel, cpuLabel, memLabel, userLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Label cell(String text, double width) {
        Label label = new Label(text);
        label.getStyleClass().add("process-value");
        label.setMinWidth(width);
        return label;
    }

    private HBox header(String title, String sub) {
        Label t = new Label(title);
        t.getStyleClass().add("card-title");
        Label s = new Label(sub);
        s.getStyleClass().add("micro");
        HBox row = new HBox(10, t, spacer(), s);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("card-head");
        return row;
    }

    private VBox meta(String key, Label value) {
        Label k = new Label(key);
        k.getStyleClass().add("cpu-meta-key");
        value.getStyleClass().add("cpu-meta-val");
        return new VBox(2, k, value);
    }

    private static Label valueLabel() {
        Label label = new Label("—");
        label.getStyleClass().add("cpu-meta-val");
        return label;
    }

    private static Label smaller(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("micro");
        return label;
    }

    private static Region spacer() {
        Region region = new Region();
        HBox.setHgrow(region, Priority.ALWAYS);
        return region;
    }

    private Color sparkColor() {
        return theme == Theme.COMMAND ? Color.web("#38E1FF") : Color.web("#B6F09C");
    }

    private static String cache(long l2, long l3) {
        if (l2 <= 0 && l3 <= 0) {
            return "—";
        }
        if (l2 > 0 && l3 > 0) {
            return "L2 " + mb(l2) + " / L3 " + mb(l3);
        }
        if (l3 > 0) {
            return "L3 " + mb(l3);
        }
        return "L2 " + mb(l2);
    }

    private static String mb(long bytes) {
        if (bytes <= 0) {
            return "—";
        }
        if (bytes < 1024 * 1024) {
            return String.format(Locale.ROOT, "%.0f KiB", bytes / 1024.0);
        }
        return String.format(Locale.ROOT, "%.1f MiB", bytes / 1024.0 / 1024.0);
    }

    private static String fmtFreq(double[] freqs, double fallbackMhz) {
        double sum = 0;
        int count = 0;
        for (double freq : freqs) {
            if (freq > 0) {
                sum += freq;
                count++;
            }
        }
        double mhz = count == 0 ? fallbackMhz : sum / count;
        return mhz <= 0 ? "—" : String.format(Locale.ROOT, "%.2f GHz", mhz / 1000.0);
    }

    private static String fmt0(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }

    private static final java.time.format.DateTimeFormatter CAPTURED =
            java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss").withZone(java.time.ZoneId.systemDefault());

    private final class CoreCard extends VBox {
        private final Label loadValue = new Label("0");
        private final ProgressBar bar = new ProgressBar(0);
        private final Label freqValue = new Label("—");
        private final Label tempValue = new Label("—");
        private final Label state = new Label("OK");

        CoreCard(int index) {
            getStyleClass().add("core-card");
            setMinWidth(126);
            setPrefWidth(142);
            Label number = new Label(String.format(Locale.ROOT, "CORE %02d", index));
            number.getStyleClass().add("core-index");
            state.getStyleClass().add("core-state");
            HBox head = new HBox(6, number, spacer(), state);
            head.setAlignment(Pos.CENTER_LEFT);
            HBox loadRow = new HBox(4, loadValue, new Label("%"));
            loadValue.getStyleClass().add("core-load");
            loadRow.setAlignment(Pos.BASELINE_LEFT);
            bar.getStyleClass().add("bar");
            bar.setMaxWidth(Double.MAX_VALUE);
            HBox footer = new HBox(8, freqValue, tempValue);
            footer.setAlignment(Pos.CENTER_LEFT);
            freqValue.getStyleClass().add("core-detail");
            tempValue.getStyleClass().add("core-detail");
            getChildren().addAll(head, loadRow, bar, footer);
            applyTheme();
        }

        void update(double load, double freq, double temp) {
            loadValue.setText(load < 0 ? "—" : fmt0(load));
            bar.setProgress(load < 0 ? 0 : Math.max(0, Math.min(1, load / 100.0)));
            freqValue.setText(freq <= 0 ? "—" : String.format(Locale.ROOT, "%.2f GHz", freq / 1000.0));
            tempValue.setText(temp <= 0 ? "—" : fmt0(temp) + " °C");
            getStyleClass().removeAll("core-ok", "core-warn", "core-hot", "core-unknown", "core-mid");
            String stateText = "UNKNOWN";
            String stateClass = "core-unknown";
            if (load >= 0 && (load >= HealthThresholds.CPU_DEGRADED || temp >= HealthThresholds.TEMP_DEGRADED)) {
                stateText = "HOT";
                stateClass = "core-hot";
            } else if (load >= 0 && (load >= HealthThresholds.CPU_WATCH || temp >= HealthThresholds.TEMP_WATCH)) {
                stateText = "WARN";
                stateClass = "core-warn";
            } else if (load >= 0) {
                stateText = "OK";
                stateClass = load >= 35 ? "core-ok core-mid" : "core-ok";
            }
            getStyleClass().addAll(stateClass.split(" "));
            state.setText(stateText);
        }

        void applyTheme() {
            state.getStyleClass().removeAll("state-ok", "state-warn", "state-hot");
        }
    }
}
