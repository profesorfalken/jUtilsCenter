package org.jutils.center;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.jutils.center.core.Collector;
import org.jutils.center.core.CollectorFactory;
import org.jutils.center.core.Privacy;
import org.jutils.center.core.SettingsStore;
import org.jutils.center.core.SystemDataService;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.i18n.I18n;
import org.jutils.center.i18n.Language;
import org.jutils.center.i18n.UiText;
import org.jutils.center.ui.PageId;
import org.jutils.center.ui.PageView;
import org.jutils.center.ui.Theme;
import org.jutils.center.ui.pages.CpuPage;
import org.jutils.center.ui.pages.MemoryPage;
import org.jutils.center.ui.pages.NetworkPage;
import org.jutils.center.ui.pages.ProcessesPage;
import org.jutils.center.ui.pages.SensorsPage;
import org.jutils.center.ui.pages.DiagnosticsPage;
import org.jutils.center.ui.pages.SecurityPage;
import org.jutils.center.ui.pages.SoftwarePage;
import org.jutils.center.ui.pages.StoragePage;
import org.jutils.center.ui.pages.OverviewPage;
import org.jutils.center.ui.pages.SettingsPage;
import org.jutils.center.ui.pages.AboutPage;
import org.jutils.center.ui.pages.GroupPage;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Font;
import javafx.geometry.Rectangle2D;
import javafx.stage.Screen;
import javafx.stage.Stage;

import javafx.util.Duration;

/**
 * Common shell, page router, two themes and real data.
 */
public class CenterApp extends Application {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final Map<PageId, PageView> pages = new EnumMap<>(PageId.class);
    private final Map<PageId, Button> navButtons = new EnumMap<>(PageId.class);

    private final SettingsStore settings = new SettingsStore();
    private SystemSnapshot snapshot = SystemSnapshot.collecting();
    private SystemSnapshot lastGoodSnapshot;
    private Collector collector;
    private SystemDataService dataService;
    private boolean mockMode;
    private boolean dataReady;
    private boolean collectorFailed;
    private String lastError = "";
    private java.time.Instant lastErrorAt;
    private boolean lastErrorRecovered;
    private volatile boolean closing;
    private volatile boolean collectorInitTimedOut;
    private boolean privacyMode;
    private SystemSnapshot pendingSnapshot;
    private Scene scene;
    private Stage stage;
    private StackPane root;
    private StackPane pageHost;
    private ScrollPane pageScroll;
    private VBox navBox;
    private Label brandTitle;
    private Label navHint;
    private final List<Label> navLabels = new ArrayList<>();
    private final List<Label> navKeys = new ArrayList<>();

    /** Navigation destination: 8 entries; grouped ones open a GroupPage. */
    private record Destination(PageId route, String titleKey, boolean secondary) {
        String title() {
            return titleKey == null ? route.title() : I18n.get(titleKey);
        }

        boolean contains(PageId id) {
            return groupRoutes(route).contains(id);
        }
    }

    private static final List<Destination> DESTINATIONS = List.of(
            new Destination(PageId.OVERVIEW, null, false),
            new Destination(PageId.CPU, "nav.performance", false),
            new Destination(PageId.STORAGE, "nav.diskNetwork", false),
            new Destination(PageId.PROCESSES, null, false),
            new Destination(PageId.SECURITY, null, false),
            new Destination(PageId.DIAGNOSTICS, "nav.system", true));

    private static java.util.Set<PageId> groupRoutes(PageId destRoute) {
        return switch (destRoute) {
            case CPU -> java.util.Set.of(PageId.CPU, PageId.MEMORY, PageId.SENSORS);
            case STORAGE -> java.util.Set.of(PageId.STORAGE, PageId.NETWORK);
            case DIAGNOSTICS -> java.util.Set.of(PageId.SOFTWARE, PageId.DIAGNOSTICS, PageId.SETTINGS);
            default -> java.util.Set.of(destRoute);
        };
    }
    private Boolean compactMode;
    private volatile double lastLayoutWidth = 0;
    private volatile java.time.Instant lastRestartSamplingAt;
    private Label pageTitle;
    private Label pageSub;
    private Label sourceChip;
    private Label privacyChip;
    private Label dataBanner;
    private Label themeLabel;
    private ComboBox<Theme> themeSelect;
    private ToggleButton crtToggle;
    private Label phaseLabel;
    private Label fkeysLabel;
    private Label settingsKeyLabel;
    private SettingsPage settingsPage;
    private OverviewPage overviewPage;
    private CpuPage cpuPage;
    private MemoryPage memoryPage;
    private StoragePage storagePage;
    private NetworkPage networkPage;
    private ProcessesPage processesPage;
    private SensorsPage sensorsPage;
    private SoftwarePage softwarePage;
    private SecurityPage securityPage;
    private DiagnosticsPage diagnosticsPage;
    private GroupPage performanceGroup;
    private GroupPage diskNetworkGroup;
    private GroupPage systemGroup;
    private AboutPage aboutPage;
    private boolean initialAbout;
    private PageView currentPage;
    private PageId currentPageId = PageId.OVERVIEW;
    private String currentTabKey;
    private Language language = Language.ENGLISH;
    private Theme theme = Theme.COMMAND;
    private Theme initialTheme = Theme.COMMAND;
    private PageId initialPage = PageId.OVERVIEW;
    private Boolean crtOverride;
    private boolean persistSettings;
    private double viewportWidth;
    private double viewportHeight;
    private boolean fullscreen;
    private int autoExit = 0;
    private String viewport;
    private ScheduledExecutorService clockExecutor;
    private volatile boolean clockPaused;
    private String lastBannerState = "";

