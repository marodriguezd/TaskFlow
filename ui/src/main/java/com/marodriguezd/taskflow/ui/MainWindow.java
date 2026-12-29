package com.marodriguezd.taskflow.ui;

import com.marodriguezd.taskflow.domain.HistoryItem;
import com.marodriguezd.taskflow.domain.Task;
import com.marodriguezd.taskflow.domain.ThemeMode;
import com.marodriguezd.taskflow.domain.UserPreferences;
import com.marodriguezd.taskflow.domain.WindowGeometry;
import com.marodriguezd.taskflow.persistence.PreferenceRepository;
import com.marodriguezd.taskflow.service.PlatformService;
import com.marodriguezd.taskflow.service.TaskService;
import com.marodriguezd.taskflow.service.TimerService;
import com.marodriguezd.taskflow.ui.component.EmptyStateView;
import com.marodriguezd.taskflow.ui.component.HeaderView;
import com.marodriguezd.taskflow.ui.component.TaskCardView;
import com.marodriguezd.taskflow.ui.dialog.AboutDialog;
import com.marodriguezd.taskflow.ui.dialog.AddTaskDialog;
import com.marodriguezd.taskflow.ui.dialog.EditTaskDialog;
import com.marodriguezd.taskflow.ui.dialog.HistoryDialog;
import com.marodriguezd.taskflow.ui.i18n.Languages;
import com.marodriguezd.taskflow.ui.i18n.LocaleManager;
import com.marodriguezd.taskflow.ui.i18n.Messages;
import com.marodriguezd.taskflow.ui.theme.ThemeManager;
import com.marodriguezd.taskflow.ui.theme.UIConstants;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Side;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Main application window coordinating layout, task card rendering, and user interactions. */
public class MainWindow {

    private static final Logger log = LoggerFactory.getLogger(MainWindow.class);

    private final Stage stage;
    private final TaskService taskService;
    private final TimerService timerService;
    private final PreferenceRepository preferenceRepository;
    private final PlatformService platformService;
    private final ThemeManager themeManager;
    private final LocaleManager localeManager;

    private UserPreferences preferences;
    private final VBox root;
    private final HeaderView headerView;
    private final EmptyStateView emptyStateView;
    private final ScrollPane scrollPane;
    private final VBox taskList;
    private final Button addButton;
    private final Map<Long, TaskCardView> cardMap = new HashMap<>();
    private final ScheduledExecutorService geometrySaver =
            Executors.newSingleThreadScheduledExecutor(MainWindow::newGeometrySaveThread);
    private ScheduledFuture<?> pendingGeometrySave;
    private long geometrySaveGeneration;

    // User-initiated persistence (task CRUD, list reloads) runs on this single thread, never on
    // the FX thread: with busy_timeout=3000 a contended database could otherwise freeze the
    // window for seconds. Same pattern as the timer persistence executor in TaskService, but a
    // separate executor so UI work and timer writes stay decoupled.
    private final ExecutorService uiPersistenceExecutor =
            Executors.newSingleThreadExecutor(MainWindow::newUiPersistenceThread);
    private long renderGeneration;

    private boolean closed = false;
    private boolean isResizing = false;
    private int resizeMode = 0; // bitmask: 1=left, 2=right, 4=top, 8=bottom
    private double resizeStartScreenX;
    private double resizeStartScreenY;
    private double resizeStartWidth;
    private double resizeStartHeight;
    private double resizeStartX;
    private double resizeStartY;

    private static Thread newGeometrySaveThread(Runnable runnable) {
        Thread thread = new Thread(runnable, "taskflow-geometry-save");
        thread.setDaemon(true);
        return thread;
    }

    private static Thread newUiPersistenceThread(Runnable runnable) {
        Thread thread = new Thread(runnable, "taskflow-ui-persistence");
        thread.setDaemon(true);
        return thread;
    }

