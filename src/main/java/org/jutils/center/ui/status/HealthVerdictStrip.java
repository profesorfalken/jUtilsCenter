package org.jutils.center.ui.status;

import org.jutils.center.CenterApp;
import org.jutils.center.core.HealthVerdict;
import org.jutils.center.core.SystemSnapshot;
import org.jutils.center.i18n.I18n;
import org.jutils.center.i18n.UiText;
import org.jutils.center.ui.PageId;

import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Command Deck verdict hero: human headline on the left, the three axes
 * as bars on the right and the next step as primary CTA.
 */
public final class HealthVerdictStrip extends VBox {

    private final CenterApp app;
    private final javafx.scene.text.Text headlineText = new javafx.scene.text.Text("\u2014");
    private final javafx.scene.text.TextFlow headline = new javafx.scene.text.TextFlow(headlineText);
    private final Label performance = new Label("—");
    private final Label security = new Label("—");
    private final Label data = new Label("—");
    private final javafx.scene.text.Text detailText = new javafx.scene.text.Text();
    private final javafx.scene.text.TextFlow detail = new javafx.scene.text.TextFlow(detailText);
    private final Button action = new Button();
    private final ProgressBar performanceBar = new ProgressBar(0);
    private final ProgressBar securityBar = new ProgressBar(0);
    private final ProgressBar dataBar = new ProgressBar(0);
    private org.jutils.center.core.HealthVerdict.Target target =
            org.jutils.center.core.HealthVerdict.Target.NONE;

    public HealthVerdictStrip(CenterApp app) {
        this.app = app;
        getStyleClass().add("verdict-strip");
        headlineText.getStyleClass().add("verdict-headline");
        for (Label chip : new Label[]{performance, security, data}) {
            chip.setMinWidth(132);
        }
        performance.getStyleClass().add("verdict-chip");
        security.getStyleClass().add("verdict-chip");
        data.getStyleClass().add("verdict-chip");
        detailText.getStyleClass().add("verdict-detail");
        detail.setMaxWidth(Double.MAX_VALUE);
        action.getStyleClass().add("btn");
        action.getStyleClass().add("btn-primary");
        action.setVisible(false);
        action.setManaged(false);
        action.setOnAction(e -> {
            switch (target) {
                case SECURITY -> app.showPage(PageId.SECURITY);
                case CPU -> app.showPage(PageId.CPU);
                case MEMORY -> app.showPage(PageId.MEMORY);
                case STORAGE -> app.showPage(PageId.STORAGE);
                case SENSORS -> app.showPage(PageId.SENSORS);
                case DIAGNOSTICS, NONE -> app.showPage(PageId.DIAGNOSTICS);
            }
        });
        for (ProgressBar bar : new ProgressBar[]{performanceBar, securityBar, dataBar}) {
            bar.getStyleClass().add("axis-bar");
            bar.setMaxWidth(Double.MAX_VALUE);
        }
        headline.setMaxWidth(760);
        VBox left = new VBox(10, headline, detail, action);
        left.setMinWidth(240);
        HBox.setHgrow(left, Priority.ALWAYS);
        VBox axes = new VBox(10,
                axisRow(UiText.t("Performance"), performance, performanceBar),
                axisRow(UiText.t("Security"), security, securityBar),
                axisRow(UiText.t("Data"), data, dataBar));
        axes.setPrefWidth(420);
        axes.setMinWidth(240);
        HBox wideHero = new HBox(28, left, axes);
        wideHero.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        VBox narrowHero = new VBox(16, left, axes);
        narrowHero.setMaxWidth(Double.MAX_VALUE);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        wideHero.getChildren().setAll(left, spacer, axes);
        getChildren().add(narrowHero);
        java.util.function.Consumer<Boolean> applyHero = wide -> {
            if (wide) {
                narrowHero.getChildren().removeAll(left, axes);
                wideHero.getChildren().setAll(left, spacer, axes);
                if (getChildren().isEmpty() || getChildren().get(0) != wideHero) {
                    getChildren().setAll(wideHero);
                }
            } else {
                wideHero.getChildren().removeAll(left, spacer, axes);
                narrowHero.getChildren().setAll(left, axes);
                if (getChildren().isEmpty() || getChildren().get(0) != narrowHero) {
                    getChildren().setAll(narrowHero);
                }
            }
        };
        widthProperty().addListener((obs, old, width) -> applyHero.accept(width.doubleValue() >= 1150));
        applyHero.accept(false);
    }

