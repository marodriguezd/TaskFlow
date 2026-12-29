package com.marodriguezd.taskflow.ui.component;

import com.marodriguezd.taskflow.domain.ThemeMode;
import com.marodriguezd.taskflow.ui.i18n.Messages;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.stage.Stage;

/** Custom draggable header bar containing navigation actions and system buttons. */
public class HeaderView extends HBox {

    private final Label countBadge;
    private final ToggleButton soundButton;
    private final ToggleButton pinButton;
    private final Button historyButton;
    private final Button themeButton;
    private final Button languageButton;
    private final Button infoButton;
    private final Button closeButton;

    /** Latest applied task count, re-rendered on language switch. */
    private int lastTaskCount;

    private double dragOffsetX;
    private double dragOffsetY;

    /**
     * Builds the header with all its buttons in their initial states and wires window dragging.
     *
     * @param stage the window this header drags when the user pulls it
     * @param initialTheme theme whose icon the theme button shows at startup
     * @param initialAlwaysOnTop initial state of the pin (always-on-top) toggle
     * @param initialSoundEnabled initial state of the sound toggle
     */
    public HeaderView(
            Stage stage,
            ThemeMode initialTheme,
            boolean initialAlwaysOnTop,
            boolean initialSoundEnabled) {
        setPrefHeight(52.0);
        setMinHeight(52.0);
        setMaxHeight(52.0);
        setPadding(new Insets(0, 12, 0, 16));
        setAlignment(Pos.CENTER_LEFT);
        getStyleClass().add("header-bar");

        Label iconLabel = new Label();
        iconLabel.setGraphic(Icons.clock(16));
        iconLabel.getStyleClass().add("header-icon");

        Label titleLabel = new Label("TaskFlow");
        titleLabel.getStyleClass().add("header-title");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        countBadge = new Label(Messages.count("header.tasks", 0));
        countBadge.getStyleClass().add("badge-count");
        // Allow the badge to shrink (ellipsis) before header buttons do — German badge text
        // ("15 Aufgaben") plus the extra language button must not push controls out of view.
        countBadge.setMinWidth(0);
        countBadge.setVisible(false);
        countBadge.managedProperty().bind(countBadge.visibleProperty());

        // Icon-only controls need an accessible name for screen readers; tooltips alone are not
        // exposed as the accessible text.
        // The sound toggle sits left of the pin button on purpose: the packaged acceptance
        // clicks the header controls by fixed offsets from the window's right edge, and every
        // existing offset must keep pointing at the same button.
        soundButton = new ToggleButton();
        soundButton.getStyleClass().add("icon-button");
        soundButton.setGraphic(Icons.speaker(13));
        soundButton.setSelected(initialSoundEnabled);
        soundButton.setTooltip(new Tooltip(Messages.get("tooltip.sound")));
        soundButton.setAccessibleText(Messages.get("tooltip.sound"));

        pinButton = new ToggleButton();
        pinButton.getStyleClass().add("icon-button");
        pinButton.setGraphic(Icons.pin(13));
        pinButton.setSelected(initialAlwaysOnTop);
        pinButton.setTooltip(new Tooltip(Messages.get("tooltip.pin")));
        pinButton.setAccessibleText(Messages.get("tooltip.pin"));

        historyButton = new Button();
        historyButton.getStyleClass().add("icon-button");
        historyButton.setGraphic(Icons.history(13));
        historyButton.setTooltip(new Tooltip(Messages.get("tooltip.history")));
        historyButton.setAccessibleText(Messages.get("tooltip.history"));

        themeButton = new Button();
        themeButton.getStyleClass().add("icon-button");
        themeButton.setGraphic(initialTheme == ThemeMode.DARK ? Icons.sun(13) : Icons.moon(13));
        themeButton.setTooltip(new Tooltip(Messages.get("tooltip.theme")));
        themeButton.setAccessibleText(Messages.get("tooltip.theme"));

        languageButton = new Button();
        languageButton.getStyleClass().add("icon-button");
        languageButton.setGraphic(Icons.globe(13));
        languageButton.setTooltip(new Tooltip(Messages.get("tooltip.language")));
        languageButton.setAccessibleText(Messages.get("tooltip.language"));

        infoButton = new Button();
        infoButton.getStyleClass().add("icon-button");
        infoButton.setGraphic(Icons.info(13));
        infoButton.setTooltip(new Tooltip(Messages.get("tooltip.about")));
        infoButton.setAccessibleText(Messages.get("tooltip.about"));

        getChildren()
                .addAll(
                        iconLabel,
                        titleLabel,
                        spacer,
                        countBadge,
                        soundButton,
                        pinButton,
                        historyButton,
                        themeButton,
                        languageButton,
                        infoButton);

        closeButton = new Button();
        closeButton.getStyleClass().addAll("icon-button", "close-button");
        closeButton.setGraphic(Icons.close(10));
        closeButton.setAccessibleText(Messages.get("about.close"));
        getChildren().add(closeButton);

        setupWindowDragging(stage);
    }