    /**
     * Builds the main window: header, task list, add button and all event wiring.
     *
     * @param stage the primary stage, restyled as the frameless transparent panel
     * @param taskService service for task operations
     * @param timerService service driving the countdown timers
     * @param preferenceRepository repository the window loads and saves preferences through
     * @param platformService platform-specific paths and defaults
     * @param themeManager theme manager for the window scene
     * @param localeManager locale manager for the window texts
     */
    public MainWindow(
            Stage stage,
            TaskService taskService,
            TimerService timerService,
            PreferenceRepository preferenceRepository,
            PlatformService platformService,
            ThemeManager themeManager,
            LocaleManager localeManager) {
        this.stage = stage;
        this.taskService = taskService;
        this.timerService = timerService;
        this.preferenceRepository = preferenceRepository;
        this.platformService = platformService;
        this.themeManager = themeManager;
        this.localeManager = localeManager;

        this.preferences =
                preferenceRepository.loadPreferences(platformService.getDefaultAlwaysOnTop());

        // The floating liquid glass panel is always frameless: transparent stage, custom
        // drag header and edge resize instead of native window chrome.
        stage.initStyle(StageStyle.TRANSPARENT);

        stage.setTitle("TaskFlow");
        stage.setAlwaysOnTop(preferences.alwaysOnTop());

        stage.setMinWidth(UIConstants.PANEL_MIN_WIDTH);
        stage.setMinHeight(UIConstants.PANEL_MIN_HEIGHT);
        if (!platformService.isWindows()) {
            stage.setMaxWidth(UIConstants.PANEL_MAX_WIDTH);
            stage.setMaxHeight(UIConstants.PANEL_MAX_HEIGHT);
        }

        root = new VBox();
        root.getStyleClass().add("main-panel");
        root.getStyleClass().add("main-panel-frameless");
        applyGlassOpacity(preferences.glassOpacity());

        headerView =
                new HeaderView(
                        stage,
                        preferences.theme(),
                        preferences.alwaysOnTop(),
                        preferences.soundEnabled());
        headerView.getSoundButton().setOnAction(e -> toggleSound());
        headerView.getPinButton().setOnAction(e -> toggleAlwaysOnTop());
        headerView.getHistoryButton().setOnAction(e -> openHistoryDialog());
        headerView.getThemeButton().setOnAction(e -> toggleTheme());
        headerView.getLanguageButton().setOnAction(e -> openLanguageMenu());
        headerView.getInfoButton().setOnAction(e -> openAboutDialog());
        headerView.getCloseButton().setOnAction(e -> closeApplication());

        StackPane centerStack = new StackPane();
        VBox.setVgrow(centerStack, javafx.scene.layout.Priority.ALWAYS);

        emptyStateView = new EmptyStateView();

        taskList = new VBox(8);
        taskList.setPadding(new Insets(10, 10, 10, 10));

        scrollPane = new ScrollPane(taskList);
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);

        centerStack.getChildren().addAll(emptyStateView, scrollPane);

        HBox footer = new HBox();
        footer.setAlignment(Pos.CENTER);
        footer.setPadding(new Insets(10, 12, 10, 12));
        footer.setPrefHeight(58.0);
        footer.getStyleClass().add("footer-bar");
        footer.getStyleClass().add("footer-bar-frameless");

        addButton = new Button(Messages.get("footer.newTask"));
        addButton.getStyleClass().add("btn-primary");
        addButton.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(addButton, javafx.scene.layout.Priority.ALWAYS);
        addButton.setOnAction(e -> openAddTaskDialog());
        footer.getChildren().add(addButton);

        root.getChildren().addAll(headerView, centerStack, footer);

        Scene scene = new Scene(root);
        scene.setFill(javafx.scene.paint.Color.TRANSPARENT);
        themeManager.registerScene(scene);
        stage.setScene(scene);

        timerService.addTickListener(this::onTimerTick);
        timerService.addRunningStateListener(this::onTimerRunningChanged);
        timerService.addCompletionListener(this::onTimerCompleted);

        restoreWindowGeometry();
        setupGeometryPersistence();

        // Runtime language switching: re-render every localized text in place
        localeManager.addLocaleChangeListener(tag -> refreshLanguageUi());

        setupFramelessEdgeResize(scene, root);

