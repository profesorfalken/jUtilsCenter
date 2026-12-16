package org.jutils.center.ui.pages;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.jutils.center.CenterApp;
import org.jutils.center.core.Privacy;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.ui.PageView;
import org.jutils.center.ui.layout.KpiRow;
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

/** Real network: interface, IP/MAC, throughput, totals and errors/drops. */
public final class NetworkPage implements PageView {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private final VBox node = new VBox(14);
    private final Label updated = new Label();
    private final NetworkCard rxCard = new NetworkCard("RX", "MB/s");
    private final NetworkCard txCard = new NetworkCard("TX", "MB/s");
    private final NetworkCard totalCard = new NetworkCard("TRANSFERRED", "GiB");
    private final NetworkCard linkCard = new NetworkCard("LINK", "Mbps");
    private final Label ifaceValue = valueLabel();
    private final Label ipValue = valueLabel();
    private final Label macValue = valueLabel();
    private final Label stateValue = valueLabel();
    private final Label speedValue = valueLabel();
    private final Label rxTotalValue = valueLabel();
    private final Label txTotalValue = valueLabel();
    private final Label rxErrorsValue = valueLabel();
    private final CenterApp app;
    private final Label txErrorsValue = valueLabel();
    private final Label rxDropsValue = valueLabel();
    private final Label txDropsValue = valueLabel();
    private final Sparkline rxSpark;
    private final Sparkline txSpark;
    private final javafx.scene.text.Text counterNoteText = new javafx.scene.text.Text();
    private final javafx.scene.text.TextFlow counterNote = new javafx.scene.text.TextFlow(counterNoteText);
    private java.time.Instant lastSampleAt;
    private Theme theme;

    public NetworkPage(CenterApp app, SystemSnapshot snapshot) {
        this.app = app;
        this.theme = app.theme();
        Color rxColor = theme == Theme.COMMAND ? Color.web("#38E1FF") : Color.web("#B6F09C");
        Color txColor = theme == Theme.COMMAND ? Color.web("#FF8A3D") : Color.web("#FFB224");
        rxSpark = new Sparkline(420, 28, rxColor);
        txSpark = new Sparkline(420, 28, txColor);

        node.getStyleClass().add("page");
        node.setMinWidth(0);
        Label title = new Label("NETWORK / LINK");
        title.getStyleClass().add("cpu-live-title");
        updated.getStyleClass().add("micro");
        HBox titleRow = new HBox(10, title, spacer(), updated);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        KpiRow kpis = new KpiRow(rxCard, txCard, totalCard, linkCard);

        VBox iface = card("INTERFACE", "OSHI / NETWORKIF");
        VBox ifaceBody = body();
        ifaceBody.getChildren().addAll(
                statRow("NAME", ifaceValue),
                statRow("IP", ipValue),
                statRow("MAC", macValue),
                statRow("STATE", stateValue),
                statRow("LINK SPEED", speedValue),
                statRow("RX TOTAL", rxTotalValue),
                statRow("TX TOTAL", txTotalValue));
        iface.getChildren().add(ifaceBody);

        VBox traffic = card("TRAFFIC", "RX / TX / 2S");
        VBox trafficBody = body();
        HBox rxRow = new HBox(10, label("RX", "kv-key"), rxSpark);
        HBox txRow = new HBox(10, label("TX", "kv-key"), txSpark);
        HBox.setHgrow(rxSpark, Priority.ALWAYS);
        HBox.setHgrow(txSpark, Priority.ALWAYS);
        rxRow.setAlignment(Pos.CENTER_LEFT);
        txRow.setAlignment(Pos.CENTER_LEFT);
        trafficBody.getChildren().addAll(rxRow, txRow);
        traffic.getChildren().add(trafficBody);

        VBox counters = card("ERRORS / DROPS", "CUMULATIVE");
        VBox countersBody = body();
        countersBody.getChildren().addAll(
                statRow("RX ERRORS", rxErrorsValue),
                statRow("TX ERRORS", txErrorsValue),
                statRow("RX DROPS", rxDropsValue),
                statRow("TX DROPS", txDropsValue));
        counterNoteText.getStyleClass().add("micro");
        counterNote.setMaxWidth(330);
        countersBody.getChildren().add(counterNote);
        counters.getChildren().add(countersBody);

        FlowPane lower = new FlowPane(12, 12);
        lower.prefWrapLengthProperty().bind(node.widthProperty());
        for (Region r : new Region[]{iface, traffic, counters}) r.setMinWidth(0);
        node.widthProperty().addListener((obs, old, w) -> {
            if (w.doubleValue() > 0) {
                double a = w.doubleValue();
                iface.setPrefWidth(Math.min(420, a));
                traffic.setPrefWidth(Math.min(520, a));
                counters.setPrefWidth(Math.min(380, a));
            }
        });
        lower.getChildren().addAll(iface, traffic, counters);
        iface.setPrefWidth(420);
        traffic.setPrefWidth(520);
        counters.setPrefWidth(380);
        for (Region r : new Region[]{iface, traffic, counters}) {
            r.setMaxWidth(Double.MAX_VALUE);
        }

        javafx.scene.text.Text noteText = new javafx.scene.text.Text("RX/TX rates are deltas of OSHI NetworkIF counters. Link speed comes from "
                + "OSHI and is N/A on some Wi-Fi drivers. Errors and drops are cumulative "
                + "since boot, not per interval.");
        javafx.scene.text.TextFlow note = new javafx.scene.text.TextFlow(noteText);
        noteText.getStyleClass().add("micro");
        note.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(240, node.widthProperty().subtract(48)));

