package org.jutils.center.ui.pages;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.jutils.center.CenterApp;
import org.jutils.center.i18n.I18n;
import org.jutils.center.i18n.UiText;
import org.jutils.center.core.Privacy;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.core.SystemSnapshot.ProcessSample;
import org.jutils.center.ui.PageView;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Full process table: 5s CPU delta, RSS, state, threads, user and cmdline. */
public final class ProcessesPage implements PageView {

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault());
    private final VBox node = new VBox(14);
    private final Label updated = new Label();
    private final Label totalValue = new Label("—");
    private final Label runningValue = new Label("—");
    private final Label sleepingValue = new Label("—");
    private final Label threadsValue = new Label("—");
    private final Label topValue = new Label("—");
    private final ObservableList<ProcessSample> source = FXCollections.observableArrayList();
    private final FilteredList<ProcessSample> filtered = new FilteredList<>(source, p -> true);
    private final TableView<ProcessSample> table = new TableView<>();
    private boolean processesPaused;
    private TableColumn<ProcessSample, Number> cpuColumn;
    private TableColumn<ProcessSample, Number> memColumn;
    private Button pauseButton;
    private final TextField search = new TextField();
    private final ComboBox<String> stateFilter = new ComboBox<>();
    private java.time.Instant lastCapturedAt;
    private final CenterApp app;

    public ProcessesPage(CenterApp app, SystemSnapshot snapshot) {
        this.app = app;
        node.getStyleClass().add("page");
        node.setMinWidth(0);
        Label title = new Label("PROCESS TABLE");
        title.getStyleClass().add("cpu-live-title");
        updated.getStyleClass().add("micro");
        HBox titleRow = new HBox(10, title, spacer(), updated);
        titleRow.setAlignment(Pos.CENTER_LEFT);

        VBox summary = new VBox();
        summary.getStyleClass().add("card");
        HBox head = new HBox(8, label("PROCESS TABLE", "card-index"), spacer(),
                label("CPU = 5s DELTA / 100% = 1 LOGICAL CORE", "card-unit"));
        head.getStyleClass().add("card-head");
        head.setAlignment(Pos.CENTER_LEFT);
        FlowPane stats = new FlowPane(30, 12,
                stat("TOTAL", totalValue), stat("RUNNING", runningValue),
                stat("SLEEPING", sleepingValue), stat("THREADS", threadsValue),
                stat("TOP CPU", topValue));
        stats.setAlignment(Pos.CENTER_LEFT);
        stats.prefWrapLengthProperty().bind(node.widthProperty());
        VBox body = new VBox(12, stats);
        body.setPadding(new Insets(12, 0, 0, 0));
        summary.getChildren().addAll(head, body);

        search.setPromptText("Filter by PID, name, user or command…");
        search.getStyleClass().add("process-search");
        search.setPrefWidth(340);
        search.setAccessibleText(UiText.t("Filter processes by PID, name, user or command"));
        stateFilter.getItems().addAll("ALL", "RUNNING", "SLEEPING", "ZOMBIE", "OTHER");
        stateFilter.setValue("ALL");
        stateFilter.getStyleClass().add("process-filter");
        stateFilter.setAccessibleText(UiText.t("Process state filter"));
        stateFilter.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : UiText.t(item));
            }
        });
        stateFilter.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? "" : UiText.t(item));
            }
        });
        javafx.scene.control.ToggleGroup sortGroup = new javafx.scene.control.ToggleGroup();
        javafx.scene.control.ToggleButton sortCpu = new javafx.scene.control.ToggleButton("CPU");
        sortCpu.setToggleGroup(sortGroup);
        sortCpu.setSelected(true);
        sortCpu.getStyleClass().add("btn");
        javafx.scene.control.ToggleButton sortMem = new javafx.scene.control.ToggleButton("MEM");
        sortMem.setToggleGroup(sortGroup);
        sortMem.getStyleClass().add("btn");
        pauseButton = new Button(UiText.t("Pause"));
        pauseButton.getStyleClass().add("btn");
        pauseButton.setOnAction(e -> {
            processesPaused = !processesPaused;
            pauseButton.setText(UiText.t(processesPaused ? "Resume" : "Pause"));
        });
        sortCpu.setOnAction(e -> sortBy(cpuColumn));
        sortMem.setOnAction(e -> sortBy(memColumn));
        FlowPane toolbar = new FlowPane(8, 8, search, stateFilter, sortCpu, sortMem, pauseButton);
        toolbar.prefWrapLengthProperty().bind(node.widthProperty());
        search.setMinWidth(0);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        buildTable();
        VBox tableCard = new VBox(10, toolbar, table);
        tableCard.getStyleClass().add("card");
        VBox.setVgrow(table, Priority.ALWAYS);

        search.textProperty().addListener((obs, old, value) -> applyFilter());
        stateFilter.valueProperty().addListener((obs, old, value) -> applyFilter());

        javafx.scene.text.Text noteText = new javafx.scene.text.Text("CPU is the delta of /proc/<pid>/stat utime+stime between process samples; "
                + "100% is one logical core and values above 100% mean multiple threads are busy. "
                + "RSS is resident memory and may double-count shared pages. State letters: R running, "
                + "S sleeping, D uninterruptible, Z zombie, T stopped, I idle. "
                + "Right-click a process to end it.");
        javafx.scene.text.TextFlow note = new javafx.scene.text.TextFlow(noteText);
        noteText.getStyleClass().add("micro");
        note.maxWidthProperty().bind(javafx.beans.binding.Bindings.max(240, node.widthProperty().subtract(48)));

        node.getChildren().addAll(titleRow, summary, tableCard, note);
                refresh(snapshot);
    }

    private void buildTable() {
        table.getStyleClass().add("process-table");
        table.setPlaceholder(label("No processes match the filter.", "micro"));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setMinHeight(0);

        TableColumn<ProcessSample, Number> pid = new TableColumn<>("PID");
        pid.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue().pid()));
        pid.setPrefWidth(70);
        pid.setMaxWidth(90);

        TableColumn<ProcessSample, String> name = new TableColumn<>("NAME");
        name.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue().name()));
        name.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                String text = empty || value == null ? "" : value;
                if (!empty && getIndex() >= 0 && getTableView() != null
                        && getIndex() < getTableView().getItems().size()) {
                    ProcessSample item = getTableView().getItems().get(getIndex());
                    if (item != null && item.pid() == ProcessHandle.current().pid()) {
                        text = text + " " + I18n.get("processes.thisApp");
                    }
                }
                setText(text);
            }
        });
        name.setPrefWidth(170);
        name.setMinWidth(90);

        TableColumn<ProcessSample, Number> cpu = new TableColumn<>("CPU %");
        cpuColumn = cpu;
        cpu.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue().cpuPercent()));
        cpu.setPrefWidth(90);
        cpu.setMinWidth(70);
        cpu.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(Number value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? "" : value.doubleValue() < 0
                        ? "—" : String.format(Locale.ROOT, "%.1f", value.doubleValue()));
            }
        });

        TableColumn<ProcessSample, Number> memory = new TableColumn<>("MEM MiB");
        memColumn = memory;
        memory.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue().memoryMb()));
        memory.setPrefWidth(110);
        memory.setMinWidth(80);
        memory.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(Number value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? "" : String.format(Locale.ROOT, "%.0f", value.doubleValue()));
            }
        });

        TableColumn<ProcessSample, String> state = new TableColumn<>("STATE");
        state.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue().state()));
        state.setPrefWidth(70);
        state.setMinWidth(55);

        TableColumn<ProcessSample, Number> threads = new TableColumn<>("THREADS");
        threads.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue().threads()));
        threads.setPrefWidth(85);
        threads.setMinWidth(60);

        TableColumn<ProcessSample, String> user = new TableColumn<>("USER");
        user.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue().user()));
        user.setPrefWidth(100);
        user.setMinWidth(60);

        user.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                setText(empty || value == null ? "" : Privacy.value(value, app != null && app.privacyMode()));
            }
        });

        TableColumn<ProcessSample, String> command = new TableColumn<>("COMMAND");
        command.setCellValueFactory(d -> new ReadOnlyObjectWrapper<>(d.getValue().command()));
        command.setPrefWidth(480);
        command.setMinWidth(120);

        command.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(String value, boolean empty) {
                super.updateItem(value, empty);
                String shown = redactCommand(value);
                setText(empty || shown == null ? "" : shown);
            }
        });

        table.getColumns().addAll(pid, name, cpu, memory, state, threads, user, command);
        table.getSortOrder().add(cpu);
        cpu.setSortType(TableColumn.SortType.DESCENDING);
        table.setAccessibleText("Process table. Sort by column, filter by text and state.");

        ContextMenu menu = new ContextMenu();
        MenuItem copy = new MenuItem(UiText.t("Copy row"));
        copy.setOnAction(e -> copySelectedRow());
        MenuItem end = new MenuItem(I18n.get("processes.end"));
        end.setOnAction(e -> endSelected());
        menu.setOnShowing(e -> {
            ProcessSample selected = table.getSelectionModel().getSelectedItem();
            end.setDisable(selected == null || selected.pid() <= 0
                    || selected.pid() == ProcessHandle.current().pid());
        });
        menu.getItems().addAll(copy, end);
        table.setContextMenu(menu);
        table.setOnKeyPressed(e -> {
            if (e.isControlDown() && e.getCode() == KeyCode.C) {
                copySelectedRow();
                e.consume();
            }
        });

        SortedList<ProcessSample> sorted = new SortedList<>(filtered);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
    }

    private void endSelected() {
        ProcessSample p = table.getSelectionModel().getSelectedItem();
        if (p == null || p.pid() <= 0 || p.pid() == ProcessHandle.current().pid()) return;
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                I18n.format("processes.endConfirm", p.name(), p.pid()),
                ButtonType.YES, ButtonType.NO);
        confirm.setTitle(I18n.get("processes.endConfirmTitle"));
        confirm.setHeaderText(null);
        javafx.scene.control.Button noButton = (javafx.scene.control.Button) confirm.getDialogPane().lookupButton(ButtonType.NO);
        if (noButton != null) noButton.setDefaultButton(true);
        if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) return;
        ProcessHandle.of(p.pid()).ifPresent(ProcessHandle::destroy);
    }

    private String redactCommand(String value) {
        return Privacy.command(value, app != null && app.privacyMode());
    }

    public void searchFor(String query) {
        search.setText(query == null ? "" : query);
        applyFilter();
    }

    private void sortBy(TableColumn<ProcessSample, Number> column) {
        if (column == null) return;
        column.setSortType(TableColumn.SortType.DESCENDING);
        table.getSortOrder().setAll(column);
        table.sort();
    }

    public void refreshPrivacy() {
        table.refresh();
    }

    private void copySelectedRow() {
        ProcessSample p = table.getSelectionModel().getSelectedItem();
        if (p == null) return;
        ClipboardContent content = new ClipboardContent();
        content.putString(p.pid() + "\t" + p.name() + "\t" + p.cpuPercent() + "\t"
                + p.memoryMb() + "\t" + p.state() + "\t" + p.threads() + "\t"
                + Privacy.value(p.user(), app != null && app.privacyMode())
                + "\t" + redactCommand(p.command()));
        Clipboard.getSystemClipboard().setContent(content);
    }

    private void applyFilter() {
        String text = search.getText() == null ? "" : search.getText().trim().toLowerCase(Locale.ROOT);
        String state = stateFilter.getValue() == null ? "ALL" : stateFilter.getValue();
        boolean privacy = app != null && app.privacyMode();
        filtered.setPredicate(p -> matchesState(p.state(), state)
                && (text.isBlank()
                || p.name().toLowerCase(Locale.ROOT).contains(text)
                || (privacy ? Privacy.value(p.user(), true) : p.user()).toLowerCase(Locale.ROOT).contains(text)
                || (privacy ? Privacy.command(p.command(), true) : p.command()).toLowerCase(Locale.ROOT).contains(text)
                || String.valueOf(p.pid()).contains(text)));
    }

    private static boolean matchesState(String value, String filter) {
        if ("ALL".equals(filter) || filter == null) {
            return true;
        }
        String state = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        return switch (filter) {
            case "RUNNING" -> "RUNNING".equals(state);
            case "SLEEPING" -> "SLEEPING".equals(state) || "WAITING".equals(state);
            case "ZOMBIE" -> "ZOMBIE".equals(state);
            case "OTHER" -> !"RUNNING".equals(state) && !"SLEEPING".equals(state)
                    && !"WAITING".equals(state) && !"ZOMBIE".equals(state);
            default -> true;
        };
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
        if (processesPaused) {
            return;
        }
        updated.setText("UPDATED " + (s.capturedAt() == null ? "—" : TIME.format(s.capturedAt())));
        if (lastCapturedAt != null && lastCapturedAt.equals(s.capturedAt())) {
            return;
        }
        lastCapturedAt = s.capturedAt();
        List<ProcessSample> incoming = s.allProcesses();
        if (!source.equals(incoming)) {
            ProcessSample selected = table.getSelectionModel().getSelectedItem();
            source.setAll(incoming);
            if (selected != null) {
                for (ProcessSample candidate : incoming) {
                    if (candidate.pid() == selected.pid()) {
                        table.getSelectionModel().select(candidate);
                        table.scrollTo(candidate);
                        break;
                    }
                }
            }
        }
        int running = 0;
        int sleeping = 0;
        int threads = 0;
        ProcessSample top = null;
        for (ProcessSample p : s.allProcesses()) {
            String state = p.state() == null ? "" : p.state().trim().toUpperCase(Locale.ROOT);
            if ("RUNNING".equals(state)) running++;
            if ("SLEEPING".equals(state) || "WAITING".equals(state)) sleeping++;
            threads += Math.max(0, p.threads());
            if (p.cpuPercent() >= 0 && (top == null || p.cpuPercent() > top.cpuPercent())) top = p;
        }
        totalValue.setText(String.valueOf(s.allProcesses().size()));
        runningValue.setText(String.valueOf(running));
        sleepingValue.setText(String.valueOf(sleeping));
        threadsValue.setText(String.valueOf(threads));
        topValue.setText(top == null ? "warming…"
                : top.name() + "  " + String.format(Locale.ROOT, "%.1f", top.cpuPercent()) + " %");
    }

    private HBox stat(String labelText, Label value) {
        VBox box = new VBox(2, label(labelText, "card-title"), value);
        box.setMinWidth(100);
        value.getStyleClass().add("process-stat");
        return new HBox(box);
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
}
