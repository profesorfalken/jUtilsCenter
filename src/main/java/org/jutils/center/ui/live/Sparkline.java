package org.jutils.center.ui.live;

import java.util.ArrayDeque;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

/** Minimal, dependency-free sparkline for live telemetry. */
public final class Sparkline extends Canvas {

    private final ArrayDeque<Double> values = new ArrayDeque<>();
    private final int capacity;
    private boolean autoScale;
    private Color color;

    public Sparkline(double width, double height, Color color) {
        super(width, height);
        this.color = color;
        this.capacity = 64;
        setMouseTransparent(true);
    }

    @Override
    public boolean isResizable() {
        return true;
    }

    @Override
    public double minWidth(double height) {
        return 0;
    }

    @Override
    public double minHeight(double width) {
        return 0;
    }

    @Override
    public double prefWidth(double height) {
        return getWidth();
    }

    public void setAutoScale(boolean autoScale) {
        this.autoScale = autoScale;
        render();
    }

    public void setColor(Color color) {
        this.color = color;
        render();
    }

    public void redraw() {
        render();
    }

    public void resizeTo(double width) {
        if (width > 10 && Math.abs(getWidth() - width) > 1) {
            setWidth(width);
            render();
        }
    }

    public void add(double value) {
        values.addLast(Math.max(0, Math.min(100, value)));
        while (values.size() > capacity) {
            values.removeFirst();
        }
        render();
    }

    private void render() {
        GraphicsContext g = getGraphicsContext2D();
        double w = getWidth();
        double h = getHeight();
        g.clearRect(0, 0, w, h);

        g.setStroke(Color.color(color.getRed(), color.getGreen(), color.getBlue(), 0.25));
        g.setLineWidth(1);
        g.strokeLine(0, h - 0.5, w, h - 0.5);

        if (values.size() < 2) {
            return;
        }
        double min = 0;
        double max = 100;
        if (autoScale && values.size() >= 2) {
            min = max = values.peekFirst();
            for (double candidate : values) {
                min = Math.min(min, candidate);
                max = Math.max(max, candidate);
            }
            if (max <= min) {
                max = min + 1;
            }
            double pad = (max - min) * 0.15;
            min -= pad;
            max += pad;
        }
        final double rangeMin = min;
        final double rangeMax = max;
        double step = w / Math.max(1, Math.min(capacity - 1, values.size() - 1));
        double offset = w - step * (values.size() - 1);
        int index = 0;
        double[] xs = new double[values.size()];
        double[] ys = new double[values.size()];
        int i = 0;
        for (double value : values) {
            xs[i] = offset + index * step;
            ys[i] = h - Math.max(0, Math.min(1, (value - rangeMin) / (rangeMax - rangeMin))) * (h - 3) - 1;
            index++;
            i++;
        }

        g.setFill(Color.color(color.getRed(), color.getGreen(), color.getBlue(), 0.10));
        g.beginPath();
        g.moveTo(xs[0], h);
        for (int p = 0; p < xs.length; p++) {
            g.lineTo(xs[p], ys[p]);
        }
        g.lineTo(xs[xs.length - 1], h);
        g.closePath();
        g.fill();

        g.setStroke(color);
        g.setLineWidth(1.2);
        g.beginPath();
        g.moveTo(xs[0], ys[0]);
        for (int p = 1; p < xs.length; p++) {
            g.lineTo(xs[p], ys[p]);
        }
        g.stroke();
    }
}
