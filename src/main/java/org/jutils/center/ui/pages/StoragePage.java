package org.jutils.center.ui.pages;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.jutils.center.CenterApp;
import org.jutils.center.core.Privacy;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.i18n.I18n;
import org.jutils.center.i18n.UiText;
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

/** Real storage: root filesystem, usage, temperatures and I/O counters. */
public final class StoragePage implements PageView {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private final VBox node = new VBox(14);
    private final Label updated = new Label();
    private final StorageCard usedCard = new StorageCard("USED", "%");
    private final StorageCard freeCard = new StorageCard("FREE", "GiB");
    private final StorageCard tempCard = new StorageCard("TEMP", "°C");
    private final StorageCard ioCard = new StorageCard("I/O", "MB/s");
    private final Label deviceValue = valueLabel();
    private final Label modelValue = valueLabel();
    private final Label totalValue = valueLabel();
    private final Label usedValue = valueLabel();
    private final Label freeValue = valueLabel();
    private final Label readValue = valueLabel();
    private final Label writeValue = valueLabel();
    private final Label readIopsValue = valueLabel();
    private final Label writeIopsValue = valueLabel();
    private final Label utilValue = valueLabel();
    private final Label thermalValue = valueLabel();
    private final ProgressBar usedBar = new ProgressBar();
    private final ProgressBar utilBar = new ProgressBar();
    private final javafx.scene.text.Text ioNoteText = new javafx.scene.text.Text();
    private final javafx.scene.text.TextFlow ioNote = new javafx.scene.text.TextFlow(ioNoteText);
    private final javafx.scene.text.Text smartNoteText = new javafx.scene.text.Text();
    private final javafx.scene.text.TextFlow smartNote = new javafx.scene.text.TextFlow(smartNoteText);
    private final VBox fsRows = new VBox(8);
    private final CenterApp app;

    public StoragePage(CenterApp app, SystemSnapshot snapshot) {
        this.app = app;
        node.getStyleClass().add("page");
        node.setMinWidth(0);
        Label title = new Label("STORAGE / ROOT");
        title.getStyleClass().add("cpu-live-title");
        updated.getStyleClass().add("micro");
        HBox titleRow = new HBox(10, title, spacer(), updated);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        KpiRow kpis = new KpiRow(usedCard, freeCard, tempCard, ioCard);

        VBox filesystem = card("FILESYSTEM", "ROOT /");
        VBox filesystemBody = body();
        filesystemBody.getChildren().addAll(
                statRow("DEVICE", deviceValue),
                statRow("MODEL", modelValue),
                statRow("TOTAL", totalValue),
                statRow("USED", usedValue),
                bar(usedBar),
                statRow("FREE", freeValue));
        filesystem.getChildren().add(filesystemBody);

        VBox io = card("I/O THROUGHPUT", "OSHI / HWDISKSTORE");
        VBox ioBody = body();
        ioBody.getChildren().addAll(
                statRow("READ", readValue),
                statRow("WRITE", writeValue),
                statRow("READ IOPS", readIopsValue),
                statRow("WRITE IOPS", writeIopsValue),
                statRow("BUSY", utilValue),
                bar(utilBar),
                ioNote);
        ioNoteText.getStyleClass().add("micro");
        io.getChildren().add(ioBody);

        VBox thermal = card("THERMAL / SMART", "SENSORS / PRIVILEGES");
        VBox thermalBody = body();
        smartNoteText.getStyleClass().add("micro");
        smartNote.setMaxWidth(340);
        thermalBody.getChildren().addAll(
                statRow("DISK TEMP", thermalValue),
                smartNote);
        thermal.getChildren().add(thermalBody);

        VBox mounts = card(I18n.get("storage.filesystemsTitle"), I18n.get("storage.filesystemsUnit"));
        VBox mountsBody = body();
        Label smartctlNote = new Label(I18n.get("storage.smartctlNote"));
        smartctlNote.getStyleClass().add("micro");
        smartctlNote.setWrapText(true);
        mountsBody.getChildren().addAll(fsRows, smartctlNote);
        mounts.getChildren().add(mountsBody);

        FlowPane lower = new FlowPane(12, 12);
        lower.prefWrapLengthProperty().bind(node.widthProperty());
        for (Region r : new Region[]{filesystem, io, thermal, mounts}) r.setMinWidth(0);
        node.widthProperty().addListener((obs, old, w) -> {
            if (w.doubleValue() > 0) {
                double a = w.doubleValue();
                filesystem.setPrefWidth(Math.min(460, a));
                io.setPrefWidth(Math.min(500, a));
                thermal.setPrefWidth(Math.min(400, a));
                mounts.setPrefWidth(Math.min(640, a));
            }
        });
        lower.getChildren().addAll(filesystem, io, thermal, mounts);
        filesystem.setPrefWidth(460);
        io.setPrefWidth(500);
        thermal.setPrefWidth(400);
        mounts.setPrefWidth(640);
        for (Region r : new Region[]{filesystem, io, thermal, mounts}) {
            r.setMaxWidth(Double.MAX_VALUE);
        }

        javafx.scene.text.Text noteText = new javafx.scene.text.Text("Filesystem usage comes from the root FileStore. Read/write rates are deltas of "
                + "OSHI HWDiskStore counters. SMART health is not queried here: reading it normally needs "
                + "udisks/polkit or elevated privileges, so the app does not fake a PASS/FAIL.");
        javafx.scene.text.TextFlow note = new javafx.scene.text.TextFlow(noteText);
        noteText.getStyleClass().add("micro");
        note.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(240, node.widthProperty().subtract(48)));

