package com.marodriguezd.taskflow.ui.dialog;

import com.marodriguezd.taskflow.domain.Priority;
import com.marodriguezd.taskflow.ui.i18n.Messages;
import com.marodriguezd.taskflow.ui.i18n.PriorityLabels;
import com.marodriguezd.taskflow.ui.theme.ThemeManager;
import java.util.Optional;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.StringConverter;

/** Modal dialog for creating a new Task. */
public class AddTaskDialog {

    public record TaskFormData(String name, Priority priority, int minutes) {}

    protected final Stage stage;
    protected final TextField nameField;
    protected final Spinner<Integer> minutesSpinner;
    protected final ComboBox<Priority> priorityCombo;
    protected final Button confirmButton;
    protected final Button cancelButton;
    protected final Label titleLabel;

    protected TaskFormData result;

    /**
     * Builds the add-task form: name field, minutes spinner, priority selector and buttons.
     *
     * @param owner owner window the modal stage is attached to
     * @param themeManager theme manager applied to the dialog scene
     */
    public AddTaskDialog(Stage owner, ThemeManager themeManager) {
        stage = DialogChrome.createStage(owner);

        VBox card = new VBox(12);
        card.getStyleClass().add("dialog-card");
        card.setPadding(new Insets(18, 18, 18, 18));
        // 300px floor kept from 1.0.0; content-driven beyond that so longer translations
        // (German/Italian labels) can never clip inside the dialog.
        card.setMinWidth(300.0);

        titleLabel = new Label(Messages.get("dialog.add.title"));
        titleLabel.getStyleClass().add("dialog-title");

        nameField = new TextField();
        nameField.setPromptText(Messages.get("dialog.name.prompt"));

        HBox optionsRow = new HBox(10);
        optionsRow.setAlignment(Pos.CENTER_LEFT);

        VBox timeCol = new VBox(4);
        Label timeLabel = new Label(Messages.get("dialog.minutes"));
        timeLabel.getStyleClass().add("dialog-label");
        minutesSpinner = new Spinner<>();
        minutesSpinner.setValueFactory(
                new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 999, 25));
        minutesSpinner.setEditable(true);
        minutesSpinner.setPrefWidth(120.0);
        timeCol.getChildren().addAll(timeLabel, minutesSpinner);
        HBox.setHgrow(timeCol, javafx.scene.layout.Priority.ALWAYS);

        VBox priCol = new VBox(4);
        Label priLabel = new Label(Messages.get("dialog.priority"));
        priLabel.getStyleClass().add("dialog-label");
        priorityCombo = new ComboBox<>();
        priorityCombo.getItems().addAll(Priority.HIGH, Priority.MEDIUM, Priority.LOW);
        priorityCombo.setValue(Priority.MEDIUM);
        priorityCombo.setConverter(
                new StringConverter<>() {
                    /** Returns the localized label shown for the priority. */
                    @Override
                    public String toString(Priority p) {
                        return PriorityLabels.label(p);
                    }

                    /** Parses a displayed label back to its priority. */
                    @Override
                    public Priority fromString(String string) {
                        return PriorityLabels.parse(string);
                    }
                });
        priorityCombo.setPrefWidth(130.0);
        priCol.getChildren().addAll(priLabel, priorityCombo);
        HBox.setHgrow(priCol, javafx.scene.layout.Priority.ALWAYS);

        optionsRow.getChildren().addAll(timeCol, priCol);

        HBox buttonRow = new HBox(8);
        buttonRow.setAlignment(Pos.CENTER_RIGHT);

        cancelButton = new Button(Messages.get("dialog.cancel"));
        cancelButton.getStyleClass().add("btn-secondary");
        cancelButton.setOnAction(e -> stage.close());
        HBox.setHgrow(cancelButton, javafx.scene.layout.Priority.ALWAYS);
        cancelButton.setMaxWidth(Double.MAX_VALUE);

        confirmButton = new Button(Messages.get("dialog.add"));
        confirmButton.getStyleClass().addAll("btn-primary", "dialog-confirm-small");
        confirmButton.setOnAction(e -> handleConfirm());
        HBox.setHgrow(confirmButton, javafx.scene.layout.Priority.ALWAYS);
        confirmButton.setMaxWidth(Double.MAX_VALUE);

        buttonRow.getChildren().addAll(cancelButton, confirmButton);

        card.getChildren().addAll(titleLabel, nameField, optionsRow, buttonRow);

        Scene scene = DialogChrome.createScene(card, stage, themeManager, null);

        scene.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                handleConfirm();
            } else if (event.getCode() == KeyCode.ESCAPE) {
                stage.close();
            }
        });

        DialogChrome.installDrag(card, stage);
    }

    protected void handleConfirm() {
        String name = nameField.getText() != null ? nameField.getText().trim() : "";
        if (name.isEmpty()) {
            nameField.requestFocus();
            return;
        }

        // An editable spinner only commits typed text on Enter/focus loss; commit explicitly so a
        // duration typed right before clicking Add/Save is not silently reverted.
        try {
            minutesSpinner.commitValue();
        } catch (Exception ignored) {
            // Unparsable text keeps the last valid spinner value.
        }

        int minutes = minutesSpinner.getValue() != null ? minutesSpinner.getValue() : 25;
        Priority priority =
                priorityCombo.getValue() != null ? priorityCombo.getValue() : Priority.MEDIUM;

        result = new TaskFormData(name, priority, minutes);
        stage.close();
    }

    /** Shows the dialog modally and returns the confirmed data, or empty if cancelled. */
    public Optional<TaskFormData> showAndWait() {
        DialogPositioning.placeNearOwner(stage, -310, 60, 320, 260);
        stage.showAndWait();
        return Optional.ofNullable(result);
    }
}
