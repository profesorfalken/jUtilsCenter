package org.jutils.center.ui.pages;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.jutils.center.CenterApp;
import org.jutils.center.i18n.I18n;
import org.jutils.center.core.HealthVerdict;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.core.SystemSnapshot.SecurityCheck;
import org.jutils.center.ui.PageView;
import org.jutils.center.ui.layout.KpiRow;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Read-only security: Secure Boot, TPM, firewall, SSH, ASLR, updates. */
public final class SecurityPage implements PageView {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private final CenterApp app;
    private final VBox node = new VBox(14);
    private final Label updated = new Label();
    private final Label securityLevel = new Label("CHECKING");
    private final Label securitySummary = new Label();
    private final VBox securityBanner = new VBox(4, securityLevel, securitySummary);
    private final InfoCard passCard = new InfoCard("PASS");
    private final InfoCard warnCard = new InfoCard("WARN");
    private final InfoCard failCard = new InfoCard("FAIL");
    private final InfoCard unknownCard = new InfoCard("UNKNOWN");
    private final Button recheck;
    private boolean recheckBusy;
    private java.time.Instant recheckBaseline;
    private java.time.Instant recheckBusyAt;
    private boolean recheckTimedOut;
    private java.time.Instant lastCheckedAt;
    private final ObservableList<SecurityCheck> checks = FXCollections.observableArrayList();
    private final TableView<SecurityCheck> table = new TableView<>();
    private final javafx.scene.text.Text summaryText = new javafx.scene.text.Text();
    private final javafx.scene.text.TextFlow summary = new javafx.scene.text.TextFlow(summaryText);
    private final javafx.scene.text.Text noteText = new javafx.scene.text.Text();
    private final javafx.scene.text.TextFlow note = new javafx.scene.text.TextFlow(noteText);

    public SecurityPage(CenterApp app, SystemSnapshot snapshot) {
        this.app = app;
        node.getStyleClass().add("page");
        node.setMinWidth(0);
        securityBanner.getStyleClass().add("status-band");
        securityLevel.getStyleClass().add("status-level");
        securitySummary.getStyleClass().add("status-summary");
        securitySummary.setWrapText(true);
        Label title = new Label("POSTURE / READ-ONLY");
        title.getStyleClass().add("cpu-live-title");
        updated.getStyleClass().add("micro");
        recheck = new Button(I18n.get("security.recheck"));
        recheck.getStyleClass().add("btn");
        recheck.setOnAction(e -> {
            recheckBusy = true;
            recheckBaseline = lastCheckedAt;
            recheckBusyAt = java.time.Instant.now();
            recheckTimedOut = false;
            recheck.setDisable(true);
            updated.setText(org.jutils.center.i18n.UiText.t("CHECKING…"));
            app.recheckSecurity();
        });
        FlowPane titleRow = new FlowPane(10, 8, title, updated, recheck);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        titleRow.prefWrapLengthProperty().bind(node.widthProperty());
        javafx.scene.text.Text subtitleText = new javafx.scene.text.Text("Read-only posture checks. No sudo, setuid helper or configuration changes.");
        subtitleText.getStyleClass().add("mono");
        javafx.scene.text.TextFlow subtitle = new javafx.scene.text.TextFlow(subtitleText);
        subtitle.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(240, node.widthProperty().subtract(48)));

        KpiRow kpis = new KpiRow(passCard, warnCard, failCard, unknownCard);

        summaryText.getStyleClass().add("section-title");

        buildTable();
        VBox tableCard = new VBox(10, table);
        tableCard.getStyleClass().add("card");
        VBox.setVgrow(table, Priority.ALWAYS);