        node.getChildren().addAll(titleRow, kpis, lower, note);
                refresh(snapshot);
    }

    @Override
    public Node node() {
        return node;
    }

    @Override
    public void refresh(SystemSnapshot s) {
                updated.setText("UPDATED " + (s.capturedAt() == null ? "—" : TIME.format(s.capturedAt())));
        boolean known = s.diskUsedPercent() >= 0 && s.diskTotalGb() > 0;
        usedCard.update(known ? fmt0(s.diskUsedPercent()) : "—",
                known ? "root filesystem" : "unavailable", known ? s.diskUsedPercent() / 100.0 : 0);
        freeCard.setBarVisible(false);
        freeCard.update(s.diskFreeGb() >= 0 ? fmt(s.diskFreeGb()) : "—",
                s.diskTotalGb() > 0 ? "of " + fmt(s.diskTotalGb()) + " GiB" : "not reported", 0);
        double temp = s.diskTempC();
        thermalValue.setText(temp > 0 ? fmt0(temp) + " °C" : "N/A");
        tempCard.setBarVisible(false);
        ioCard.setBarVisible(false);
        tempCard.update(temp > 0 ? fmt0(temp) : "—", "disk sensor", temp > 0 ? temp / 100.0 : 0);
        double read = s.diskReadMbps();
        double write = s.diskWriteMbps();
        ioCard.update(read >= 0 ? fmt(read) + " / " + fmt(write) : "—", "read / write MB/s",
                read >= 0 ? Math.min(1, (read + write) / 1000.0) : 0);

        deviceValue.setText(s.diskName().isBlank() ? "—" : s.diskName());
        modelValue.setText(s.diskModel().isBlank() ? "—" : s.diskModel());
        totalValue.setText(known ? fmt(s.diskTotalGb()) + " GiB" : "—");
        usedValue.setText(known ? fmt(s.diskTotalGb() - s.diskFreeGb()) + " GiB" : "—");
        freeValue.setText(s.diskFreeGb() >= 0 ? fmt(s.diskFreeGb()) + " GiB" : "—");
        setProgress(usedBar, known ? s.diskUsedPercent() / 100.0 : 0);
        readValue.setText(read >= 0 ? fmt(read) + " MB/s" : "N/A");
        writeValue.setText(write >= 0 ? fmt(write) + " MB/s" : "N/A");
        readIopsValue.setText(s.diskReadIops() >= 0 ? fmt0(s.diskReadIops()) : "N/A");
        writeIopsValue.setText(s.diskWriteIops() >= 0 ? fmt0(s.diskWriteIops()) : "N/A");
        double util = s.diskUtilPercent();
        utilValue.setText(util >= 0 ? fmt0(util) + " %" : "N/A");
        setProgress(utilBar, util < 0 ? 0 : util / 100.0);
        ioNoteText.setText(util >= 0
                ? "Busy is the share of the interval the device had I/O in flight."
                : "OSHI does not expose I/O counters for this device.");
        smartNoteText.setText(temp > 0
                ? "Temperature from jSensors. SMART health: N/A (not queried without privileges)."
                : "Temperature: N/A. SMART health: N/A (not queried without privileges).");
        fsRows.getChildren().clear();
        if (s.fileSystems() == null || s.fileSystems().isEmpty()) {
            fsRows.getChildren().add(label(I18n.get("storage.fsEmpty"), "micro"));
        } else {
            for (SystemSnapshot.FileSystemSample fs : s.fileSystems()) {
                boolean privacy = app != null && app.privacyMode();
                String device = Privacy.value(fs.device(), privacy);
                String mountPoint = Privacy.scrub(fs.mountPoint(), privacy);
                Label mount = label(mountPoint + (device == null || device.isBlank() ? "" : "  \u00b7  " + device), "mono");
                Label detail = label(fmt(fs.totalGb()) + " GiB \u00b7 "
                        + (fs.freeGb() >= 0 ? fmt(fs.freeGb()) + " GiB " + UiText.t("free") : "\u2014")
                        + (fs.usedPercent() >= 0 ? " \u00b7 " + fmt0(fs.usedPercent()) + " %" : ""), "micro");
                ProgressBar fsBar = new ProgressBar(fs.usedPercent() < 0 ? 0 : fs.usedPercent() / 100.0);
                fsBar.getStyleClass().add("bar");
                fsBar.setMaxWidth(Double.MAX_VALUE);
                fsRows.getChildren().add(new VBox(2, mount, detail, fsBar));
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

    private static Label label(String text, String style) {
        Label label = new Label(text);
        label.getStyleClass().add(style);
        return label;
    }

    private static Label valueLabel() {
        Label label = new Label("—");
        label.getStyleClass().add("mono");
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

    private final class StorageCard extends VBox {
        private final Label value = label("—", "metric");
        private final Label sub = label("", "micro");
        private final ProgressBar bar = new ProgressBar();

        StorageCard(String title, String unit) {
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
