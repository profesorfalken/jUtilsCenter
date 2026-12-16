package org.jutils.center.ui.pages;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.jutils.center.CenterApp;
import org.jutils.center.i18n.UiText;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.core.SystemSnapshot.SensorReading;
import org.jutils.center.ui.PageView;
import org.jutils.center.ui.layout.KpiRow;
import org.jutils.center.ui.Theme;
import org.jutils.center.ui.live.Sparkline;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

/** Real sensors: temperatures, fans, voltage and sensor loads. */
public final class SensorsPage implements PageView {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private final VBox node = new VBox(14);
    private final Label updated = new Label();
    private final SensorCard packageCard = new SensorCard("PACKAGE", "°C");
    private final SensorCard coreCard = new SensorCard("HOTTEST CORE", "°C");
    private final SensorCard fanCard = new SensorCard("FAN", "rpm");
    private final SensorCard diskCard = new SensorCard("NVMe", "°C");
    private final ObservableList<SensorReading> source = FXCollections.observableArrayList();
    private final FilteredList<SensorReading> filtered = new FilteredList<>(source, r -> true);
    private final TableView<SensorReading> table = new TableView<>();
    private final ComboBox<String> kindFilter = new ComboBox<>();
    private final Sparkline history;
    private final Label historyNow = new Label("—");
    private java.time.Instant lastSampleAt;

    public SensorsPage(CenterApp app, SystemSnapshot snapshot) {
        Color color = app.theme() == Theme.COMMAND ? Color.web("#38E1FF") : Color.web("#B6F09C");
        history = new Sparkline(420, 28, color);
        node.getStyleClass().add("page");
        node.setMinWidth(0);

        Label title = new Label("THERMAL / SENSORS");
        title.getStyleClass().add("cpu-live-title");
        updated.getStyleClass().add("micro");
        HBox titleRow = new HBox(10, title, spacer(), updated);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        javafx.scene.text.Text subtitleText = new javafx.scene.text.Text("Temperatures, fans, voltages and sensor loads from jSensors / OSHI.");
        subtitleText.getStyleClass().add("mono");
        javafx.scene.text.TextFlow subtitle = new javafx.scene.text.TextFlow(subtitleText);
        subtitle.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(240, node.widthProperty().subtract(48)));

        KpiRow kpis = new KpiRow(packageCard, coreCard, fanCard, diskCard);