        noteText.getStyleClass().add("micro");
        note.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(240, node.widthProperty().subtract(48)));
        noteText.setText("Secure Boot is read from EFI variables; TPM/AppArmor/SELinux/ASLR from sysfs/procfs; "
                + "firewall, SSH and updates via read-only commands. If a check needs root, the page reports "
                + "UNKNOWN instead of guessing. This is not a vulnerability scanner or a compliance report. "
                + "Right-click a check to copy its fix command.");

        node.getChildren().addAll(titleRow, subtitle, securityBanner, kpis, summary, tableCard, note);
        refresh(snapshot);
    }

    private void buildTable() {
        table.getStyleClass().add("process-table");
        table.setPlaceholder(label("No security checks available.", "micro"));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setMinHeight(0);

        TableColumn<SecurityCheck, String> name = new TableColumn<>("CHECK");
        name.setCellValueFactory(d -> new javafx.beans.property.ReadOnlyObjectWrapper<>(d.getValue().name()));
        name.setPrefWidth(180);
        name.setMinWidth(110);

        TableColumn<SecurityCheck, String> status = new TableColumn<>("STATUS");
        status.setCellValueFactory(d -> new javafx.beans.property.ReadOnlyObjectWrapper<>(d.getValue().status()));
        status.setPrefWidth(110);
        status.setMinWidth(80);
        status.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty ? "" : value);
                getStyleClass().removeAll("security-pass", "security-warn", "security-fail", "security-unknown");
                if (!empty && value != null) {
                    switch (value) {
                        case "PASS" -> getStyleClass().add("security-pass");
                        case "WARN" -> getStyleClass().add("security-warn");
                        case "FAIL" -> getStyleClass().add("security-fail");
                        case "N/A" -> getStyleClass().add("security-unknown");
                        default -> getStyleClass().add("security-unknown");
                    }
                }
            }
        });

        TableColumn<SecurityCheck, String> detail = new TableColumn<>("DETAIL");
        detail.setCellValueFactory(d -> new javafx.beans.property.ReadOnlyObjectWrapper<>(d.getValue().detail()));
        detail.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                String text = empty || value == null ? "" : org.jutils.center.i18n.UiText.t(value);
                String hint = "";
                if (!empty && getIndex() >= 0 && getTableView() != null
                        && getIndex() < getTableView().getItems().size()) {
                    hint = hintFor(getTableView().getItems().get(getIndex()));
                }
                setText(hint.isEmpty() ? text : text + "  \u00b7  " + hint);
            }
        });
        detail.setPrefWidth(600);
        detail.setMinWidth(150);

        status.setComparator(java.util.Comparator.comparingInt(
                (String v) -> severityRank(v)));
        table.getColumns().addAll(name, status, detail);
        ContextMenu menu = new ContextMenu();
        MenuItem copyFix = new MenuItem(I18n.get("security.copyFix"));
        copyFix.setOnAction(e -> {
            SecurityCheck selected = table.getSelectionModel().getSelectedItem();
            if (selected == null) return;
            String hint = hintFor(selected);
            String text = !hint.isBlank() ? hint : selected.detail();
            if (text == null || text.isBlank()) return;
            ClipboardContent content = new ClipboardContent();
            content.putString(text);
            Clipboard.getSystemClipboard().setContent(content);
        });
        menu.getItems().add(copyFix);
        table.setContextMenu(menu);
        SortedList<SecurityCheck> sorted = new SortedList<SecurityCheck>(checks);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        table.getSortOrder().add(status);
        status.setSortType(TableColumn.SortType.ASCENDING);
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
    public void refreshFreshness() {
        if (recheckBusy && recheckBusyAt != null
                && java.time.Duration.between(recheckBusyAt, java.time.Instant.now()).toSeconds() > 17) {
            recheckBusy = false;
            recheckBusyAt = null;
            recheckTimedOut = true;
            recheck.setDisable(false);
            updated.setText("ERROR \u2014 "
                    + (lastCheckedAt == null ? "\u2014" : TIME.format(lastCheckedAt)));
            securityLevel.getStyleClass().removeAll("status-nominal", "status-watch", "status-degraded",
                    "status-critical", "status-unknown");
            securityBanner.getStyleClass().removeAll("band-nominal", "band-watch", "band-degraded",
                    "band-critical", "band-unknown");
            securityLevel.setText("ERROR");
            securityLevel.getStyleClass().add("status-critical");
            securityBanner.getStyleClass().add("band-critical");
            securitySummary.setText(I18n.get("security.probeFailed") + " "
                    + I18n.format("security.showingOld",
                            lastCheckedAt == null ? "\u2014" : TIME.format(lastCheckedAt)));
            summaryText.setText(I18n.get("security.probeFailed") + " "
                    + I18n.format("security.showingOld",
                            lastCheckedAt == null ? "\u2014" : TIME.format(lastCheckedAt)));
        }
    }

    @Override
    public void refresh(SystemSnapshot s) {
        boolean probeFailed = s.warnings().stream().anyMatch(
                w -> w.contains("security probe"));
        if (recheckBusy && recheckBusyAt != null
                && java.time.Duration.between(recheckBusyAt, java.time.Instant.now()).toSeconds() > 17) {
            recheckBusy = false;
            recheckBusyAt = null;
            recheck.setDisable(false);
            probeFailed = true;
            recheckTimedOut = true;
        }
        if (recheckTimedOut) {
            if (s.securityCheckedAt() != null
                    && !s.securityCheckedAt().equals(recheckBaseline)) {
                recheckTimedOut = false;
                probeFailed = s.warnings().stream().anyMatch(
                        w -> w.contains("security probe"));
            } else {
                probeFailed = true;
            }
        }
        if (s.securityCheckedAt() != null) {
            lastCheckedAt = s.securityCheckedAt();
        }
        if (recheckBusy) {
            if (probeFailed || (s.securityCheckedAt() != null
                    && !s.securityCheckedAt().equals(recheckBaseline))) {
                recheckBusy = false;
                recheckBusyAt = null;
                recheck.setDisable(false);
            } else {
                recheck.setDisable(true);
            }
        }
        updated.setText(recheckBusy
                ? org.jutils.center.i18n.UiText.t("CHECKING…")
                : (probeFailed
                        ? "ERROR \u2014 " + (s.securityCheckedAt() == null ? "\u2014" : TIME.format(s.securityCheckedAt()))
                        : "CHECKED " + (s.securityCheckedAt() == null ? "\u2014" : TIME.format(s.securityCheckedAt()))));
        List<SecurityCheck> list = s.securityChecks();
        if (s.loading() || list.isEmpty()) {
            checks.clear();
            passCard.update("0", "checks passed", 0);
            warnCard.update("0", "need review", 0);
            failCard.update("0", "failed checks", 0);
            unknownCard.update("0", "not verifiable", 0);
            securityBanner.getStyleClass().removeAll("band-nominal", "band-watch", "band-degraded",
                    "band-critical", "band-unknown");
            securityLevel.getStyleClass().removeAll("status-nominal", "status-watch", "status-degraded",
                    "status-critical", "status-unknown");
            if (probeFailed && !recheckBusy) {
                securityLevel.setText("ERROR");
                securitySummary.setText(I18n.get("security.probeFailed"));
            } else if (s.loading() || s.warnings().stream().anyMatch(w -> w.contains("security: collecting") || w.contains("security: refreshing"))) {
                securityLevel.setText("CHECKING");
                securitySummary.setText("security checks not collected yet");
            } else {
                securityLevel.setText("UNKNOWN");
                securitySummary.setText("security checks were not collected");
            }
            securityLevel.getStyleClass().add("status-unknown");
            securityBanner.getStyleClass().add("band-unknown");
            if (probeFailed && !recheckBusy) {
                securityLevel.getStyleClass().removeAll("status-unknown");
                securityBanner.getStyleClass().removeAll("band-unknown");
                securityLevel.getStyleClass().add("status-critical");
                securityBanner.getStyleClass().add("band-critical");
            }
            summaryText.setText(probeFailed && !recheckBusy
                    ? I18n.get("security.probeFailed")
                    : "No security checks are available yet. This is not a PASS.");
            recheck.setDisable(recheckBusy);
            return;
        }
        if (!checks.equals(list)) {
            checks.setAll(list);
        }
        recheck.setDisable(recheckBusy);
        table.setMinHeight(0);
        int pass = 0;
        int warn = 0;
        int fail = 0;
        int unknown = 0;
        int na = 0;
        for (SecurityCheck check : list) {
            switch (check.status()) {
                case "PASS" -> pass++;
                case "WARN" -> warn++;
                case "FAIL" -> fail++;
                case "N/A" -> na++;
                default -> unknown++;
            }
        }
        passCard.update(String.valueOf(pass), "checks passed", pass);
        warnCard.update(String.valueOf(warn), "need review", warn);
        failCard.update(String.valueOf(fail), "failed checks", fail);
        unknownCard.update(String.valueOf(unknown + na), "unknown / N/A", unknown + na);

        securityBanner.getStyleClass().removeAll("band-nominal", "band-watch", "band-degraded",
                "band-critical", "band-unknown");
        securityLevel.getStyleClass().removeAll("status-nominal", "status-watch", "status-degraded",
                "status-critical", "status-unknown");
        if (fail > 0) {
            summaryText.setText(org.jutils.center.i18n.UiText.t(
                    fail + " failed check(s). Review the detail column before making changes.")
                    + " " + I18n.get("security.nextFail"));
            securityLevel.setText("ACTION REQUIRED");
            securityLevel.getStyleClass().add("status-critical");
            securityBanner.getStyleClass().add("band-critical");
        } else if (warn > 0) {
            summaryText.setText(org.jutils.center.i18n.UiText.t(
                    warn + " check(s) need review; the system is not necessarily compromised.")
                    + " " + I18n.get("security.nextWarn"));
            securityLevel.setText("REVIEW");
            securityLevel.getStyleClass().add("status-watch");
            securityBanner.getStyleClass().add("band-watch");
        } else if (HealthVerdict.of(s).security() == HealthVerdict.SecurityLevel.REVIEW) {
            summaryText.setText(org.jutils.center.i18n.UiText.t("No failures reported, but " + unknown
                    + " check(s) could not be verified; see the detail column."));
            securityLevel.setText("REVIEW");
            securityLevel.getStyleClass().add("status-watch");
            securityBanner.getStyleClass().add("band-watch");
        } else if (unknown > 0) {
            summaryText.setText(org.jutils.center.i18n.UiText.t("No failures reported, but " + unknown + " check(s) could not be verified; see the detail column."));
            securityLevel.setText("UNKNOWN");
            securityLevel.getStyleClass().add("status-unknown");
            securityBanner.getStyleClass().add("band-unknown");
        } else if (pass == 0 && na > 0) {
            summaryText.setText("No check could be evaluated; N/A is not a PASS.");
            summaryText.setText(I18n.get("security.noEvaluated"));
            securityLevel.setText("UNKNOWN");
            securityLevel.getStyleClass().add("status-unknown");
            securityBanner.getStyleClass().add("band-unknown");
        } else if (na > 0) {
            summaryText.setText(I18n.format("security.passGaps", na) + " " + I18n.get("security.nextGaps"));
            securityLevel.setText("PASS WITH GAPS");
            securityLevel.getStyleClass().add("status-watch");
            securityBanner.getStyleClass().add("band-watch");
        } else {
            summaryText.setText("All evaluated checks passed.");
            securityLevel.setText("PASS");
            securityLevel.getStyleClass().add("status-nominal");
            securityBanner.getStyleClass().add("band-nominal");
        }
        if (probeFailed) {
            securityLevel.getStyleClass().removeAll("status-nominal", "status-watch", "status-degraded",
                    "status-critical", "status-unknown");
            securityBanner.getStyleClass().removeAll("band-nominal", "band-watch", "band-degraded",
                    "band-critical", "band-unknown");
            securityLevel.setText("ERROR");
            securityLevel.getStyleClass().add("status-critical");
            securityBanner.getStyleClass().add("band-critical");
            summaryText.setText(I18n.get("security.probeFailed") + " "
                    + I18n.format("security.showingOld",
                            s.securityCheckedAt() == null ? "\u2014" : TIME.format(s.securityCheckedAt())));
        }
        securitySummary.setText(org.jutils.center.i18n.UiText.t(pass + " passed  ·  " + warn + " review  ·  " + fail
                + " failed  ·  " + unknown + " unknown  ·  " + na + " N/A"));
        if (probeFailed) {
            securitySummary.setText(I18n.get("security.probeFailed") + " "
                    + I18n.format("security.showingOld",
                            s.securityCheckedAt() == null ? "\u2014" : TIME.format(s.securityCheckedAt())));
        }
    }

    private static String hintFor(SecurityCheck check) {
        if (check == null || (!"WARN".equals(check.status()) && !"FAIL".equals(check.status()))) {
            return "";
        }
        String key = switch (check.name()) {
            case "Secure Boot" -> "security.hint.secureBoot";
            case "TPM" -> "security.hint.tpm";
            case "Firewall" -> "security.hint.firewall";
            case "SSH daemon" -> "security.hint.ssh";
            case "AppArmor" -> "security.hint.appArmor";
            case "SELinux" -> "security.hint.selinux";
            case "ASLR" -> "security.hint.aslr";
            case "Disk encryption" -> "security.hint.encryption";
            case "Pending updates" -> "security.hint.updates";
            default -> "";
        };
        return key.isEmpty() ? "" : I18n.get(key);
    }

    private static int severityRank(String status) {
        if (status == null) return 5;
        return switch (status) {
            case "FAIL" -> 0;
            case "WARN" -> 1;
            case "UNKNOWN" -> 2;
            case "N/A" -> 3;
            case "PASS" -> 4;
            default -> 5;
        };
    }

    private VBox card(String index, String unit) {
        VBox card = new VBox();
        card.getStyleClass().add("card");
        HBox head = new HBox(8, label(index, "card-index"), spacer(), label(unit, "card-unit"));
        head.getStyleClass().add("card-head");
        card.getChildren().add(head);
        return card;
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
            HBox head = new HBox(8, label(title, "card-title"), spacer(), label("READ-ONLY", "card-unit"));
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
            bar.setProgress(Math.max(0, Math.min(1, pct / 10.0)));
        }
    }
}
