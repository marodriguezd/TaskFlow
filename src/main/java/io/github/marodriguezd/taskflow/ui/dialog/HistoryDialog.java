package io.github.marodriguezd.taskflow.ui.dialog;

import io.github.marodriguezd.taskflow.domain.HistoryEventType;
import io.github.marodriguezd.taskflow.domain.HistoryItem;
import io.github.marodriguezd.taskflow.service.TaskService;
import io.github.marodriguezd.taskflow.ui.component.Icons;
import io.github.marodriguezd.taskflow.ui.i18n.Messages;
import io.github.marodriguezd.taskflow.ui.theme.ThemeManager;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Modal dialog displaying the task completion and deletion history. */
public class HistoryDialog {

    private static final Logger log = LoggerFactory.getLogger(HistoryDialog.class);

    private final Stage stage;
    private final TaskService taskService;
    private final Consumer<HistoryItem> onRestoreRequested;
    private final VBox contentList;

    // The history read runs on this single thread, never on the FX thread, so opening the
    // dialog cannot freeze on a contended database; rows are added when the load lands.
    private final ExecutorService historyLoadExecutor =
            Executors.newSingleThreadExecutor(
                    runnable -> {
                        Thread thread = new Thread(runnable, "taskflow-history-load");
                        thread.setDaemon(true);
                        return thread;
                    });
    private volatile boolean dialogClosed;

    private double dragOffsetX;
    private double dragOffsetY;

    public HistoryDialog(
            Stage owner,
            ThemeManager themeManager,
            TaskService taskService,
            Consumer<HistoryItem> onRestoreRequested) {
        this.taskService = taskService;
        this.onRestoreRequested = onRestoreRequested;

        stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.initStyle(StageStyle.TRANSPARENT);

        VBox card = new VBox(12);
        card.getStyleClass().add("dialog-card");
        card.setPadding(new Insets(16, 18, 16, 18));
        card.setPrefSize(420, 420);

        HBox header = new HBox();
        header.setAlignment(Pos.CENTER_LEFT);

        Label title = new Label(Messages.get("history.title"));
        title.getStyleClass().add("history-dialog-title");

        Region spacer = new Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);

        Button closeBtn = new Button();
        closeBtn.getStyleClass().addAll("icon-button", "close-button");
        closeBtn.setGraphic(Icons.close(10));
        closeBtn.setOnAction(e -> stage.close());

        header.getChildren().addAll(title, spacer, closeBtn);

        ScrollPane scrollPane = new ScrollPane();
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(scrollPane, javafx.scene.layout.Priority.ALWAYS);

        contentList = new VBox(8);
        contentList.setPadding(new Insets(2, 6, 2, 2));

        scrollPane.setContent(contentList);
        card.getChildren().addAll(header, scrollPane);

        Scene scene = new Scene(card);
        scene.setFill(javafx.scene.paint.Color.TRANSPARENT);
        themeManager.registerScene(scene);

        scene.setOnKeyPressed(
                event -> {
                    if (event.getCode() == KeyCode.ESCAPE) {
                        stage.close();
                    }
                });

        card.setOnMousePressed(
                e -> {
                    dragOffsetX = e.getSceneX();
                    dragOffsetY = e.getSceneY();
                });
        card.setOnMouseDragged(
                e -> {
                    stage.setX(e.getScreenX() - dragOffsetX);
                    stage.setY(e.getScreenY() - dragOffsetY);
                });

        stage.setScene(scene);
        // Release the registered scene when the dialog closes; history is opened repeatedly.
        // A load still in flight at that point is cancelled and its result discarded.
        stage.setOnHidden(
                e -> {
                    dialogClosed = true;
                    historyLoadExecutor.shutdownNow();
                    themeManager.unregisterScene(scene);
                });

        loadHistoryAsync();
    }

    /** Loads the history off the FX thread and populates the list when the result lands. */
    private void loadHistoryAsync() {
        try {
            historyLoadExecutor.execute(
                    () -> {
                        List<HistoryItem> history;
                        try {
                            history = taskService.getHistory();
                        } catch (RuntimeException e) {
                            log.error("Could not load history", e);
                            return;
                        }
                        Platform.runLater(() -> populateHistory(history));
                    });
        } catch (RejectedExecutionException e) {
            log.warn("History load executor is shut down; history will not be loaded", e);
        }
    }

    /** Runs on the FX thread once the background load completes. */
    private void populateHistory(List<HistoryItem> history) {
        if (dialogClosed) {
            return;
        }
        if (history.isEmpty()) {
            Label emptyLabel = new Label(Messages.get("history.empty"));
            emptyLabel.getStyleClass().add("history-empty");
            emptyLabel.setAlignment(Pos.CENTER);
            emptyLabel.setMaxWidth(Double.MAX_VALUE);
            contentList.getChildren().add(emptyLabel);
        } else {
            for (HistoryItem item : history) {
                contentList.getChildren().add(createHistoryItemRow(item));
            }
        }
    }

    private VBox createHistoryItemRow(HistoryItem item) {
        VBox box = new VBox(6);
        box.getStyleClass().add("history-card");

        Label nameLabel = new Label(item.name());
        nameLabel.getStyleClass().add("history-name");
        nameLabel.setWrapText(true);

        HBox footer = new HBox(8);
        footer.setAlignment(Pos.CENTER_LEFT);

        String infoText =
                String.format("%s · %s", item.getFormattedDate(), Messages.get(modeKey(item)));
        Label infoLabel = new Label(infoText);
        infoLabel.getStyleClass().add("history-info");
        infoLabel.setWrapText(true);
        infoLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(infoLabel, javafx.scene.layout.Priority.ALWAYS);

        Button restoreBtn = new Button(Messages.get("history.restore"));
        restoreBtn.getStyleClass().add("history-restore");
        restoreBtn.setOnAction(
                e -> {
                    if (onRestoreRequested != null) {
                        onRestoreRequested.accept(item);
                    }
                    stage.close();
                });

        footer.getChildren().addAll(infoLabel, restoreBtn);
        box.getChildren().addAll(nameLabel, footer);
        return box;
    }

    /**
     * Returns the i18n key describing how a history item ended up archived. Presentation lives in
     * the UI layer (i18n requirement): the domain stays free of user-facing English copy.
     */
    static String modeKey(HistoryItem item) {
        if (item.eventType() == HistoryEventType.DELETED) {
            return "history.mode.deleted";
        }
        return item.completedManually() ? "history.mode.manual" : "history.mode.timer";
    }

    public void showAndWait() {
        DialogPositioning.placeNearOwner(stage, -330, 40, 420, 420);
        stage.showAndWait();
    }
}