    private HBox axisRow(String name, Label chip, ProgressBar bar) {
        Label label = new Label(name);
        label.getStyleClass().add("micro");
        label.setPrefWidth(86);
        HBox.setHgrow(bar, Priority.ALWAYS);
        return new HBox(10, label, bar, chip);
    }

    public void update(SystemSnapshot snapshot) {
        HealthVerdict verdict = HealthVerdict.of(snapshot);
        performance.setText(I18n.get(perfKey(verdict.performance().name()))
                + (snapshot.cpuLoad() >= 0 ? " \u00b7 " + Math.round(snapshot.cpuLoad()) + "%" : ""));
        long passCount = snapshot.securityChecks().stream().filter(c -> "PASS".equals(c.status())).count();
        security.setText(I18n.get(secKey(verdict.security().name()))
                + (snapshot.securityChecks().isEmpty()
                        ? "" : " \u00b7 " + passCount + "/" + snapshot.securityChecks().size()));
        data.setText(I18n.get(dataKey(verdict.dataQuality().name())));
        applyLevel(performance, performanceBar, verdict.performance().name());
        applyLevel(security, securityBar, verdict.security().name());
        applyLevel(data, dataBar, verdict.dataQuality().name());
        performanceBar.setProgress(clamp(snapshot.cpuLoad() < 0 ? 0 : snapshot.cpuLoad() / 100.0));
        securityBar.setProgress(switch (verdict.security()) {
            case PASS -> 1.0;
            case PASS_WITH_GAPS -> 0.55;
            case REVIEW -> 0.4;
            case ACTION -> 0.15;
            default -> 0.25;
        });
        dataBar.setProgress(switch (verdict.dataQuality()) {
            case COMPLETE -> 1.0;
            case PARTIAL -> 0.6;
            case STALE -> 0.35;
            case LOADING -> 0.2;
            case ERROR -> 0.08;
        });
        headlineText.setText(headlineText(verdict));
        detailText.setText(detailText(verdict, snapshot));
        target = verdict.target();
        String actionText = verdict.action();
        action.setText(actionText);
        action.setVisible(!actionText.isBlank());
        action.setManaged(!actionText.isBlank());
    }

    private static String perfKey(String level) {
        return switch (level) {
            case "NOMINAL" -> "vc.perf.nominal";
            case "WATCH" -> "vc.perf.watch";
            case "DEGRADED" -> "vc.perf.degraded";
            case "CRITICAL" -> "vc.perf.critical";
            default -> "vc.perf.unknown";
        };
    }

    private static String secKey(String level) {
        return switch (level) {
            case "PASS" -> "vc.sec.pass";
            case "PASS_WITH_GAPS" -> "vc.sec.gaps";
            case "REVIEW" -> "vc.sec.review";
            case "ACTION" -> "vc.sec.action";
            default -> "vc.sec.unknown";
        };
    }

    private static String dataKey(String level) {
        return switch (level) {
            case "COMPLETE" -> "vc.data.complete";
            case "PARTIAL" -> "vc.data.partial";
            case "STALE" -> "vc.data.stale";
            case "ERROR" -> "vc.data.error";
            case "LOADING" -> "vc.data.loading";
            default -> "vc.data.unknown";
        };
    }

