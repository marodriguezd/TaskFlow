package com.marodriguezd.taskflow.ui.component;

import com.marodriguezd.taskflow.domain.Priority;
import com.marodriguezd.taskflow.domain.Task;
import com.marodriguezd.taskflow.ui.i18n.Messages;
import com.marodriguezd.taskflow.ui.i18n.PriorityLabels;
import com.marodriguezd.taskflow.util.TimeFormatter;
import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Visual card representing a task with countdown timer, controls, and progress tracking. */
public class TaskCardView extends HBox {

    private Task task;
    private boolean isRunning;
    private String playButtonStyleState;

    private final Region sideBar;
    private final Label nameLabel;
    private final Label pillLabel;
    private final Label timerLabel;
    private final Button editButton;
    private final Button deleteButton;
    private final Button doneButton;
    private final Button playButton;
    private final ProgressBarView progressBar;

    private Consumer<Task> onPlayToggle;
    private Consumer<Task> onEdit;
    private Consumer<Task> onDelete;
    private Consumer<Task> onComplete;

    /**
     * Builds the card for a task: name, priority pill, timer, progress bar and action buttons.
     *
     * @param task the task this card displays
     * @param isRunning whether the task's timer is currently running (play button shows pause)
     */
    public TaskCardView(Task task, boolean isRunning) {
        this.task = task;
        this.isRunning = isRunning;

        setMinHeight(86.0);
        getStyleClass().addAll("task-card", "priority-" + task.priority().name().toLowerCase());

        Priority pri = task.priority();

        sideBar = buildSideBar(pri);

        VBox inner = new VBox(6);
        inner.setPadding(new Insets(10, 12, 10, 12));
        HBox.setHgrow(inner, javafx.scene.layout.Priority.ALWAYS);

        HBox row1 = new HBox(6);
        row1.setAlignment(Pos.CENTER_LEFT);
        nameLabel = buildNameLabel(task);
        pillLabel = buildPillLabel(pri);
        editButton = buildEditButton();
        deleteButton = buildDeleteButton();
        row1.getChildren().addAll(nameLabel, pillLabel, editButton, deleteButton);

        HBox row2 = new HBox(8);
        row2.setAlignment(Pos.CENTER_LEFT);
        timerLabel = buildTimerLabel(task, pri);
        doneButton = buildDoneButton(pri);
        playButton = buildPlayButton(task);
        updatePlayButtonStyle();
        row2.getChildren().addAll(timerLabel, doneButton, playButton);

        progressBar =
                new ProgressBarView(
                        task.totalSeconds(), task.remainingSeconds(), pri.getHexColor());

        inner.getChildren().addAll(row1, row2, progressBar);
        getChildren().addAll(sideBar, inner);
    }

    private Region buildSideBar(Priority pri) {
        Region bar = new Region();
        bar.setMinWidth(4.0);
        bar.setMaxWidth(4.0);
        bar.getStyleClass().addAll("priority-sidebar", "priority-" + pri.name().toLowerCase());
        return bar;
    }

    private Label buildNameLabel(Task task) {
        Label label = new Label(task.name());
        label.setWrapText(true);
        label.setMaxWidth(Double.MAX_VALUE);
        label.getStyleClass().add("task-name");
        HBox.setHgrow(label, javafx.scene.layout.Priority.ALWAYS);
        return label;
    }

    private Label buildPillLabel(Priority pri) {
        Label label = new Label(PriorityLabels.label(pri));
        label.getStyleClass().addAll("priority-pill", "priority-" + pri.name().toLowerCase());
        return label;
    }

    private Button buildEditButton() {
        Button button = new Button();
        button.setMinSize(22, 22);
        button.setMaxSize(22, 22);
        button.setGraphic(Icons.edit(11));
        button.setTooltip(new Tooltip(Messages.get("tooltip.edit")));
        button.setAccessibleText(Messages.get("tooltip.edit"));
        button.getStyleClass().addAll("icon-button", "card-action-button", "card-edit-button");
        button.setOnAction(e -> {
            if (onEdit != null) {
                onEdit.accept(this.task);
            }
        });
        return button;
    }

    private Button buildDeleteButton() {
        Button button = new Button();
        button.setMinSize(22, 22);
        button.setMaxSize(22, 22);
        button.setGraphic(Icons.close(10));
        button.setTooltip(new Tooltip(Messages.get("tooltip.delete")));
        button.setAccessibleText(Messages.get("tooltip.delete"));
        button.getStyleClass().addAll("icon-button", "card-action-button", "card-delete-button");
        button.setOnAction(e -> {
            if (onDelete != null) {
                onDelete.accept(this.task);
            }
        });
        return button;
    }

