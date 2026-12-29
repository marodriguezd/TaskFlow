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

        VBox card = buildCard();

        titleLabel = buildTitleLabel();
        nameField = buildNameField();

        minutesSpinner = buildMinutesSpinner();
        priorityCombo = buildPriorityCombo();
        HBox optionsRow = buildOptionsRow(minutesSpinner, priorityCombo);

        cancelButton = buildCancelButton();
        confirmButton = buildConfirmButton();
        HBox buttonRow = buildButtonRow(cancelButton, confirmButton);

        card.getChildren().addAll(titleLabel, nameField, optionsRow, buttonRow);

        Scene scene = DialogChrome.createScene(card, stage, themeManager, null);
        installKeyboardShortcuts(scene);

        DialogChrome.installDrag(card, stage);
    }

    private VBox buildCard() {
        VBox card = new VBox(12);
        card.getStyleClass().add("dialog-card");
        card.setPadding(new Insets(18, 18, 18, 18));
        // 300px floor kept from 1.0.0; content-driven beyond that so longer translations
        // (German/Italian labels) can never clip inside the dialog.
        card.setMinWidth(300.0);
        return card;
    }

    private Label buildTitleLabel() {
        Label label = new Label(Messages.get("dialog.add.title"));
        label.getStyleClass().add("dialog-title");
        return label;
    }

    private TextField buildNameField() {
        TextField field = new TextField();
        field.setPromptText(Messages.get("dialog.name.prompt"));
        return field;
    }

    private Spinner<Integer> buildMinutesSpinner() {
        Spinner<Integer> spinner = new Spinner<>();
        spinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 999, 25));
        spinner.setEditable(true);
        spinner.setPrefWidth(120.0);
        return spinner;
    }

    private ComboBox<Priority> buildPriorityCombo() {
        ComboBox<Priority> combo = new ComboBox<>();
        combo.getItems().addAll(Priority.HIGH, Priority.MEDIUM, Priority.LOW);
        combo.setValue(Priority.MEDIUM);
        combo.setConverter(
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
        combo.setPrefWidth(130.0);
        return combo;
    }

    private HBox buildOptionsRow(Spinner<Integer> spinner, ComboBox<Priority> combo) {
        HBox optionsRow = new HBox(10);
        optionsRow.setAlignment(Pos.CENTER_LEFT);

        VBox timeCol = new VBox(4);
        Label timeLabel = new Label(Messages.get("dialog.minutes"));
        timeLabel.getStyleClass().add("dialog-label");
        timeCol.getChildren().addAll(timeLabel, spinner);
        HBox.setHgrow(timeCol, javafx.scene.layout.Priority.ALWAYS);

        VBox priCol = new VBox(4);
        Label priLabel = new Label(Messages.get("dialog.priority"));
        priLabel.getStyleClass().add("dialog-label");
        priCol.getChildren().addAll(priLabel, combo);
        HBox.setHgrow(priCol, javafx.scene.layout.Priority.ALWAYS);

        optionsRow.getChildren().addAll(timeCol, priCol);
        return optionsRow;
    }

    private Button buildCancelButton() {
        Button button = new Button(Messages.get("dialog.cancel"));
        button.getStyleClass().add("btn-secondary");
        button.setOnAction(e -> stage.close());
        HBox.setHgrow(button, javafx.scene.layout.Priority.ALWAYS);
        button.setMaxWidth(Double.MAX_VALUE);
        return button;
    }

    private Button buildConfirmButton() {
        Button button = new Button(Messages.get("dialog.add"));
        button.getStyleClass().addAll("btn-primary", "dialog-confirm-small");
        button.setOnAction(e -> handleConfirm());
        HBox.setHgrow(button, javafx.scene.layout.Priority.ALWAYS);
        button.setMaxWidth(Double.MAX_VALUE);
        return button;
    }

    private HBox buildButtonRow(Button cancelButton, Button confirmButton) {
        HBox buttonRow = new HBox(8);
        buttonRow.setAlignment(Pos.CENTER_RIGHT);
        buttonRow.getChildren().addAll(cancelButton, confirmButton);
        return buttonRow;
    }

    private void installKeyboardShortcuts(Scene scene) {
        scene.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER) {
                handleConfirm();
            } else if (event.getCode() == KeyCode.ESCAPE) {
                stage.close();
            }
        });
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