    /** Shows the task count badge with the given count, hiding it when the count is zero. */
    public void updateTaskCount(int count) {
        lastTaskCount = count;
        if (count <= 0) {
            countBadge.setVisible(false);
        } else {
            countBadge.setText(Messages.count("header.tasks", count));
            countBadge.setVisible(true);
        }
    }

    /** Re-applies every localized text after a runtime language switch. */
    public void refreshTexts() {
        soundButton.setTooltip(new Tooltip(Messages.get("tooltip.sound")));
        soundButton.setAccessibleText(Messages.get("tooltip.sound"));
        pinButton.setTooltip(new Tooltip(Messages.get("tooltip.pin")));
        pinButton.setAccessibleText(Messages.get("tooltip.pin"));
        historyButton.setTooltip(new Tooltip(Messages.get("tooltip.history")));
        historyButton.setAccessibleText(Messages.get("tooltip.history"));
        themeButton.setTooltip(new Tooltip(Messages.get("tooltip.theme")));
        themeButton.setAccessibleText(Messages.get("tooltip.theme"));
        languageButton.setTooltip(new Tooltip(Messages.get("tooltip.language")));
        languageButton.setAccessibleText(Messages.get("tooltip.language"));
        infoButton.setTooltip(new Tooltip(Messages.get("tooltip.about")));
        infoButton.setAccessibleText(Messages.get("tooltip.about"));
        closeButton.setAccessibleText(Messages.get("about.close"));
        if (lastTaskCount > 0) {
            countBadge.setText(Messages.count("header.tasks", lastTaskCount));
        }
    }

    /** Shows the sun or moon icon on the theme button, matching the given theme. */
    public void updateThemeIcon(ThemeMode mode) {
        themeButton.setGraphic(mode == ThemeMode.DARK ? Icons.sun(13) : Icons.moon(13));
    }

    /** Returns the sound toggle button; the window attaches its handler through this getter. */
    public ToggleButton getSoundButton() {
        return soundButton;
    }

    /** Returns the pin toggle button; the window attaches its handler through this getter. */
    public ToggleButton getPinButton() {
        return pinButton;
    }

    /** Returns the history button; the window attaches its handler through this getter. */
    public Button getHistoryButton() {
        return historyButton;
    }

    /** Returns the theme button; the window attaches its handler through this getter. */
    public Button getThemeButton() {
        return themeButton;
    }

    /** Returns the language button; the window attaches its handler through this getter. */
    public Button getLanguageButton() {
        return languageButton;
    }

    /** Returns the about (info) button; the window attaches its handler through this getter. */
    public Button getInfoButton() {
        return infoButton;
    }

    /** Returns the close button; the window attaches its handler through this getter. */
    public Button getCloseButton() {
        return closeButton;
    }

    private void setupWindowDragging(Stage stage) {
        setOnMousePressed(e -> {
            dragOffsetX = e.getSceneX();
            dragOffsetY = e.getSceneY();
        });

        setOnMouseDragged(e -> {
            stage.setX(e.getScreenX() - dragOffsetX);
            stage.setY(e.getScreenY() - dragOffsetY);
        });
    }
}