    private static String headlineText(HealthVerdict verdict) {
        if (verdict.dataQuality() == HealthVerdict.DataQuality.ERROR) {
            return UiText.t("Data unavailable.");
        }
        if (verdict.dataQuality() == HealthVerdict.DataQuality.LOADING) {
            return UiText.t("Collecting data…");
        }
        if (verdict.security() == HealthVerdict.SecurityLevel.ACTION) {
            return UiText.t("Action needed in Security.");
        }
        if (verdict.performance() == org.jutils.center.core.HealthLevel.UNKNOWN
                || verdict.security() == HealthVerdict.SecurityLevel.UNKNOWN) {
            return UiText.t("Not enough data yet.");
        }
        if (verdict.target() == HealthVerdict.Target.NONE) {
            return UiText.t("All systems nominal.");
        }
        if (verdict.performance() == org.jutils.center.core.HealthLevel.DEGRADED
                || verdict.performance() == org.jutils.center.core.HealthLevel.CRITICAL) {
            return UiText.t("Performance needs attention.");
        }
        int issues = 0;
        if (verdict.performance() != org.jutils.center.core.HealthLevel.NOMINAL
                && verdict.performance() != org.jutils.center.core.HealthLevel.UNKNOWN) issues++;
        if (verdict.security() != HealthVerdict.SecurityLevel.PASS
                && verdict.security() != HealthVerdict.SecurityLevel.UNKNOWN) issues++;
        if (verdict.dataQuality() != HealthVerdict.DataQuality.COMPLETE
                && verdict.dataQuality() != HealthVerdict.DataQuality.LOADING) issues++;
        if (issues <= 1) return UiText.t("Mostly healthy. 1 thing to review.");
        return I18n.format("overview.headline.review", issues);
    }

    private static String detailText(HealthVerdict verdict, SystemSnapshot snapshot) {
        if (verdict.dataQuality() == HealthVerdict.DataQuality.ERROR) {
            String text = UiText.t("Data collection failed.");
            String next = verdict.nextStep();
            return next.isBlank() ? text : text + " " + UiText.t(next);
        }
        if (verdict.dataQuality() == HealthVerdict.DataQuality.LOADING) {
            return UiText.t("Collecting data\u2026");
        }
        boolean allNa = snapshot != null && !snapshot.securityChecks().isEmpty()
                && snapshot.securityChecks().stream().allMatch(c -> "N/A".equals(c.status()));
        if (allNa && verdict.security() == HealthVerdict.SecurityLevel.UNKNOWN) {
            return UiText.t("Security checks are not applicable on this platform.");
        }
        java.util.List<String> parts = new java.util.ArrayList<>();
        boolean perfNominal = verdict.performance() == org.jutils.center.core.HealthLevel.NOMINAL;
        boolean dataComplete = verdict.dataQuality() == HealthVerdict.DataQuality.COMPLETE;
        if (perfNominal && dataComplete) {
            parts.add(UiText.t("Performance and data are nominal."));
        } else if (perfNominal) {
            parts.add(UiText.t("Performance is nominal."));
        } else if (dataComplete) {
            parts.add(UiText.t("Data is up to date."));
        }
        parts.add(switch (verdict.security()) {
            case PASS -> UiText.t("Security looks good.");
            case PASS_WITH_GAPS -> UiText.t("Security has hardening gaps worth a minute of your time.");
            case REVIEW -> UiText.t("Security needs a closer look.");
            case ACTION -> UiText.t("Security needs action now.");
            case UNKNOWN -> UiText.t("Security checks have not run yet.");
        });
        switch (verdict.performance()) {
            case WATCH -> parts.add(UiText.t("Performance is worth watching."));
            case DEGRADED, CRITICAL -> parts.add(UiText.t("Performance needs attention."));
            case UNKNOWN -> parts.add(UiText.t("Performance data is not available yet."));
            case NOMINAL -> { }
        }
        switch (verdict.dataQuality()) {
            case PARTIAL -> parts.add(UiText.t("Data is partial right now."));
            case STALE -> parts.add(UiText.t("Data may be stale."));
            default -> { }
        }
        return String.join(" ", parts);
    }

    private static void applyLevel(Label chip, ProgressBar bar, String level) {
        chip.getStyleClass().removeAll("verdict-pass", "verdict-warn", "verdict-fail", "verdict-unknown");
        chip.getStyleClass().add(levelClass(level));
        bar.getStyleClass().removeAll("verdict-pass", "verdict-warn", "verdict-fail", "verdict-unknown");
        bar.getStyleClass().add(levelClass(level));
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }

    private static String levelClass(String value) {
        return switch (value) {
            case "NOMINAL", "COMPLETE", "PASS" -> "verdict-pass";
            case "WATCH", "PARTIAL", "REVIEW", "PASS_WITH_GAPS" -> "verdict-warn";
            case "DEGRADED", "CRITICAL", "ACTION", "ERROR" -> "verdict-fail";
            default -> "verdict-unknown";
        };
    }
}
