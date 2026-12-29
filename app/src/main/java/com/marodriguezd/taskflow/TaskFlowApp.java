package com.marodriguezd.taskflow;

import com.marodriguezd.taskflow.domain.UserPreferences;
import com.marodriguezd.taskflow.persistence.DatabaseManager;
import com.marodriguezd.taskflow.persistence.PreferenceRepository;
import com.marodriguezd.taskflow.persistence.SqliteHistoryRepository;
import com.marodriguezd.taskflow.persistence.SqlitePreferenceRepository;
import com.marodriguezd.taskflow.persistence.SqliteTaskRepository;
import com.marodriguezd.taskflow.service.PlatformService;
import com.marodriguezd.taskflow.service.SoundService;
import com.marodriguezd.taskflow.service.TaskService;
import com.marodriguezd.taskflow.service.TimerService;
import com.marodriguezd.taskflow.ui.MainWindow;
import com.marodriguezd.taskflow.ui.i18n.Languages;
import com.marodriguezd.taskflow.ui.i18n.LocaleManager;
import com.marodriguezd.taskflow.ui.i18n.Messages;
import com.marodriguezd.taskflow.ui.theme.ThemeManager;
import java.io.InputStream;
import java.nio.file.Path;
import javafx.application.Application;
import javafx.scene.control.Alert;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** JavaFX application entry point for TaskFlow. */
public class TaskFlowApp extends Application {

    private static final Logger log = LoggerFactory.getLogger(TaskFlowApp.class);

    /** Pre-rendered PNG sizes, so the OS can pick a crisp window/taskbar icon at any DPI. */
    private static final int[] ICON_SIZES = {16, 24, 32, 48, 64, 128, 256, 512};

    private DatabaseManager databaseManager;
    private TimerService timerService;
    private TaskService taskService;
    private MainWindow mainWindow;

    /** Wires the database, repositories and services, then builds and shows the main window. */
    @Override
    public void start(Stage primaryStage) {
        log.info("Starting TaskFlow Application (Java 25 / JavaFX)...");

        try {
            PlatformService platformService = new PlatformService();
            // A database that cannot be opened at all must not brick startup: it is quarantined
            // (renamed, never deleted) and the app starts with a fresh database; the user is
            // told below, once the UI language is known.
            databaseManager = DatabaseManager.openWithRecovery(platformService.getDatabasePath());

            SqliteTaskRepository taskRepository = new SqliteTaskRepository(databaseManager);
            SqliteHistoryRepository historyRepository =
                    new SqliteHistoryRepository(databaseManager);
            PreferenceRepository preferenceRepository =
                    new SqlitePreferenceRepository(databaseManager);

            UserPreferences preferences =
                    preferenceRepository.loadPreferences(platformService.getDefaultAlwaysOnTop());

            timerService = new TimerService();
            SoundService soundService = new SoundService(platformService);
            soundService.setSoundEnabled(preferences.soundEnabled());
            taskService =
                    new TaskService(taskRepository, historyRepository, timerService, soundService);

            preferences = resolveLanguage(preferences, preferenceRepository);
            LocaleManager localeManager = new LocaleManager(preferences.language());
            ThemeManager themeManager = new ThemeManager(preferences.theme());

            databaseManager.quarantinedDatabase().ifPresent(this::notifyDatabaseQuarantined);

            loadApplicationIcon(primaryStage);

            showMainWindow(
                    primaryStage,
                    preferenceRepository,
                    platformService,
                    themeManager,
                    localeManager);

        } catch (Exception e) {
            log.error("Fatal startup error in TaskFlow application", e);
            throw e;
        }
    }

    /**
     * Resolves the stored UI language, persisting the resolution when it changes anything, and
     * returns the preferences to continue with (their language is the resolved one).
     */
    private UserPreferences resolveLanguage(
            UserPreferences preferences, PreferenceRepository preferenceRepository) {
        // First run (blank) or corrupt value: resolve the UI language from the OS locale
        // and persist the resolution so later OS changes never silently flip the language.
        String resolvedLanguage = Languages.resolveStored(preferences.language());
        if (!resolvedLanguage.equals(preferences.language())) {
            preferences = preferences.withLanguage(resolvedLanguage);
            preferenceRepository.savePreferences(preferences);
            log.info("Resolved UI language to '{}'", resolvedLanguage);
        }
        return preferences;
    }

    private void showMainWindow(
            Stage primaryStage,
            PreferenceRepository preferenceRepository,
            PlatformService platformService,
            ThemeManager themeManager,
            LocaleManager localeManager) {
        mainWindow =
                new MainWindow(
                        primaryStage,
                        taskService,
                        timerService,
                        preferenceRepository,
                        platformService,
                        themeManager,
                        localeManager);
        mainWindow.show();
        log.info("TaskFlow application window rendered successfully.");
        SmokeTestSupport.signalStartupSuccess(primaryStage);
    }

    /**
     * Tells the user their previous database was unreadable and now lives, untouched, at the
     * quarantined path. The error log is the guaranteed channel; the dialog is best effort (if the
     * JavaFX toolkit cannot show it, startup continues regardless).
     */
    private void notifyDatabaseQuarantined(Path quarantined) {
        log.error(
                "The existing database could not be opened; it was quarantined to {} and TaskFlow"
                        + " started with a new empty database. No data was deleted.",
                quarantined.getFileName());
        try {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle(Messages.get("startup.database.title"));
            alert.setHeaderText(Messages.get("startup.database.title"));
            alert.setContentText(Messages.get("startup.database.message", quarantined.toString()));
            alert.showAndWait();
        } catch (RuntimeException e) {
            log.warn("Could not show the database recovery dialog: {}", e.getMessage());
        }
    }

    private void loadApplicationIcon(Stage stage) {
        for (int size : ICON_SIZES) {
            addIcon(stage, "/assets/generated/taskflow-" + size + ".png");
        }
        if (stage.getIcons().isEmpty()) {
            addIcon(stage, "/assets/TaskFlow.png");
        }
    }

    private void addIcon(Stage stage, String resource) {
        try (InputStream iconStream = getClass().getResourceAsStream(resource)) {
            if (iconStream != null) {
                stage.getIcons().add(new Image(iconStream));
            }
        } catch (Exception e) {
            log.warn("Could not load application icon {}: {}", resource, e.getMessage());
        }
    }

    /** Shuts the window, services and database down in that order. */
    @Override
    public void stop() {
        log.info("Stopping TaskFlow application and releasing database resources...");
        // Order matters: pausing via the window frees the last timer snapshot, the task service
        // then drains its persistence queue while the timer state is still valid, and only then
        // are the scheduler and the database torn down.
        if (mainWindow != null) {
            mainWindow.shutdown();
        }
        if (taskService != null) {
            taskService.shutdown();
        }
        if (timerService != null) {
            timerService.shutdown();
        }
        if (databaseManager != null) {
            databaseManager.close();
        }
    }

    /** Launches the JavaFX application. */
    public static void main(String[] args) {
        launch(args);
    }
}
