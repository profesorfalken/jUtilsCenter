package org.jutils.center.ui.layout;

import javafx.scene.Node;
import javafx.scene.layout.FlowPane;

/** KPI row: cards sized from the real available width; wraps without overflowing. */
public final class KpiRow extends FlowPane {

    private static final double GAP = 12;

    public KpiRow(Node... cards) {
        super(GAP, GAP);
        getStyleClass().add("kpi-row");
        setMaxWidth(Double.MAX_VALUE);
        setMinWidth(0);
        for (Node card : cards) {
            if (card instanceof javafx.scene.layout.Region region) {
                region.setMinWidth(0);
                region.setMaxWidth(Double.MAX_VALUE);
            }
        }
        getChildren().addAll(cards);
        prefWrapLengthProperty().bind(widthProperty());
        widthProperty().addListener((obs, old, value) -> relayout(value.doubleValue()));
        relayout(1100);
    }

    private void relayout(double width) {
        if (width <= 0) return;
        int count = getChildren().size();
        int columns;
        if (count == 5) {
            columns = width >= 1400 ? 5 : width >= 900 ? 3 : width >= 560 ? 2 : 1;
        } else {
            columns = width >= 1100 ? 4 : width >= 560 ? 2 : 1;
        }
        double tile = (width - GAP * (columns - 1)) / columns;
        for (Node card : getChildren()) {
            if (card instanceof javafx.scene.layout.Region region) {
                region.setPrefWidth(Math.max(160, tile - 2));
            }
        }
    }
}
