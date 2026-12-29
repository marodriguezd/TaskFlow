package com.marodriguezd.taskflow.ui.component;

import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Rectangle;

/**
 * Custom modern progress bar matching TaskFlow's visual design. Features rounded pill corners and
 * priority-colored gradient fills.
 */
public class ProgressBarView extends Pane {

    private final Rectangle trackRect;
    private final Rectangle fillRect;
    private final Rectangle glossRect;
    private final String priorityColorHex;
    private final Color baseColor;
    private final Color darkerColor;
    private final LinearGradient fillGradient;

    private int totalSeconds;
    private int currentSeconds;

    /**
     * Creates the bar for a task's countdown, filled with a gradient in the priority color.
     *
     * @param totalSeconds total duration the bar represents, in seconds (clamped to at least 1)
     * @param currentSeconds seconds remaining at creation time (clamped to at least 0)
     * @param priorityColorHex hex fill color; invalid values fall back to the default green
     */
    public ProgressBarView(int totalSeconds, int currentSeconds, String priorityColorHex) {
        this.totalSeconds = Math.max(1, totalSeconds);
        this.currentSeconds = Math.max(0, currentSeconds);
        String hex =
                (priorityColorHex != null && !priorityColorHex.isBlank())
                        ? priorityColorHex
                        : "#a5d48b";
        Color base;
        try {
            base = Color.web(hex);
        } catch (IllegalArgumentException e) {
            base = Color.web("#a5d48b");
            hex = "#a5d48b";
        }
        this.priorityColorHex = hex;
        this.baseColor = base;
        this.darkerColor = this.baseColor.deriveColor(0, 1.0, 0.7, 1.0);
        // Proportional stops are resolution independent, so one immutable gradient serves every
        // tick instead of allocating a LinearGradient plus two Stops per second.
        this.fillGradient =
                new LinearGradient(
                        0,
                        0,
                        1,
                        0,
                        true,
                        CycleMethod.NO_CYCLE,
                        new Stop(0.0, darkerColor),
                        new Stop(1.0, baseColor));

        setPrefHeight(4.0);
        setMinHeight(4.0);
        setMaxHeight(4.0);

        trackRect = new Rectangle();
        trackRect.setArcWidth(4.0);
        trackRect.setArcHeight(4.0);
        trackRect.setFill(Color.web("#ffffff", 0.12));

        fillRect = new Rectangle();
        fillRect.setArcWidth(4.0);
        fillRect.setArcHeight(4.0);
        fillRect.setFill(fillGradient);

        // Glass gloss: a soft white sheen over the top half of the fill, Liquid Glass style.
        glossRect = new Rectangle();
        glossRect.setArcWidth(4.0);
        glossRect.setArcHeight(4.0);
        glossRect.setFill(Color.web("#ffffff", 0.28));
        glossRect.setMouseTransparent(true);

        getChildren().addAll(trackRect, fillRect, glossRect);
        updateProgress();
    }

    /** Sets the remaining and total seconds (clamped to the valid range) and redraws the fill. */
    public void setProgress(int current, int total) {
        this.currentSeconds = Math.max(0, current);
        this.totalSeconds = Math.max(1, total);
        updateProgress();
    }

    /** Redraws track, fill and gloss widths from the stored remaining and total seconds. */
    public void updateProgress() {
        double width = getWidth();
        if (width <= 0) {
            width = getPrefWidth() > 0 ? getPrefWidth() : 200.0;
        }

        trackRect.setWidth(width);
        trackRect.setHeight(4.0);

        double fraction = Math.clamp((double) currentSeconds / totalSeconds, 0.0, 1.0);
        double fillWidth = width * fraction;
        fillRect.setWidth(fillWidth);
        fillRect.setHeight(4.0);

        fillRect.setVisible(fillWidth > 0);

        glossRect.setWidth(fillWidth);
        glossRect.setHeight(2.0);
        glossRect.setVisible(fillWidth > 0);
    }

    @Override
    protected void layoutChildren() {
        super.layoutChildren();
        updateProgress();
    }
}