    public static void main(String[] args) {
        System.out.println("MAIN_EPOCH=" + System.currentTimeMillis());
        launch(args);
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        log("START_MS=" + ms());
        parseArgs();
        I18n.setLocale(language.locale());
        loadFonts();
        parseViewport();

        root = buildShell();
        StackPane sceneRoot = root;
        if (viewport != null) {
            root.setPrefSize(viewportWidth, viewportHeight);
            root.setMinSize(viewportWidth, viewportHeight);
            root.setMaxSize(viewportWidth, viewportHeight);
            StackPane box = new StackPane(root);
            box.setAlignment(Pos.CENTER);
            box.setStyle("-fx-background-color: #000;");
            sceneRoot = box;
        }
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        double initialWidth = Math.max(640, Math.min(1440, screen.getWidth() - 48));
        double initialHeight = Math.max(480, Math.min(840, screen.getHeight() - 48));
        double sceneWidth = viewport != null ? Math.max(initialWidth, viewportWidth + 64) : initialWidth;
        double sceneHeight = viewport != null ? Math.max(initialHeight, viewportHeight + 64) : initialHeight;
        scene = new Scene(sceneRoot, sceneWidth, sceneHeight);
        scene.getStylesheets().addAll(
                getClass().getResource("/org/jutils/center/center.css").toExternalForm(),
                getClass().getResource("/org/jutils/center/theme-command.css").toExternalForm(),
                getClass().getResource("/org/jutils/center/theme-signal.css").toExternalForm());
        applyTheme(initialTheme);

        stage.setTitle(windowTitle(initialTheme));
        if (viewport == null) {
            stage.setMinWidth(680);
            stage.setMinHeight(520);
        }
        scene.setFill(javafx.scene.paint.Color.web("#0B0F14"));
        stage.setScene(scene);
        // Explicit size: without it, JavaFX keeps the stage sized to the
        // scene's preferred size and re-applies it whenever content pref
        // sizes change (snapshot refreshes), undoing a WM maximization.
        stage.setWidth(sceneWidth);
        stage.setHeight(sceneHeight);
        stage.show();
        if (fullscreen) {
            stage.setFullScreenExitHint("");
            stage.setFullScreen(true);
        }
        log("SHOWN_MS=" + ms());
        if (viewport == null) {
            stage.widthProperty().addListener((obs, old, value) -> applyLayout(value.doubleValue()));
            // Guard against scene-pref-driven shrinking (e.g. on hover):
            // if the stage jumps in one step to exactly the scene pref size
            // from a stable size, restore the previous size. Slow user drags
            // (frequent small changes) are unaffected.
            double[] lastW = {sceneWidth};
            double[] lastH = {sceneHeight};
            boolean[] restoring = {false};
            long[] lastChangeAt = {0};
            stage.widthProperty().addListener((obs, old, value) -> {
                if (restoring[0]) return;
                if (stage.isFullScreen() || stage.isMaximized()) { lastW[0] = value.doubleValue(); return; }
                long now = System.currentTimeMillis();
                boolean stable = now - lastChangeAt[0] > 400;
                lastChangeAt[0] = now;
                double pref = scene.getRoot().prefWidth(-1);
                if (stable && Math.abs(value.doubleValue() - pref) <= 2
                        && value.doubleValue() < old.doubleValue() - 4 && lastW[0] > value.doubleValue() + 4) {
                    restoring[0] = true;
                    stage.setWidth(lastW[0]);
                    restoring[0] = false;
                } else {
                    lastW[0] = value.doubleValue();
                }
            });
            stage.heightProperty().addListener((obs, old, value) -> {
                if (restoring[0]) return;
                if (stage.isFullScreen() || stage.isMaximized()) { lastH[0] = value.doubleValue(); return; }
                long now = System.currentTimeMillis();
                boolean stable = now - lastChangeAt[0] > 400;
                lastChangeAt[0] = now;
                double pref = scene.getRoot().prefHeight(stage.getWidth());
                if (stable && Math.abs(value.doubleValue() - pref) <= 2
                        && value.doubleValue() < old.doubleValue() - 4 && lastH[0] > value.doubleValue() + 4) {
                    restoring[0] = true;
                    stage.setHeight(lastH[0]);
                    restoring[0] = false;
                } else {
                    lastH[0] = value.doubleValue();
                }
            });
        }
        Platform.runLater(() -> {
            if (viewport == null) {
                applyLayout(stage.getWidth());
            } else {
                applyLayout(viewportWidth);
            }
            pageHost.requestFocus();
        });

        showPage(initialPage);
        if (initialAbout && systemGroup != null) {
            systemGroup.select("ABOUT");
        }
        startCollectorAsync();
        boolean crtOn = crtOverride != null ? crtOverride : true; // current themes have no CRT effect to persist
        log("CRT_ON=" + crtOn);
        if (!crtOn) {
            setCrt(false);
        }
        persistSettings = true;
        installShortcuts();

        clockExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread thread = new Thread(r, "jutils-ui-clock");
            thread.setDaemon(true);
            return thread;
        });
        clockExecutor.scheduleAtFixedRate(() -> {
            if (closing || clockPaused) {
                return;
            }
            Platform.runLater(() -> {
                if (closing || clockPaused) {
                    return;
                }
                refreshSourceChip();
                if (currentPage != null) {
                    currentPage.refreshFreshness();
                    UiText.localize(currentPage.node());
                }
            });
        }, 2, 2, TimeUnit.SECONDS);
        stage.iconifiedProperty().addListener((obs, old, iconified) -> {
            clockPaused = iconified;
            if (currentPage != null) {
                if (iconified) {
                    currentPage.onHide();
                } else {
                    currentPage.onShow();
                }
            }
        });
        stage.focusedProperty().addListener((obs, old, focused) -> {
            if (dataService != null) {
                dataService.setPaused(!focused || stage.isIconified());
            }
            if (currentPage != null) {
                if (focused) {
                    currentPage.onShow();
                    currentPage.refresh(snapshot);
                } else {
                    currentPage.onHide();
                }
            }
        });
        stage.iconifiedProperty().addListener((obs, old, iconified) -> {
            if (dataService != null) {
                dataService.setPaused(iconified || !stage.isFocused());
            }
        });

        if (autoExit > 0) {
            PauseTransition quit = new PauseTransition(Duration.seconds(autoExit));
            quit.setOnFinished(e -> {
                log("AUTO_EXIT_MS=" + ms());
                Platform.exit();
            });
            quit.play();
        }
    }

    private void startCollectorAsync() {
        ExecutorService init = Executors.newSingleThreadExecutor(r -> {
            Thread thread = new Thread(r, "jutils-collector-init");
            thread.setDaemon(true);
            return thread;
        });
        Future<Collector> future = init.submit(() -> CollectorFactory.create(mockMode));
        Thread waiter = new Thread(() -> {
            try {
                Collector created = future.get(10, TimeUnit.SECONDS);
                Platform.runLater(() -> startDataService(created));
            } catch (TimeoutException e) {
                collectorInitTimedOut = true;
                future.cancel(true);
                init.shutdownNow();
                Platform.runLater(() -> showCollectorInitError(e));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (ExecutionException e) {
                Throwable error = e.getCause() == null ? e : e.getCause();
                Platform.runLater(() -> showCollectorInitError(error));
            } catch (Throwable error) {
                Platform.runLater(() -> showCollectorInitError(error));
            } finally {
                init.shutdown();
            }
        }, "jutils-collector-init-waiter");
        waiter.setDaemon(true);
        waiter.start();
    }

    private void startDataService(Collector created) {
        if (closing || collectorInitTimedOut) {
            closeCollector(created);
            return;
        }
        collector = created;
        log("COLLECTOR=" + collector.getClass().getSimpleName());
        dataService = new SystemDataService(
                collector,
                2000,
                next -> Platform.runLater(() -> applySnapshot(next)),
                error -> Platform.runLater(() -> collectorError(error)));
        dataService.start();
        PauseTransition reveal = new PauseTransition(Duration.seconds(2.5));
        reveal.setOnFinished(e -> {
            dataReady = true;
            if (pendingSnapshot != null) {
                applySnapshot(pendingSnapshot);
            }
        });
        reveal.play();
    }

    private void showCollectorInitError(Throwable error) {
        collectorFailed = true;
        lastError = "collector initialization failed: " + error.getMessage();
        lastErrorAt = java.time.Instant.now();
        lastErrorRecovered = false;
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("jUtils Center");
        alert.setHeaderText("Collector initialization failed");
        alert.setContentText("The background collector could not start.\n\n"
                + error.getClass().getSimpleName() + ": " + error.getMessage()
                + "\n\nTry --mock to verify the UI or check native access.");
        alert.showAndWait();
        Platform.exit();
    }

    private static void closeCollector(Collector value) {
        if (value instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception ignored) {
            }
        }
    }

    @Override
    public void stop() {
        closing = true;
        if (dataService != null) {
            dataService.close();
        } else {
            closeCollector(collector);
        }
        if (clockExecutor != null) {
            clockExecutor.shutdownNow();
        }
        if (currentPage != null) {
            currentPage.onHide();
        }
        log("STOP_MS=" + ms());
    }

    private StackPane buildShell() {
        BorderPane shell = new BorderPane();
        shell.getStyleClass().add("shell");
        shell.setLeft(nav());

        BorderPane content = new BorderPane();
        content.setTop(topbar());
        pageHost = new StackPane();
        pageHost.setAlignment(Pos.TOP_LEFT);
        pageHost.setFocusTraversable(true);
        pageHost.setMaxWidth(Double.MAX_VALUE);
        pageScroll = new ScrollPane(pageHost);
        pageScroll.getStyleClass().add("page-scroll");
        pageScroll.setFitToWidth(true);
        pageScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        pageScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        dataBanner = new Label();
        dataBanner.getStyleClass().add("data-banner");
        dataBanner.setMaxWidth(Double.MAX_VALUE);
        dataBanner.setWrapText(true);
        dataBanner.setVisible(false);
        dataBanner.setManaged(false);
        VBox center = new VBox(dataBanner, pageScroll);
        VBox.setVgrow(pageScroll, Priority.ALWAYS);
        content.setCenter(center);
        content.setBottom(statusbar());
        shell.setCenter(content);

        Region scan = new Region();
        scan.getStyleClass().add("scanlines");
        scan.setMouseTransparent(true);
        Region vignette = new Region();
        vignette.getStyleClass().add("vignette");
        vignette.setMouseTransparent(true);

        StackPane stack = new StackPane(shell, scan, vignette);
        stack.getStyleClass().add("shell-root");
        return stack;
    }

    private VBox nav() {
        navBox = new VBox(0);
        navBox.getStyleClass().add("nav");
        navBox.setPrefWidth(84);
        navBox.setMinWidth(84);
        navBox.setMaxWidth(84);

        brandTitle = label("jUtils", "brand-title");
        themeLabel = label(theme.displayName() + " / " + theme.tagline(), "brand-sub");
        Region brandTile = new Region();
        brandTile.getStyleClass().add("brand-tile");
        VBox brand = new VBox(6, brandTile, brandTitle, themeLabel);
        brand.setAlignment(Pos.CENTER);
        brand.getStyleClass().add("brand");
        navBox.getChildren().add(brand);

        boolean secondaryStarted = false;
        for (Destination dest : DESTINATIONS) {
            if (dest.secondary() && !secondaryStarted) {
                Region gap = new Region();
                gap.setPrefHeight(16);
                navHint = label(I18n.get("app.navHint"), "micro");
                navHint.setPadding(new Insets(10, 16, 14, 16));
                Label systemLabel = label(UiText.t("SYSTEM"), "micro");
                systemLabel.setPadding(new Insets(6, 4, 2, 4));
                navBox.getChildren().addAll(gap, systemLabel);
                secondaryStarted = true;
            }
            Button item = navItem(dest);
            VBox.setVgrow(item, Priority.ALWAYS);
            navButtons.put(dest.route(), item);
            if (dest.secondary() && dest.route() != PageId.SETTINGS) {
                item.getStyleClass().add("nav-secondary");
            }
            navBox.getChildren().add(item);
        }

        Region bottomSpacer = new Region();
        VBox.setVgrow(bottomSpacer, Priority.ALWAYS);
        navBox.getChildren().add(bottomSpacer);
        return navBox;
    }

    private static int iconFontSize(PageId id) {
        // Optical compensation: thin glyphs need a larger nominal size.
        return switch (id) {
            case OVERVIEW, DIAGNOSTICS -> 46;
            case PROCESSES -> 50;
            default -> 40;
        };
    }

    private static String navIcon(PageId id) {
        return switch (id) {
            case OVERVIEW -> "\u25c6";
            case CPU -> "\u25a6";
            case MEMORY -> "\u25a4";
            case STORAGE -> "\u25a5";
            case SENSORS -> "\u25ce";
            case NETWORK -> "\u224b";
            case PROCESSES -> "\u2261";
            case SOFTWARE -> "\u2b21";
            case SECURITY -> "\u26e8";
            case DIAGNOSTICS -> "\u2736";
            case SETTINGS -> "\u2726";
        };
    }

    private Button navItem(Destination dest) {
        PageId id = dest.route();
        Label num = label(navIcon(id), "nav-num");
        num.setStyle("-fx-font-size: " + iconFontSize(id) + "px;");
        Label title = label(dest.title(), "nav-label");
        title.setWrapText(true);
        title.setMaxWidth(76);
        title.setPrefWidth(76);
        title.setAlignment(Pos.CENTER);
        title.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        navLabels.add(title);
        Label key = label(id.shortcut(), "nav-key");
        key.setAlignment(Pos.CENTER);
        navKeys.add(key);
        VBox graphic = new VBox(5, num, title, key);
        graphic.setAlignment(Pos.CENTER);

        Button button = new Button();
        button.setGraphic(graphic);
        button.getStyleClass().add("nav-item");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setMaxHeight(Double.MAX_VALUE);
        button.setOnAction(e -> {
            PageId target = id;
            GroupPage group = groupFor(id);
            boolean wasAbout = group != null && "ABOUT".equals(group.activeKey());
            if (group != null) {
                PageId last = routeFromTabKey(group.activeKey());
                if (last != null) {
                    target = last;
                }
            }
            showPage(target);
            if (wasAbout && group != null) {
                group.select("ABOUT");
            }
        });
        button.setAccessibleText(dest.title() + ", " + id.shortcut());
        return button;
    }

    private HBox topbar() {
        pageTitle = label(I18n.get("page.overview.title"), "page-title");
        pageSub = label(I18n.get("page.overview.subtitle"), "page-sub");
        VBox titles = new VBox(1, pageTitle, pageSub);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        themeSelect = new ComboBox<>(FXCollections.observableArrayList(Theme.values()));
        themeSelect.getStyleClass().add("theme-select");
        themeSelect.setAccessibleText("Theme");
        themeSelect.setValue(theme);
        themeSelect.setPrefWidth(112);
        themeSelect.valueProperty().addListener((obs, old, value) -> {
            if (value != null && value != theme) {
                applyTheme(value);
            }
        });

        sourceChip = label(I18n.get("app.collecting"), "chip");
        privacyChip = label(I18n.get("settings.privacy"), "chip");
        privacyChip.setVisible(false);
        privacyChip.setManaged(false);
        HBox bar = new HBox(14,
                titles, spacer,
                privacyChip,
                sourceChip);
        bar.getStyleClass().add("topbar");
        bar.setPadding(new Insets(6, 20, 6, 20));
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    private HBox statusbar() {
        HBox bar = new HBox(12);
        bar.getStyleClass().add("statusbar");
        bar.setAlignment(Pos.CENTER_LEFT);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        crtToggle = new ToggleButton(I18n.get("app.crtOn"));
        crtToggle.getStyleClass().add("crt-toggle");
        crtToggle.setSelected(true);
        crtToggle.setOnAction(e -> setCrt(crtToggle.isSelected()));

        phaseLabel = label(I18n.get("app.phase0"), "status-text");
        fkeysLabel = label(I18n.get("app.fkeys"), "status-text");
        settingsKeyLabel = label(I18n.get("app.settingsKey"), "status-text");
        bar.getChildren().addAll(
                phaseLabel, spacer, fkeysLabel, settingsKeyLabel, crtToggle);
        return bar;
    }

    public boolean privacyMode() {
        return privacyMode;
    }

    public void setPrivacyMode(boolean value) {
        privacyMode = value;
        settings.savePrivacy(value);
        if (privacyChip != null) {
            privacyChip.setText(I18n.get("settings.privacy"));
            boolean showChip = value && lastLayoutWidth >= 900;
            privacyChip.setVisible(showChip);
            privacyChip.setManaged(showChip);
        }
        if (pages.get(PageId.PROCESSES) instanceof org.jutils.center.ui.pages.ProcessesPage processes) {
            processes.refreshPrivacy();
        }
        if (currentPage != null) {
            currentPage.refresh(snapshot);
        }
    }

    public Language language() {
        return language;
    }

    public void applyLanguage(Language next) {
        if (next == null || next == language) {
            return;
        }
        language = next;
        I18n.setLocale(next.locale());
        settings.saveLanguage(next);
        if (privacyChip != null) {
            privacyChip.setText(I18n.get("settings.privacy"));
        }
        navHint.setText(I18n.get("app.navHint"));
        if (phaseLabel != null) phaseLabel.setText(I18n.get("app.phase0"));
        if (fkeysLabel != null) fkeysLabel.setText(I18n.get("app.fkeys"));
        if (settingsKeyLabel != null) settingsKeyLabel.setText(I18n.get("app.settingsKey"));
        if (crtToggle != null) {
            crtToggle.setText(I18n.get(crtToggle.isSelected() ? "app.crtOn" : "app.crtOff"));
        }
        if (themeLabel != null) {
            themeLabel.setText(theme.displayName() + " / " + theme.tagline());
        }
        if (pageHost != null) {
            pageHost.setAccessibleText(I18n.format("app.pageContent", currentPageId.title()));
        }
        if (themeSelect != null) {
            themeSelect.setAccessibleText(I18n.get("settings.theme"));
        }
        int index = 0;
        for (Destination dest : DESTINATIONS) {
            if (index < navLabels.size()) {
                navLabels.get(index).setText(dest.title());
            }
            Button button = navButtons.get(dest.route());
            if (button != null) {
                button.setAccessibleText(dest.title() + ", " + dest.route().shortcut());
            }
            index++;
        }
        if (stage != null) {
            stage.setTitle(windowTitle(theme));
        }
        PageId target = currentPageId;
        boolean wasAbout = "ABOUT".equals(currentTabKey);
        if (currentPage != null) {
            currentPage.onHide();
        }
        pages.clear();
        overviewPage = null;
        cpuPage = null;
        memoryPage = null;
        storagePage = null;
        networkPage = null;
        processesPage = null;
        sensorsPage = null;
        softwarePage = null;
        securityPage = null;
        diagnosticsPage = null;
        settingsPage = null;
        performanceGroup = null;
        diskNetworkGroup = null;
        systemGroup = null;
        aboutPage = null;
        currentPage = null;
        showPage(target);
        if (wasAbout && systemGroup != null) {
            systemGroup.select("ABOUT");
        }
        refreshSourceChip();
    }

    public void showPage(PageId id) {
        GroupPage group = groupFor(id);
        PageView page = group != null ? group : pageFor(id);
        if (page == currentPage) {
            if (group != null) {
                if (!"ABOUT".equals(currentTabKey)) {
                    group.select(tabKeyFor(id));
                }
                currentPageId = id;
                applyNavActive(id);
            }
            return;
        }
        if (currentPage != null) {
            currentPage.onHide();
        }
        if (group != null) {
            group.select(tabKeyFor(id));
        }
        pageHost.getChildren().setAll(page.node());
        currentPage = page;
        currentPageId = id;
        if (group == null) {
            currentTabKey = null;
            boolean fill = page.fillViewport();
            pageScroll.setFitToHeight(fill);
            pageScroll.setVbarPolicy(fill
                    ? ScrollPane.ScrollBarPolicy.NEVER : ScrollPane.ScrollBarPolicy.AS_NEEDED);
            page.onShow();
            page.refresh(snapshot);
            pageTitle.setText(id.title());
            pageSub.setText(id.subtitle());
        } else {
            onGroupTabChanged(group, group.activeKey(), group.activePage());
            page.onShow();
            page.refresh(snapshot);
        }
        UiText.localize(page.node());
        if (collectorFailed && lastGoodSnapshot == null && page == overviewPage) {
            overviewPage.showError(lastError);
        }
        pageScroll.setVvalue(0);
        pageHost.setAccessibleText(I18n.format("app.pageContent", currentPageId.title()));
        applyNavActive(id);
    }

    private void applyNavActive(PageId id) {
        for (Map.Entry<PageId, Button> entry : navButtons.entrySet()) {
            entry.getValue().getStyleClass().remove("nav-active");
            Destination dest = destinationForRoute(entry.getKey());
            if (dest != null && dest.contains(id)) {
                entry.getValue().getStyleClass().add("nav-active");
            }
        }
    }

    private static Destination destinationForRoute(PageId route) {
        for (Destination dest : DESTINATIONS) {
            if (dest.route() == route) {
                return dest;
            }
        }
        return null;
    }

    public void onGroupTabChanged(GroupPage group, String key, PageView activePage) {
        currentTabKey = key;
        boolean fill = activePage.fillViewport();
        if (pageScroll != null) {
            pageScroll.setFitToHeight(fill);
            pageScroll.setVbarPolicy(fill
                    ? ScrollPane.ScrollBarPolicy.NEVER : ScrollPane.ScrollBarPolicy.AS_NEEDED);
        }
        PageId route = routeFromTabKey(key);
        if (route != null) {
            currentPageId = route;
            if (pageTitle != null) {
                pageTitle.setText(route.title());
            }
            if (pageSub != null) {
                pageSub.setText(route.subtitle());
            }
        } else {
            if (pageTitle != null) {
                pageTitle.setText(I18n.get("about.title"));
            }
            if (pageSub != null) {
                pageSub.setText(I18n.get("about.subtitle"));
            }
        }
        if (pageHost != null && pageTitle != null) {
            pageHost.setAccessibleText(I18n.format("app.pageContent", pageTitle.getText()));
        }
    }

    private static PageId routeFromTabKey(String key) {
        try {
            return PageId.valueOf(key);
        } catch (Exception e) {
            return null;
        }
    }

    public SystemSnapshot currentSnapshot() {
        return snapshot;
    }

    private PageView pageFor(PageId id) {
        return pages.computeIfAbsent(id, this::createPage);
    }

    private GroupPage groupFor(PageId id) {
        return switch (id) {
            case CPU, MEMORY, SENSORS -> performanceGroup();
            case STORAGE, NETWORK -> diskNetworkGroup();
            case SOFTWARE, DIAGNOSTICS, SETTINGS -> systemGroup();
            default -> null;
        };
    }

    private static String tabKeyFor(PageId id) {
        return id.name();
    }

    private GroupPage performanceGroup() {
        if (performanceGroup == null) {
            performanceGroup = new GroupPage(this, List.of(
                    new GroupPage.Tab("CPU", PageId.CPU.title() + " · " + PageId.CPU.shortcut(), () -> pageFor(PageId.CPU)),
                    new GroupPage.Tab("MEMORY", PageId.MEMORY.title() + " · " + PageId.MEMORY.shortcut(), () -> pageFor(PageId.MEMORY)),
                    new GroupPage.Tab("SENSORS", PageId.SENSORS.title() + " · " + PageId.SENSORS.shortcut(), () -> pageFor(PageId.SENSORS))),
                    "CPU");
        }
        return performanceGroup;
    }

    private GroupPage diskNetworkGroup() {
        if (diskNetworkGroup == null) {
            diskNetworkGroup = new GroupPage(this, List.of(
                    new GroupPage.Tab("STORAGE", PageId.STORAGE.title() + " · " + PageId.STORAGE.shortcut(), () -> pageFor(PageId.STORAGE)),
                    new GroupPage.Tab("NETWORK", PageId.NETWORK.title() + " · " + PageId.NETWORK.shortcut(), () -> pageFor(PageId.NETWORK))),
                    "STORAGE");
        }
        return diskNetworkGroup;
    }

    private GroupPage systemGroup() {
        if (systemGroup == null) {
            systemGroup = new GroupPage(this, List.of(
                    new GroupPage.Tab("SOFTWARE", PageId.SOFTWARE.title() + " · " + PageId.SOFTWARE.shortcut(), () -> pageFor(PageId.SOFTWARE)),
                    new GroupPage.Tab("DIAGNOSTICS", PageId.DIAGNOSTICS.title() + " · " + PageId.DIAGNOSTICS.shortcut(), () -> pageFor(PageId.DIAGNOSTICS)),
                    new GroupPage.Tab("ABOUT", I18n.get("about.title"), () -> aboutPage()),
                    new GroupPage.Tab("SETTINGS", PageId.SETTINGS.title() + " · " + PageId.SETTINGS.shortcut(), () -> pageFor(PageId.SETTINGS))),
                    "DIAGNOSTICS");
        }
        return systemGroup;
    }

    private AboutPage aboutPage() {
        if (aboutPage == null) {
            aboutPage = new AboutPage(this, snapshot);
        }
        return aboutPage;
    }

    private PageView createPage(PageId id) {
        return switch (id) {
            case OVERVIEW -> {
                overviewPage = new OverviewPage(this, snapshot);
                yield overviewPage;
            }
            case CPU -> {
                cpuPage = new CpuPage(this, snapshot);
                yield cpuPage;
            }
            case MEMORY -> {
                memoryPage = new MemoryPage(this, snapshot);
                yield memoryPage;
            }
            case STORAGE -> {
                storagePage = new StoragePage(this, snapshot);
                yield storagePage;
            }
            case NETWORK -> {
                networkPage = new NetworkPage(this, snapshot);
                yield networkPage;
            }
            case DIAGNOSTICS -> {
                diagnosticsPage = new DiagnosticsPage(this, snapshot);
                yield diagnosticsPage;
            }
            case SECURITY -> {
                securityPage = new SecurityPage(this, snapshot);
                yield securityPage;
            }
            case SOFTWARE -> {
                softwarePage = new SoftwarePage(this, snapshot);
                yield softwarePage;
            }
            case SENSORS -> {
                sensorsPage = new SensorsPage(this, snapshot);
                yield sensorsPage;
            }
            case PROCESSES -> {
                processesPage = new ProcessesPage(this, snapshot);
                yield processesPage;
            }
            case SETTINGS -> {
                settingsPage = new SettingsPage(this);
                yield settingsPage;
            }
        };
    }

    private void applySnapshot(SystemSnapshot next) {
        pendingSnapshot = next;
        if (!dataReady) {
            return;
        }
        snapshot = next;
        if (!next.failed() && !next.loading()) {
            lastGoodSnapshot = next;
        }
        if (collectorFailed && lastErrorAt != null) {
            lastErrorRecovered = true;
        }
        collectorFailed = false;
        refreshSourceChip();
        updateSecurityBadge(next);
        if (currentPage != null && (stage == null || stage.isFocused())) {
            currentPage.refresh(next);
            UiText.localize(currentPage.node());
        }
    }

    private void updateSecurityBadge(SystemSnapshot snapshot) {
        Button button = navButtons.get(PageId.SECURITY);
        if (button == null) {
            return;
        }
        button.getStyleClass().removeAll("nav-alert", "nav-review");
        var level = org.jutils.center.core.HealthVerdict.of(snapshot).security();
        if (level == org.jutils.center.core.HealthVerdict.SecurityLevel.ACTION) {
            button.getStyleClass().add("nav-alert");
        } else if (level == org.jutils.center.core.HealthVerdict.SecurityLevel.REVIEW || level == org.jutils.center.core.HealthVerdict.SecurityLevel.PASS_WITH_GAPS) {
            button.getStyleClass().add("nav-review");
        }
        Button softwareButton = navButtons.get(PageId.DIAGNOSTICS);
        if (softwareButton != null) {
            softwareButton.getStyleClass().removeAll("nav-alert", "nav-review");
            if (snapshot.software().pendingUpdates() > 0) {
                softwareButton.getStyleClass().add("nav-review");
            }
        }
    }

    /** Navigates to Processes with the search applied (deep link from Overview). */
    public void openProcessesSearch(String query) {
        showPage(PageId.PROCESSES);
        if (pages.get(PageId.PROCESSES) instanceof org.jutils.center.ui.pages.ProcessesPage processes) {
            processes.searchFor(query);
        }
    }

    public void restartSampling() {
        java.time.Instant now = java.time.Instant.now();
        if (lastRestartSamplingAt != null
                && java.time.Duration.between(lastRestartSamplingAt, now).toSeconds() < 3) {
            return;
        }
        lastRestartSamplingAt = now;
        if (dataService != null) {
            dataService.restartSampling();
        }
    }

    public void recheckSecurity() {
        if (dataService != null) {
            dataService.recheck();
        }
    }

    public String lastCollectorError() {
        return lastError;
    }

    public String lastCollectorErrorDetail() {
        if (lastError == null || lastError.isBlank()) return "";
        String when = lastErrorAt == null ? ""
                : java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")
                        .withZone(java.time.ZoneId.systemDefault()).format(lastErrorAt) + " \u2014 ";
        return when + lastError + (lastErrorRecovered ? " " + UiText.t("(recovered)") : "");
    }

    public void clearLastError() {
        lastError = "";
        lastErrorAt = null;
        lastErrorRecovered = false;
        collectorFailed = false;
        if (lastGoodSnapshot != null) {
            snapshot = lastGoodSnapshot;
            if (currentPage != null) {
                currentPage.refresh(snapshot);
                UiText.localize(currentPage.node());
            }
            if (overviewPage != null) {
                overviewPage.refresh(snapshot);
            }
        } else {
            snapshot = SystemSnapshot.collecting();
            if (overviewPage != null) {
                overviewPage.refresh(snapshot);
            }
            if (currentPage != null && currentPage != (PageView) overviewPage) {
                currentPage.refresh(snapshot);
            }
        }
        refreshSourceChip();
    }

    private void collectorError(Throwable error) {
        log("COLLECTOR_ERROR=" + error);
        collectorFailed = true;
        lastError = error == null ? "" : String.valueOf(error.getMessage() == null
                ? error.getClass().getSimpleName() : error.getMessage());
        lastErrorAt = java.time.Instant.now();
        lastErrorRecovered = false;
        if (!dataReady) {
            dataReady = true;
        }
        // Publish a failed copy of the last snapshot so every page/eje Data
        // reflects ERROR instead of silently keeping the previous verdict.
        snapshot = snapshot.asFailed(lastError.isBlank() ? "collector error" : lastError);
        if (currentPage != null) {
            currentPage.refresh(snapshot);
            UiText.localize(currentPage.node());
        }
        if (overviewPage != null) {
            if (lastGoodSnapshot == null) {
                overviewPage.showError(lastError);
            } else {
                overviewPage.refresh(snapshot);
            }
        }
        refreshSourceChip();
    }

    private void refreshSourceChip() {
        if (sourceChip == null) {
            return;
        }
        boolean stale = false;
        long age = -1;
        String chipText;
        if (collectorFailed) {
            chipText = I18n.get("app.error");
        } else if (snapshot == null || snapshot.loading()) {
            chipText = I18n.get("app.collecting");
        } else if (dataService != null && dataService.paused()) {
            chipText = I18n.get("app.paused");
        } else if (mockMode) {
            chipText = I18n.get("app.mock");
        } else {
            age = java.time.Duration.between(snapshot.capturedAt(), java.time.Instant.now()).toMillis();
            boolean pausedByFocus = dataService != null && dataService.paused();
            stale = age > 6_000 && !pausedByFocus;
            chipText = I18n.get(stale ? "app.stale" : "app.live");
        }
        setTextIfChanged(sourceChip, chipText);
        if (dataBanner != null) {
            String state;
            String bannerText;
            if (collectorFailed) {
                state = "error";
                bannerText = I18n.get("app.error") + " — " + (lastError.isBlank()
                        ? I18n.get("app.collectorErrorDetail") : Privacy.scrub(lastError, privacyMode));
            } else if (stale) {
                state = "stale";
                bannerText = I18n.get("app.stale") + " — "
                        + I18n.format("app.staleDetail", age / 1000);
            } else {
                state = "none";
                bannerText = "";
            }
            if (!state.equals(lastBannerState)) {
                dataBanner.getStyleClass().removeAll("data-banner-error", "data-banner-stale");
                if ("error".equals(state)) dataBanner.getStyleClass().add("data-banner-error");
                if ("stale".equals(state)) dataBanner.getStyleClass().add("data-banner-stale");
                boolean show = !"none".equals(state);
                dataBanner.setVisible(show);
                dataBanner.setManaged(show);
                lastBannerState = state;
            }
            setTextIfChanged(dataBanner, bannerText);
        }
    }

    private static void setTextIfChanged(Label label, String text) {
        if (label != null && text != null && !text.equals(label.getText())) {
            label.setText(text);
        }
    }

    public void applyTheme(Theme next) {
        theme = next;
        log("THEME_APPLIED=" + next.displayName());
        if (root == null) {
            return;
        }
        for (Theme candidate : Theme.values()) {
            root.getStyleClass().remove(candidate.styleClass());
        }
        root.getStyleClass().add(next.styleClass());
        themeLabel.setText(next.displayName() + " / " + next.tagline());
        if (themeSelect.getValue() != next) {
            themeSelect.setValue(next);
        }
        if (stage != null) {
            stage.setTitle(windowTitle(next));
        }
        if (crtToggle != null) {
            crtToggle.setVisible(false);
            crtToggle.setManaged(false);
        }
        if (persistSettings) {
            settings.saveTheme(next);
        }
        for (PageView page : pages.values()) {
            page.setTheme(next);
        }
        if (settingsPage != null) {
            settingsPage.sync(next);
        }
    }

    public void setCrt(boolean on) {
        if (root == null) {
            return;
        }
        if (on) {
            root.getStyleClass().remove("crt-off");
        } else {
            root.getStyleClass().add("crt-off");
        }
        crtToggle.setSelected(on);
        crtToggle.setText(I18n.get(on ? "app.crtOn" : "app.crtOff"));
        if (persistSettings) {
            settings.saveCrt(on);
        }
    }

    private String windowTitle(Theme value) {
        return "jUtils Center · " + value.displayName();
    }

    public boolean crtOn() {
        return root == null || !root.getStyleClass().contains("crt-off");
    }

    public Theme theme() {
        return theme;
    }

    private void applyLayout(double width) {
        boolean compact = width < 1120;
        lastLayoutWidth = width;
        if (privacyChip != null) {
            boolean showChip = privacyMode && width >= 900;
            privacyChip.setVisible(showChip);
            privacyChip.setManaged(showChip);
        }
        if (compactMode != null && compactMode == compact) {
            return;
        }
        compactMode = compact;
        if (navBox != null) {
            if (privacyChip != null) {
                boolean showChip = privacyMode && width >= 900;
                privacyChip.setVisible(showChip);
                privacyChip.setManaged(showChip);
            }
            navBox.setPrefWidth(compact ? 64 : 84);
            navBox.setMinWidth(compact ? 64 : 84);
            navBox.setMaxWidth(compact ? 64 : 84);
        }
        if (brandTitle != null) {
            brandTitle.setVisible(!compact);
            brandTitle.setManaged(!compact);
        }
        if (themeLabel != null) {
            themeLabel.setVisible(false);
            themeLabel.setManaged(false);
        }
        if (navHint != null) {
            navHint.setVisible(false);
            navHint.setManaged(false);
        }
        for (Label navLabel : navLabels) {
            navLabel.setVisible(!compact);
            navLabel.setManaged(!compact);
        }
        for (Label navKey : navKeys) {
            navKey.setVisible(!compact);
            navKey.setManaged(!compact);
        }
        if (root != null) {
            root.getStyleClass().remove("compact-nav");
            if (compact) {
                root.getStyleClass().add("compact-nav");
            }
        }
    }

    private void parseViewport() {
        if (viewport == null) {
            return;
        }
        String[] parts = viewport.split("x");
        if (parts.length != 2) {
            log("VIEWPORT_INVALID=" + viewport);
            viewport = null;
            return;
        }
        try {
            double w = Double.parseDouble(parts[0]);
            double h = Double.parseDouble(parts[1]);
            if (w < 640 || w > 3840 || h < 480 || h > 2160) {
                log("VIEWPORT_OUT_OF_RANGE=" + viewport);
                viewport = null;
                return;
            }
            viewportWidth = w;
            viewportHeight = h;
            log("VIEWPORT=" + (int) w + "x" + (int) h);
        } catch (NumberFormatException e) {
            log("VIEWPORT_INVALID=" + viewport);
            viewport = null;
        }
    }

    private void installShortcuts() {
        KeyCode[] keys = {
            KeyCode.F1, KeyCode.F2, KeyCode.F3, KeyCode.F4, KeyCode.F5,
            KeyCode.F6, KeyCode.F7, KeyCode.F8, KeyCode.F9, KeyCode.F10, KeyCode.F11
        };
        PageId[] ids = PageId.values();
        for (int i = 0; i < keys.length && i < ids.length; i++) {
            PageId id = ids[i];
            scene.getAccelerators().put(new KeyCodeCombination(keys[i]), () -> showPage(id));
        }
        scene.getAccelerators().put(
                new KeyCodeCombination(KeyCode.COMMA, KeyCombination.CONTROL_DOWN),
                () -> showPage(PageId.SETTINGS));
    }

    private void parseArgs() {
        initialTheme = settings.theme(Theme.COMMAND);
        language = settings.language(Language.ENGLISH);
        privacyMode = settings.privacy(false);
        for (String arg : getParameters().getRaw()) {
            if (arg.equals("--privacy") || arg.equals("--privacy=on")) {
                privacyMode = true;
            } else if (arg.equals("--privacy=off")) {
                privacyMode = false;
            } else if (arg.startsWith("--lang=")) {
                language = Language.fromCode(arg.substring("--lang=".length()), language);
            } else if (arg.startsWith("--theme=")) {
                String value = arg.substring("--theme=".length()).trim().toLowerCase();
                if (value.equals("signal")) {
                    initialTheme = Theme.SIGNAL;
                } else if (value.equals("command")) {
                    initialTheme = Theme.COMMAND;
                } else {
                    log("THEME_INVALID=" + value);
                }
            } else if (arg.equals("--crt=off")) {
                crtOverride = false;
            } else if (arg.equals("--crt=on")) {
                crtOverride = true;
            } else if (arg.startsWith("--crt=")) {
                log("CRT_INVALID=" + arg);
            } else if (arg.equals("--fullscreen")) {
                fullscreen = true;
            } else if (arg.equals("--mock")) {
                mockMode = true;
            } else if (arg.startsWith("--auto-exit=")) {
                try {
                    autoExit = Math.max(0, Integer.parseInt(arg.substring("--auto-exit=".length())));
                } catch (NumberFormatException e) {
                    log("AUTO_EXIT_INVALID=" + arg);
                    autoExit = 0;
                }
            } else if (arg.startsWith("--viewport=")) {
                viewport = arg.substring("--viewport=".length());
            } else if (arg.startsWith("--page=")) {
                String value = arg.substring("--page=".length()).trim().toLowerCase();
                if (value.equals("about")) {
                    initialPage = PageId.DIAGNOSTICS;
                    initialAbout = true;
                } else {
                    initialAbout = false;
                }
                for (PageId id : PageId.values()) {
                    if (id.key().equals(value)) {
                        initialPage = id;
                    }
                }
            }
        }
        theme = initialTheme;
    }

    private static void loadFonts() {
        for (String file : new String[]{
            "VT323-Regular.ttf", "Barlow-Regular.ttf", "Barlow-Medium.ttf",
            "Barlow-SemiBold.ttf", "IBMPlexMono-Regular.ttf", "IBMPlexMono-Medium.ttf"}) {
            try (var in = CenterApp.class.getResourceAsStream("/org/jutils/center/fonts/" + file)) {
                if (in == null) {
                    log("FONT_MISSING=" + file);
                    continue;
                }
                Font font = Font.loadFont(in, 12);
                log("FONT=" + file + " -> " + (font == null ? "null" : font.getFamily()));
            } catch (Exception e) {
                log("FONT_ERROR=" + file + " " + e);
            }
        }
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

    private static long ms() {
        return (System.nanoTime() - T0) / 1_000_000L;
    }

    private static final long T0 = System.nanoTime();

    private static void log(String message) {
        System.out.println(message);
        System.out.flush();
    }
}