        kindFilter.getItems().addAll("ALL", "TEMPERATURE", "FAN", "VOLTAGE", "LOAD");
        kindFilter.setValue("ALL");
        kindFilter.getStyleClass().add("process-filter");
        kindFilter.setAccessibleText(UiText.t("Sensor kind filter"));
        kindFilter.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : UiText.t(item));
            }
        });
        kindFilter.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : UiText.t(item));
            }
        });
        HBox toolbar = new HBox(8, kindFilter, spacer(),
                label("MISSING READINGS ARE SHOWN AS N/A", "micro"));
        toolbar.setAlignment(Pos.CENTER_LEFT);

        buildTable();
        VBox tableCard = new VBox(10, toolbar, table);
        tableCard.getStyleClass().add("card");
        VBox.setVgrow(table, Priority.ALWAYS);

        HBox historyRow = new HBox(10, label("PACKAGE HISTORY", "kv-key"), history,
                spacer(), historyNow);
        historyRow.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(history, Priority.ALWAYS);
        VBox historyCard = new VBox(8, historyRow);
        historyCard.getStyleClass().add("card");

        kindFilter.valueProperty().addListener((obs, old, value) -> applyFilter());

        javafx.scene.text.Text noteText = new javafx.scene.text.Text("jSensors provides package/core/GPU/disk/motherboard sensors when the platform exposes "
                + "them; OSHI is used as a fallback for CPU temperature, fan and voltage. The app does not infer "
                + "missing sensors: an absent reading stays N/A. Readouts are sampled every 2 s and are not "
                + "calibrated against a lab thermometer.");
        javafx.scene.text.TextFlow note = new javafx.scene.text.TextFlow(noteText);
        noteText.getStyleClass().add("micro");
        note.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(240, node.widthProperty().subtract(48)));

        node.getChildren().addAll(titleRow, subtitle, kpis, tableCard, historyCard, note);
                refresh(snapshot);
    }

    private void buildTable() {
        table.getStyleClass().add("process-table");
        table.setPlaceholder(label("No sensor readings available.", "micro"));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setMinHeight(0);

        TableColumn<SensorReading, String> kind = new TableColumn<>("KIND");
        kind.setCellValueFactory(d -> new javafx.beans.property.ReadOnlyObjectWrapper<>(d.getValue().kind()));
        kind.setPrefWidth(110);
        kind.setMinWidth(80);

        TableColumn<SensorReading, String> chip = new TableColumn<>("CHIP");
        chip.setCellValueFactory(d -> new javafx.beans.property.ReadOnlyObjectWrapper<>(d.getValue().chip()));
        chip.setPrefWidth(160);
        chip.setMinWidth(100);

        TableColumn<SensorReading, String> name = new TableColumn<>("SENSOR");
        name.setCellValueFactory(d -> new javafx.beans.property.ReadOnlyObjectWrapper<>(d.getValue().name()));
        name.setPrefWidth(220);
        name.setMinWidth(130);

        TableColumn<SensorReading, Number> value = new TableColumn<>("VALUE");
        value.setCellValueFactory(d -> new javafx.beans.property.ReadOnlyObjectWrapper<>(d.getValue().value()));
        value.setPrefWidth(90);
        value.setMinWidth(70);
        value.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(Number number, boolean empty) {
                super.updateItem(number, empty);
                setText(empty || number == null ? "" : String.format(Locale.ROOT, "%.1f", number.doubleValue()));
            }
        });

        TableColumn<SensorReading, String> unit = new TableColumn<>("UNIT");
        unit.setCellValueFactory(d -> new javafx.beans.property.ReadOnlyObjectWrapper<>(d.getValue().unit()));
        unit.setPrefWidth(70);
        unit.setMinWidth(50);

        table.getColumns().addAll(kind, chip, name, value, unit);
        table.getSortOrder().add(kind);
        SortedList<SensorReading> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
    }

    private void applyFilter() {
        String kind = kindFilter.getValue();
        filtered.setPredicate(r -> kind == null || "ALL".equals(kind) || kind.equals(r.kind()));
    }

    @Override
    public void setTheme(Theme theme) {
        history.setColor(theme == Theme.COMMAND ? Color.web("#38E1FF") : Color.web("#B6F09C"));
    }

    @Override
    public boolean fillViewport() {
        return true;
    }

    @Override
    public Node node() {
        return node;
    }

    @Override
    public void refresh(SystemSnapshot s) {
                updated.setText("UPDATED " + (s.capturedAt() == null ? "—" : TIME.format(s.capturedAt())));

        double packageTemp = packageTemperature(s);
        double hottest = hottestCore(s);
        double fan = fanRpm(s);
        double disk = s.diskTempC();

        packageCard.setBarVisible(false);
        coreCard.setBarVisible(false);
        diskCard.setBarVisible(false);
        packageCard.update(packageTemp > 0 ? fmt0(packageTemp) : "—",
                packageTemp > 0 ? "CPU package" : "not available", packageTemp > 0 ? packageTemp / 100.0 : 0);
        coreCard.update(hottest > 0 ? fmt0(hottest) : "—",
                hottest > 0 ? "max logical core" : "not available", hottest > 0 ? hottest / 100.0 : 0);
        boolean fanPresent = s.fanRpm() != null
                || s.sensorReadings().stream().anyMatch(r -> "FAN".equals(r.kind()));
        fanCard.update(fan > 0 ? fmt0(fan) : (fanPresent ? "0" : "—"),
                fan > 0 ? "maximum reported" : (fanPresent ? "stopped" : "not available"), 0);
        fanCard.setBarVisible(false);
        diskCard.update(disk > 0 ? fmt0(disk) : "—",
                disk > 0 ? "disk sensor" : "not available", disk > 0 ? disk / 100.0 : 0);

        List<SensorReading> readings = new ArrayList<>(s.sensorReadings());
        if (readings.isEmpty()) {
            readings = fallback(s);
        }
        readings.sort(Comparator.comparing(SensorReading::kind).thenComparing(SensorReading::chip)
                .thenComparing(SensorReading::name));
        if (!source.equals(readings)) {
            source.setAll(readings);
        }

        if (lastSampleAt == null || !lastSampleAt.equals(s.capturedAt())) {
            if (packageTemp > 0) history.add(packageTemp);
            lastSampleAt = s.capturedAt();
        }
        historyNow.setText(packageTemp > 0 ? fmt1(packageTemp) + " °C" : "N/A");
    }

    private static List<SensorReading> fallback(SystemSnapshot s) {
        List<SensorReading> out = new ArrayList<>();
        if (s.temperatureC() > 0) {
            out.add(new SensorReading("OSHI", "Package", "TEMPERATURE", s.temperatureC(), "°C"));
        }
        double[] cores = s.cpuCoreTemps();
        for (int i = 0; i < cores.length; i++) {
            if (cores[i] > 0) {
                out.add(new SensorReading("OSHI", "Core " + i, "TEMPERATURE", cores[i], "°C"));
            }
        }
        if (s.fanRpm() != null && s.fanRpm() >= 0) {
            out.add(new SensorReading("OSHI", "Fan", "FAN", s.fanRpm(), "rpm"));
        }
        if (s.diskTempC() > 0) {
            out.add(new SensorReading("OSHI", "NVMe", "TEMPERATURE", s.diskTempC(), "°C"));
        }
        return out;
    }

    private static double hottestCore(SystemSnapshot s) {
        double best = 0;
        for (SensorReading r : s.sensorReadings()) {
            String chip = r.chip().toLowerCase(Locale.ROOT);
            boolean cpuChip = chip.contains("cpu") || chip.contains("core")
                    || chip.contains("coretemp") || chip.contains("package");
            if ("TEMPERATURE".equals(r.kind()) && cpuChip
                    && r.name().toLowerCase(Locale.ROOT).contains("core")) {
                best = Math.max(best, r.value());
            }
        }
        if (best > 0) return best;
        for (double value : s.cpuCoreTemps()) {
            best = Math.max(best, value);
        }
        return best;
    }

    private static double packageTemperature(SystemSnapshot s) {
        double best = 0;
        for (SensorReading r : s.sensorReadings()) {
            if ("TEMPERATURE".equals(r.kind()) && r.name().toLowerCase(Locale.ROOT).contains("package")) {
                best = Math.max(best, r.value());
            }
        }
        return best > 0 ? best : s.temperatureC();
    }

    private static double fanRpm(SystemSnapshot s) {
        double best = s.fanRpm() == null ? 0 : s.fanRpm();
        for (SensorReading r : s.sensorReadings()) {
            if ("FAN".equals(r.kind())) best = Math.max(best, r.value());
        }
        return best;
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

    private static String fmt0(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }

    private static String fmt1(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private final class SensorCard extends VBox {
        private final Label value = label("—", "metric");
        private final Label sub = label("", "micro");
        private final javafx.scene.control.ProgressBar bar = new javafx.scene.control.ProgressBar();

        SensorCard(String title, String unit) {
            getStyleClass().add("card");
            HBox head = new HBox(8, label(title, "card-title"), spacer(), label(unit, "card-unit"));
            head.getStyleClass().add("card-head");
            HBox valueRow = new HBox(4, value, label(unit, "metric-unit"));
            valueRow.setAlignment(Pos.BOTTOM_LEFT);
            bar.getStyleClass().add("bar");
            bar.setMaxWidth(Double.MAX_VALUE);
            VBox body = new VBox(8);
            body.setPadding(new Insets(12, 0, 0, 0));
            body.getChildren().addAll(valueRow, bar, sub);
            getChildren().addAll(head, body);
            setMaxWidth(Double.MAX_VALUE);
        }

        void setBarVisible(boolean visible) {
            bar.setVisible(visible);
            bar.setManaged(visible);
        }

        void update(String current, String subtitle, double pct) {
            value.setText(current);
            sub.setText(subtitle);
            bar.setProgress(Math.max(0, Math.min(1, pct)));
        }
    }
}