        renderTasks();
    }

    /**
     * Requests a task-list reload. The SQLite read runs on {@link #uiPersistenceExecutor}; only the
     * repaint touches the FX thread. Each request carries a generation so a load that was overtaken
     * by a newer request can never paint stale data over it.
     */
    private void renderTasks() {
        long generation = ++renderGeneration;
        submitUiPersistence(() -> loadAndRender(generation));
    }

    /**
     * Runs a user-initiated write (delete, complete, create, edit, restore) on the persistence
     * executor and reloads the list inside the same queued unit, so a write and the render that
     * reflects it keep their cause-effect order. A failed write is logged, never swallowed, and the
     * list still reloads from the persisted state.
     */
    private void runPersistenceAndRender(Runnable write) {
        long generation = ++renderGeneration;
        submitUiPersistence(() -> runWriteThenRender(write, generation));
    }

    private void runWriteThenRender(Runnable write, long generation) {
        try {
            write.run();
        } catch (RuntimeException e) {
            log.error("Background task operation failed", e);
        }
        loadAndRender(generation);
    }

    private void submitUiPersistence(Runnable work) {
        try {
            uiPersistenceExecutor.execute(work);
        } catch (RejectedExecutionException e) {
            log.warn("UI persistence executor is shutting down; dropping background work", e);
        }
    }

    /** Runs on {@link #uiPersistenceExecutor}: loads the persisted state and posts the repaint. */
    private void loadAndRender(long generation) {
        List<Task> tasks;
        Long runningTaskId;
        try {
            tasks = taskService.getAllTasks();
            runningTaskId = timerService.getRunningTaskId().orElse(null);
        } catch (RuntimeException e) {
            log.error("Could not load tasks for rendering", e);
            return;
        }
        Platform.runLater(() -> applyTaskList(generation, tasks, runningTaskId));
    }

    /**
     * Repaints the task list on the FX thread, unless a newer render request superseded this one.
     */
    private void applyTaskList(long generation, List<Task> tasks, Long runningTaskId) {
        if (closed || generation != renderGeneration) {
            return;
        }
        taskList.getChildren().clear();
        cardMap.clear();

        int count = tasks.size();

        headerView.updateTaskCount(count);
        scrollPane.setVisible(count > 0);
        emptyStateView.setVisible(count == 0);

        for (Task task : tasks) {
            boolean isRunning = runningTaskId != null && runningTaskId.equals(task.id());
            TaskCardView card = new TaskCardView(task, isRunning);

            card.setOnPlayToggle(t -> timerService.toggle(t));
            card.setOnEdit(this::openEditTaskDialog);
            card.setOnDelete(
                    t -> runPersistenceAndRender(() -> taskService.deleteTask(t.id(), true)));
            card.setOnComplete(
                    t -> runPersistenceAndRender(() -> taskService.completeTaskManually(t.id())));

            cardMap.put(task.id(), card);
            taskList.getChildren().add(card);
        }
    }

    // TimerService listeners fire on its background thread (or on whichever thread called
    // start/pause), but the scene graph may only be touched on the FX thread: run directly when
    // already there, hop through runLater otherwise. The two callbacks below follow the same
    // pattern.
    private void onTimerTick(Task activeTask) {
        if (Platform.isFxApplicationThread()) {
            applyTimerTick(activeTask);
        } else {
            Platform.runLater(() -> applyTimerTick(activeTask));
        }
    }

    private void applyTimerTick(Task activeTask) {
        if (!timerService.isLatestSnapshot(activeTask)) {
            return;
        }
        TaskCardView card = cardMap.get(activeTask.id());
        if (card != null) {
            card.updateTask(activeTask);
        }
    }

    private void onTimerRunningChanged(Long taskId, Boolean isRunning) {
        // Same thread hop as onTimerTick: repaint on the FX thread, wherever this arrived from.
        Runnable update = () -> applyRunningState(taskId, isRunning);
        if (Platform.isFxApplicationThread()) {
            update.run();
        } else {
            Platform.runLater(update);
        }
    }

    private void applyRunningState(Long taskId, Boolean isRunning) {
        if (timerService.isRunning(taskId) != isRunning) {
            return;
        }
        TaskCardView card = cardMap.get(taskId);
        if (card != null) {
            card.setRunning(isRunning);
        }
    }

    private void onTimerCompleted(Task completedTask) {
        // Same thread hop as onTimerTick: repaint on the FX thread, wherever this arrived from.
        Runnable update = () -> applyCompletion(completedTask);
        if (Platform.isFxApplicationThread()) {
            update.run();
        } else {
            Platform.runLater(update);
        }
    }

    private void applyCompletion(Task completedTask) {
        if (!timerService.isLatestSnapshot(completedTask)) {
            return;
        }
        TaskCardView card = cardMap.get(completedTask.id());
        if (card != null) {
            card.updateTask(completedTask.withRemainingSeconds(0));
            card.setRunning(false);
        }
    }

    private void openAddTaskDialog() {
        AddTaskDialog dialog = new AddTaskDialog(stage, themeManager);
        dialog.showAndWait()
                .ifPresent(data ->
                        runPersistenceAndRender(() ->
                                taskService.createTask(
                                        data.name(), data.priority(), data.minutes())));
    }

    private void openEditTaskDialog(Task task) {
        EditTaskDialog dialog = new EditTaskDialog(stage, themeManager, task);
        dialog.showAndWait()
                .ifPresent(data ->
                        runPersistenceAndRender(() ->
                                taskService.updateTask(
                                        task.id(), data.name(), data.priority(), data.minutes())));
    }

    private void openHistoryDialog() {
        HistoryDialog dialog =
                new HistoryDialog(stage, themeManager, taskService, this::restoreTaskFromHistory);
        dialog.showAndWait();
    }

    void openAboutDialog() {
        AboutDialog dialog =
                new AboutDialog(
                        stage,
                        themeManager,
                        preferences.glassOpacity(),
                        newOpacity -> {
                            preferences = preferences.withGlassOpacity(newOpacity);
                            applyGlassOpacity(newOpacity);
                        });
        dialog.showAndWait();
        preferenceRepository.savePreferences(preferences);
    }

    private void restoreTaskFromHistory(HistoryItem item) {
        long historyId = item.id();
        runPersistenceAndRender(() -> taskService.restoreTaskFromHistory(historyId));
    }

    private void toggleSound() {
        boolean selected = headerView.getSoundButton().isSelected();
        taskService.setSoundEnabled(selected);
        preferences = preferences.withSoundEnabled(selected);
        preferenceRepository.savePreferences(preferences);
    }

    private void toggleAlwaysOnTop() {
        boolean selected = headerView.getPinButton().isSelected();
        stage.setAlwaysOnTop(selected);
        preferences = preferences.withAlwaysOnTop(selected);
        preferenceRepository.savePreferences(preferences);
    }

    private void toggleTheme() {
        themeManager.toggleTheme();
        preferences = preferences.withTheme(themeManager.getCurrentTheme());
        preferenceRepository.savePreferences(preferences);
        headerView.updateThemeIcon(themeManager.getCurrentTheme());
        applyGlassOpacity(preferences.glassOpacity());
    }

    private void applyGlassOpacity(double opacity) {
        boolean isDark = themeManager.getCurrentTheme() == ThemeMode.DARK;
        double alphaTop = Math.min(1.0, opacity);
        double alphaBottom = Math.min(1.0, opacity + 0.06);
        if (isDark) {
            root.setStyle(
                    String.format(
                            Locale.ROOT,
                            "-fx-background-color: linear-gradient(to bottom, rgba(255, 255, 255,"
                                    + " 0.13) 0%%, rgba(255, 255, 255, 0.0) 22%%),"
                                    + " radial-gradient(focus-distance 0%%, center 25%% 15%%, radius"
                                    + " 65%%, rgba(165, 212, 139, 0.20), transparent),"
                                    + " radial-gradient(focus-distance 0%%, center 80%% 85%%, radius"
                                    + " 60%%, rgba(133, 215, 174, 0.16), transparent),"
                                    + " linear-gradient(to bottom, rgba(17, 19, 26, %.3f) 0%%, rgba(17,"
                                    + " 19, 26, %.3f) 100%%);",
                            alphaTop,
                            alphaBottom));
        } else {
            root.setStyle(
                    String.format(
                            Locale.ROOT,
                            "-fx-background-color: linear-gradient(to bottom, rgba(255, 255, 255,"
                                    + " 0.55) 0%%, rgba(255, 255, 255, 0.0) 22%%),"
                                    + " radial-gradient(focus-distance 0%%, center 25%% 15%%, radius"
                                    + " 65%%, rgba(165, 212, 139, 0.22), transparent),"
                                    + " radial-gradient(focus-distance 0%%, center 80%% 85%%, radius"
                                    + " 60%%, rgba(133, 215, 174, 0.18), transparent),"
                                    + " linear-gradient(to bottom, rgba(244, 247, 240, %.3f) 0%%,"
                                    + " rgba(237, 241, 232, %.3f) 100%%);",
                            alphaTop,
                            alphaBottom));
        }
    }

    /** Shows the language picker anchored to the globe button. */
    private void openLanguageMenu() {
        ContextMenu menu = new ContextMenu();
        for (String tag : Languages.SUPPORTED) {
            CheckMenuItem item = new CheckMenuItem(Languages.nativeName(tag));
            item.setSelected(tag.equals(localeManager.getCurrentTag()));
            item.setOnAction(e -> switchLanguage(tag));
            menu.getItems().add(item);
        }
        // Popups use their own scene — inherit the active theme stylesheets for consistent look
        menu.setOnShowing(e -> {
            if (stage.getScene() != null) {
                menu.getScene().getStylesheets().setAll(stage.getScene().getStylesheets());
            }
        });
        menu.show(headerView.getLanguageButton(), Side.BOTTOM, 0, 0);
    }

    /** Switches the UI language at runtime and persists the choice. */
    private void switchLanguage(String tag) {
        if (!localeManager.setLocale(tag)) {
            return;
        }
        preferences = preferences.withLanguage(tag);
        preferenceRepository.savePreferences(preferences);
        // refreshLanguageUi() runs via the locale change listener
    }

    /** Re-renders every localized element of the main window without restarting. */
    private void refreshLanguageUi() {
        headerView.refreshTexts();
        emptyStateView.refreshTexts();
        addButton.setText(Messages.get("footer.newTask"));
        renderTasks();
    }

    private void restoreWindowGeometry() {
        List<javafx.geometry.Rectangle2D> bounds =
                Screen.getScreens().stream().map(Screen::getVisualBounds).toList();
        WindowGeometry resolved =
                WindowGeometryResolver.resolve(
                        preferenceRepository.loadGeometry().orElse(null), bounds);
        stage.setWidth(resolved.width());
        stage.setHeight(resolved.height());
        stage.setX(resolved.x());
        stage.setY(resolved.y());
    }

    private void setupGeometryPersistence() {
        stage.xProperty().addListener((obs, oldVal, newVal) -> saveGeometry());
        stage.yProperty().addListener((obs, oldVal, newVal) -> saveGeometry());
        stage.widthProperty().addListener((obs, oldVal, newVal) -> saveGeometry());
        stage.heightProperty().addListener((obs, oldVal, newVal) -> saveGeometry());
        stage.setOnCloseRequest(e -> closeApplication());
    }

    private synchronized void saveGeometry() {
        if (closed || !stage.isShowing() || stage.isIconified()) {
            return;
        }
        WindowGeometry geometry =
                new WindowGeometry(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
        if (pendingGeometrySave != null) {
            pendingGeometrySave.cancel(false);
        }
        long generation = ++geometrySaveGeneration;
        pendingGeometrySave =
                geometrySaver.schedule(
                        () -> saveGeometryIfValid(geometry, generation),
                        300,
                        TimeUnit.MILLISECONDS);
    }

    private void saveGeometryIfValid(WindowGeometry geometry, long generation) {
        synchronized (this) {
            if (generation != geometrySaveGeneration) {
                return;
            }
        }
        if (isValidGeometry(geometry)) {
            try {
                preferenceRepository.saveGeometry(geometry);
            } catch (RuntimeException e) {
                log.warn("Could not persist window geometry", e);
            }
        }
    }

    private boolean isValidGeometry(WindowGeometry geometry) {
        return geometry.width() >= UIConstants.PANEL_MIN_WIDTH
                && geometry.height() >= UIConstants.PANEL_MIN_HEIGHT
                && Double.isFinite(geometry.x())
                && Double.isFinite(geometry.y());
    }

    private void flushGeometry() {
        boolean shouldSave = stage.isShowing() && !stage.isIconified();
        WindowGeometry geometry =
                new WindowGeometry(stage.getX(), stage.getY(), stage.getWidth(), stage.getHeight());
        synchronized (this) {
            geometrySaveGeneration++;
            if (pendingGeometrySave != null) {
                pendingGeometrySave.cancel(false);
                pendingGeometrySave = null;
            }
        }
        if (shouldSave && isValidGeometry(geometry)) {
            try {
                // Queue behind any write already in progress so the final geometry wins.
                geometrySaver.submit(() -> preferenceRepository.saveGeometry(geometry)).get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn("Interrupted while flushing window geometry", e);
            } catch (java.util.concurrent.ExecutionException e) {
                log.warn("Could not flush window geometry", e.getCause());
            }
        }
    }

    private void setupFramelessEdgeResize(Scene scene, VBox root) {
        scene.setOnMouseMoved(e -> {
            if (isResizing) return;
            int mode =
                    resizeModeAt(e.getSceneX(), e.getSceneY(), scene.getWidth(), scene.getHeight());
            scene.setCursor(cursorForResizeMode(mode));
        });

        scene.setOnMousePressed(e -> {
            resizeMode =
                    resizeModeAt(e.getSceneX(), e.getSceneY(), scene.getWidth(), scene.getHeight());

            if (resizeMode != 0) {
                beginResize(e);
            }
        });

        scene.setOnMouseDragged(e -> {
            if (!isResizing || resizeMode == 0) return;
            applyResize(e);
        });

        scene.setOnMouseReleased(e -> {
            isResizing = false;
            resizeMode = 0;
            saveGeometry();
        });
    }

    /** Bitmask of the window edges the point touches: 1=left, 2=right, 4=top, 8=bottom. */
    private int resizeModeAt(double x, double y, double width, double height) {
        int margin = UIConstants.RESIZE_MARGIN;
        int mode = 0;
        if (x <= margin) mode |= 1;
        if (x >= width - margin) mode |= 2;
        if (y <= margin) mode |= 4;
        if (y >= height - margin) mode |= 8;
        return mode;
    }

    private Cursor cursorForResizeMode(int mode) {
        return switch (mode) {
            case 1 | 4, 2 | 8 -> Cursor.NW_RESIZE;
            case 2 | 4, 1 | 8 -> Cursor.NE_RESIZE;
            case 1, 2 -> Cursor.H_RESIZE;
            case 4, 8 -> Cursor.V_RESIZE;
            default -> Cursor.DEFAULT;
        };
    }

    private void beginResize(MouseEvent e) {
        isResizing = true;
        resizeStartScreenX = e.getScreenX();
        resizeStartScreenY = e.getScreenY();
        resizeStartWidth = stage.getWidth();
        resizeStartHeight = stage.getHeight();
        resizeStartX = stage.getX();
        resizeStartY = stage.getY();
    }

    private void applyResize(MouseEvent e) {
        double dx = e.getScreenX() - resizeStartScreenX;
        double dy = e.getScreenY() - resizeStartScreenY;
        applyHorizontalResize(dx);
        applyVerticalResize(dy);
    }

    private void applyHorizontalResize(double dx) {
        if ((resizeMode & 2) != 0) {
            stage.setWidth(Math.max(UIConstants.PANEL_MIN_WIDTH, resizeStartWidth + dx));
        } else if ((resizeMode & 1) != 0) {
            double newW = Math.max(UIConstants.PANEL_MIN_WIDTH, resizeStartWidth - dx);
            stage.setWidth(newW);
            stage.setX(resizeStartX + (resizeStartWidth - newW));
        }
    }

    private void applyVerticalResize(double dy) {
        if ((resizeMode & 8) != 0) {
            stage.setHeight(Math.max(UIConstants.PANEL_MIN_HEIGHT, resizeStartHeight + dy));
        } else if ((resizeMode & 4) != 0) {
            double newH = Math.max(UIConstants.PANEL_MIN_HEIGHT, resizeStartHeight - dy);
            stage.setHeight(newH);
            stage.setY(resizeStartY + (resizeStartHeight - newH));
        }
    }

    /**
     * Releases window-owned resources exactly once. Called on window close and again from {@code
     * TaskFlowApp.stop()} (macOS quit does not fire a close request), so it must be idempotent.
     * Pausing the timer here lets the service drain the final remaining-time write while the
     * database is still open.
     */
    public void shutdown() {
        if (closed) {
            return;
        }
        closed = true;
        flushGeometry();
        geometrySaver.shutdown();
        shutdownUiPersistenceExecutor();
        timerService.pause();
    }

    /**
     * Drains queued UI persistence work (bounded, like {@code TaskService.shutdown()}) so the last
     * user action is persisted before {@code TaskFlowApp.stop()} closes the database. Queued work
     * only posts repaints via {@code Platform.runLater} and never waits on the FX thread, so
     * awaiting it here cannot deadlock.
     */
    private void shutdownUiPersistenceExecutor() {
        uiPersistenceExecutor.shutdown();
        try {
            if (!uiPersistenceExecutor.awaitTermination(3, TimeUnit.SECONDS)) {
                uiPersistenceExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            uiPersistenceExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    private void closeApplication() {
        // Normal JavaFX shutdown: the toolkit invokes TaskFlowApp.stop(), which releases the
        // database. A racing System.exit(0) would kill the JVM before stop() gets to run.
        shutdown();
        Platform.exit();
    }

    /** Shows the main window. */
    public void show() {
        stage.show();
    }
}