    private Label buildTimerLabel(Task task, Priority pri) {
        Label label = new Label(TimeFormatter.format(task.remainingSeconds()));
        label.getStyleClass().addAll("task-timer", "priority-" + pri.name().toLowerCase());
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, javafx.scene.layout.Priority.ALWAYS);
        return label;
    }

    private Button buildDoneButton(Priority pri) {
        Button button = new Button();
        button.setGraphic(Icons.check(12));
        button.setMinSize(24, 24);
        button.setMaxSize(24, 24);
        button.setTooltip(new Tooltip(Messages.get("tooltip.done")));
        button.setAccessibleText(Messages.get("tooltip.done"));
        button.getStyleClass().addAll("complete-button", "priority-" + pri.name().toLowerCase());
        button.setOnAction(e -> {
            if (onComplete != null) {
                onComplete.accept(this.task);
            }
        });
        return button;
    }

    private Button buildPlayButton(Task task) {
        Button button = new Button();
        button.setMinSize(36, 36);
        button.setMaxSize(36, 36);
        button.getStyleClass().add("play-button");
        button.setOnAction(e -> handlePlayPressed(task));
        return button;
    }

    private void handlePlayPressed(Task task) {
        if (task.isExpired()) {
            if (onDelete != null) {
                onDelete.accept(this.task);
            }
        } else if (onPlayToggle != null) {
            onPlayToggle.accept(this.task);
        }
    }

    /** Refreshes the card from the updated task; styles change only when their data did. */
    public void updateTask(Task updatedTask) {
        boolean wasExpired = this.task.isExpired();
        Priority previousPriority = this.task.priority();
        this.task = updatedTask;

        // Ticks run once per second: only touch styles when the data that drives them changed,
        // otherwise every tick forces a JavaFX CSS re-application across the card.
        nameLabel.setText(task.name());
        if (previousPriority != task.priority()) {
            applyPriorityStyles(previousPriority, task.priority());
            pillLabel.setText(PriorityLabels.label(task.priority()));
        }
        timerLabel.setText(TimeFormatter.format(task.remainingSeconds()));
        progressBar.setProgress(task.remainingSeconds(), task.totalSeconds());
        updatePlayButtonStyle();

        if (wasExpired != task.isExpired()) {
            getStyleClass().remove("task-card-expired");
            if (task.isExpired()) {
                getStyleClass().add("task-card-expired");
            }
        }
    }

    private void applyPriorityStyles(Priority previousPriority, Priority priority) {
        String oldClass = priorityStyleClass(previousPriority);
        String newClass = priorityStyleClass(priority);
        if (oldClass.equals(newClass)) {
            return;
        }
        for (Region node : List.of(this, sideBar, pillLabel, timerLabel, doneButton)) {
            node.getStyleClass().remove(oldClass);
            node.getStyleClass().add(newClass);
        }
    }

    private static String priorityStyleClass(Priority priority) {
        return "priority-" + priority.name().toLowerCase();
    }

    /** Marks the timer as running or paused and refreshes the play button icon. */
    public void setRunning(boolean running) {
        this.isRunning = running;
        updatePlayButtonStyle();
    }

    private void updatePlayButtonStyle() {
        Priority pri = task.priority();
        String state =
                task.isExpired() ? "expired" : (isRunning ? "running:" : "paused:") + pri.name();
        if (state.equals(playButtonStyleState)) {
            return;
        }
        playButtonStyleState = state;
        if (task.isExpired()) {
            playButton.setGraphic(Icons.check(15));
            playButton.getStyleClass().remove("play-button");
            playButton
                    .getStyleClass()
                    .removeAll("priority-high", "priority-medium", "priority-low");
            playButton.getStyleClass().add("play-button-expired");
        } else {
            playButton.setGraphic(isRunning ? Icons.pause(13) : Icons.play(15));
            playButton.getStyleClass().remove("play-button-expired");
            playButton
                    .getStyleClass()
                    .removeAll("priority-high", "priority-medium", "priority-low");
            playButton
                    .getStyleClass()
                    .addAll("play-button", "priority-" + pri.name().toLowerCase());
        }
    }

    /** Sets the handler invoked when the play/pause button is pressed. */
    public void setOnPlayToggle(Consumer<Task> onPlayToggle) {
        this.onPlayToggle = onPlayToggle;
    }

    /** Sets the handler invoked when the edit button is pressed. */
    public void setOnEdit(Consumer<Task> onEdit) {
        this.onEdit = onEdit;
    }

    /** Sets the handler invoked when the delete button is pressed. */
    public void setOnDelete(Consumer<Task> onDelete) {
        this.onDelete = onDelete;
    }

    /** Sets the handler invoked when the complete (check) button is pressed. */
    public void setOnComplete(Consumer<Task> onComplete) {
        this.onComplete = onComplete;
    }
}