        node.getChildren().addAll(titleRow, kpis, lower, note);
                refresh(snapshot);
    }

    @Override
    public void setTheme(Theme theme) {
        this.theme = theme;
        Color rxColor = theme == Theme.COMMAND ? Color.web("#38E1FF") : Color.web("#B6F09C");
        Color txColor = theme == Theme.COMMAND ? Color.web("#FF8A3D") : Color.web("#FFB224");
        rxSpark.setColor(rxColor);
        txSpark.setColor(txColor);
    }

    @Override
    public Node node() {
        return node;
    }

    @Override
    public void refresh(SystemSnapshot s) {
                updated.setText("UPDATED " + (s.capturedAt() == null ? "—" : TIME.format(s.capturedAt())));
        double rx = s.networkRxMbps();
        double tx = s.networkTxMbps();
        rxCard.update(rx >= 0 ? fmt(rx) : "—", "downstream", 0);
        txCard.update(tx >= 0 ? fmt(tx) : "—", "upstream", 0);
        double total = s.networkRxBytes() + s.networkTxBytes();
        totalCard.update(s.networkRxBytes() < 0 || s.networkTxBytes() < 0 ? "—"
                : fmt(total / 1024.0 / 1024.0 / 1024.0), "RX + TX total", 0);
        double speed = s.networkSpeedMbps();
        linkCard.update(speed > 0 ? fmt0(speed) : "N/A", "negotiated", 0);

        ifaceValue.setText(s.networkInterface().isBlank() ? "—" : s.networkInterface());
        ipValue.setText(s.networkIp().isBlank() ? "—" : Privacy.value(s.networkIp(), app.privacyMode()));
        macValue.setText(s.networkMac().isBlank() ? "—" : Privacy.value(s.networkMac(), app.privacyMode()));
        stateValue.setText(s.networkState().isBlank() ? "—" : s.networkState());
        speedValue.setText(speed > 0 ? fmt0(speed) + " Mbps" : "N/A");
        rxTotalValue.setText(s.networkRxBytes() < 0 ? "N/A" : gib(s.networkRxBytes()));
        txTotalValue.setText(s.networkTxBytes() < 0 ? "N/A" : gib(s.networkTxBytes()));
        rxErrorsValue.setText(s.networkRxErrors() < 0 ? "N/A" : String.valueOf(s.networkRxErrors()));
        txErrorsValue.setText(s.networkTxErrors() < 0 ? "N/A" : String.valueOf(s.networkTxErrors()));
        rxDropsValue.setText(s.networkRxDrops() < 0 ? "N/A" : String.valueOf(s.networkRxDrops()));
        txDropsValue.setText(s.networkTxDrops() < 0 ? "N/A" : String.valueOf(s.networkTxDrops()));
        counterNoteText.setText(s.networkRxBytes() < 0
                ? "Network counters are unavailable."
                : "Cumulative since interface start; compare with the interface totals.");

        if (lastSampleAt == null || !lastSampleAt.equals(s.capturedAt())) {
            if (rx >= 0) rxSpark.add(rx);
            if (tx >= 0) txSpark.add(tx);
            lastSampleAt = s.capturedAt();
        }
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

    private static String gib(long bytes) {
        return String.format(Locale.ROOT, "%.2f GiB", bytes / 1024.0 / 1024.0 / 1024.0);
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
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static String fmt0(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }

    private final class NetworkCard extends VBox {
        private final Label value = label("—", "metric");
        private final Label sub = label("", "micro");
        private final ProgressBar bar = new ProgressBar();

        NetworkCard(String title, String unit) {
            getStyleClass().add("card");
            HBox head = new HBox(8, label(title, "card-title"), spacer(), label(unit, "card-unit"));
            head.getStyleClass().add("card-head");
            HBox valueRow = new HBox(4, value, label(unit, "metric-unit"));
            valueRow.setAlignment(Pos.BOTTOM_LEFT);
            bar.getStyleClass().add("bar");
            bar.setMaxWidth(Double.MAX_VALUE);
            bar.setVisible(false);
            bar.setManaged(false);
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
