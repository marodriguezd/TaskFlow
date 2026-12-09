package io.github.marodriguezd.taskflow.ui.dialog;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.marodriguezd.taskflow.domain.HistoryEventType;
import io.github.marodriguezd.taskflow.domain.HistoryItem;
import io.github.marodriguezd.taskflow.domain.Priority;
import io.github.marodriguezd.taskflow.domain.ThemeMode;
import io.github.marodriguezd.taskflow.persistence.DatabaseManager;
import io.github.marodriguezd.taskflow.persistence.SqliteHistoryRepository;
import io.github.marodriguezd.taskflow.persistence.SqliteTaskRepository;
import io.github.marodriguezd.taskflow.service.PlatformService;
import io.github.marodriguezd.taskflow.service.SoundService;
import io.github.marodriguezd.taskflow.service.TaskService;
import io.github.marodriguezd.taskflow.service.TimerService;
import io.github.marodriguezd.taskflow.ui.JavaFxTestSupport;
import io.github.marodriguezd.taskflow.ui.i18n.Messages;
import io.github.marodriguezd.taskflow.ui.theme.ThemeManager;
import java.lang.reflect.Field;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.stage.Stage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Headless coverage for history-mode presentation. This behavior previously lived in {@code
 * HistoryItem.getModeDescription()} (English copy inside the domain) and was deliberately moved to
 * the UI layer for i18n; the mapping and its English rendering are asserted here so no behavioral
 * coverage is lost. No JavaFX toolkit is required: only a static key-mapping method is exercised.
 */
class HistoryDialogTest {

    @BeforeEach
    void setUp() {
        Messages.setLocale(Locale.ENGLISH);
    }

    @AfterEach
    void tearDown() {
        Messages.setLocale(Locale.ENGLISH);
    }

    private static HistoryItem item(HistoryEventType type, boolean completedManually) {
        return new HistoryItem(
                1L, "T1", Priority.MEDIUM, 600, 300, type, completedManually, Instant.now());
    }

    @Test
    @DisplayName("Timer completion maps to 'Completed by timer' (English rendering preserved)")
    void testTimerCompletionMode() {
        HistoryItem timer = item(HistoryEventType.COMPLETED, false);
        String key = HistoryDialog.modeKey(timer);
        assertThat(key).isEqualTo("history.mode.timer");
        assertThat(Messages.get(key)).isEqualTo("Completed by timer");
    }

    @Test
    @DisplayName("Manual completion maps to 'Completed manually' (English rendering preserved)")
    void testManualCompletionMode() {
        HistoryItem manual = item(HistoryEventType.COMPLETED, true);
        String key = HistoryDialog.modeKey(manual);
        assertThat(key).isEqualTo("history.mode.manual");
        assertThat(Messages.get(key)).isEqualTo("Completed manually");
    }

    @Test
    @DisplayName("Deletion maps to 'Deleted' regardless of completedManually")
    void testDeletedMode() {
        HistoryItem deleted = item(HistoryEventType.DELETED, false);
        String key = HistoryDialog.modeKey(deleted);
        assertThat(key).isEqualTo("history.mode.deleted");
        assertThat(Messages.get(key)).isEqualTo("Deleted");
    }

    private static Stage stageOf(HistoryDialog dialog) throws Exception {
        Field stageField = HistoryDialog.class.getDeclaredField("stage");
        stageField.setAccessible(true);
        return (Stage) stageField.get(dialog);
    }

    private static void showDialog(HistoryDialog dialog) throws Exception {
        Stage stage = stageOf(dialog);
        CompletableFuture<Void> shown = new CompletableFuture<>();
        Platform.runLater(
                () -> {
                    // Showing creates the ScrollPane skin, without which scene-graph lookups
                    // cannot reach the lazily populated content list.
                    stage.show();
                    shown.complete(null);
                });
        shown.get(10, TimeUnit.SECONDS);
    }

    private static void closeDialog(HistoryDialog dialog) throws Exception {
        Stage stage = stageOf(dialog);
        CompletableFuture<Void> closed = new CompletableFuture<>();
        Platform.runLater(
                () -> {
                    stage.close();
                    closed.complete(null);
                });
        closed.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("Constructor does not block on the history read; rows appear when the load lands")
    void testHistoryLoadsAsynchronously() throws Exception {
        Assumptions.assumeTrue(
                JavaFxTestSupport.isAvailable(),
                "JavaFX display not available in this environment");

        DatabaseManager db = DatabaseManager.inMemory();
        SqliteTaskRepository taskRepo = new SqliteTaskRepository(db);
        SqliteHistoryRepository histRepo = new SqliteHistoryRepository(db);
        PlatformService platformService = new PlatformService();
        TimerService timerService = new TimerService();
        SoundService soundService = new SoundService(platformService);

        CountDownLatch loadStarted = new CountDownLatch(1);
        CountDownLatch releaseLoad = new CountDownLatch(1);
        HistoryItem historyItem = item(HistoryEventType.COMPLETED, true);
        TaskService blockingService =
                new TaskService(taskRepo, histRepo, timerService, soundService) {
                    @Override
                    public List<HistoryItem> getHistory() {
                        loadStarted.countDown();
                        try {
                            releaseLoad.await(10, TimeUnit.SECONDS);
                        } catch (InterruptedException e) {
                            Thread.currentThread().interrupt();
                        }
                        return List.of(historyItem);
                    }
                };
        try {
            CompletableFuture<HistoryDialog> constructed = new CompletableFuture<>();
            Platform.runLater(
                    () -> {
                        try {
                            constructed.complete(
                                    new HistoryDialog(
                                            new Stage(),
                                            new ThemeManager(ThemeMode.DARK),
                                            blockingService,
                                            null));
                        } catch (Throwable t) {
                            constructed.completeExceptionally(t);
                        }
                    });
            // A synchronous load would park the FX thread inside the constructor until the
            // latch times out (10 s); the future must complete well before that.
            HistoryDialog dialog = constructed.get(5, TimeUnit.SECONDS);
            try {
                assertThat(loadStarted.await(5, TimeUnit.SECONDS)).isTrue();
                showDialog(dialog);
                releaseLoad.countDown();

                Stage stage = stageOf(dialog);
                boolean populated =
                        JavaFxTestSupport.awaitFxCondition(
                                () ->
                                        stage.getScene().getRoot().lookupAll(".history-card").size()
                                                == 1,
                                10_000);
                assertThat(populated).isTrue();
            } finally {
                closeDialog(dialog);
            }
        } finally {
            blockingService.shutdown();
            timerService.shutdown();
            db.close();
        }
    }

    @Test
    @DisplayName("Empty history shows the empty-state label once the background load lands")
    void testEmptyHistoryShowsEmptyLabelAsynchronously() throws Exception {
        Assumptions.assumeTrue(
                JavaFxTestSupport.isAvailable(),
                "JavaFX display not available in this environment");

        DatabaseManager db = DatabaseManager.inMemory();
        SqliteTaskRepository taskRepo = new SqliteTaskRepository(db);
        SqliteHistoryRepository histRepo = new SqliteHistoryRepository(db);
        PlatformService platformService = new PlatformService();
        TimerService timerService = new TimerService();
        SoundService soundService = new SoundService(platformService);
        TaskService taskService = new TaskService(taskRepo, histRepo, timerService, soundService);
        try {
            CompletableFuture<HistoryDialog> constructed = new CompletableFuture<>();
            Platform.runLater(
                    () -> {
                        try {
                            constructed.complete(
                                    new HistoryDialog(
                                            new Stage(),
                                            new ThemeManager(ThemeMode.DARK),
                                            taskService,
                                            null));
                        } catch (Throwable t) {
                            constructed.completeExceptionally(t);
                        }
                    });
            HistoryDialog dialog = constructed.get(5, TimeUnit.SECONDS);
            try {
                showDialog(dialog);
                Stage stage = stageOf(dialog);
                boolean populated =
                        JavaFxTestSupport.awaitFxCondition(
                                () -> stage.getScene().getRoot().lookup(".history-empty") != null,
                                10_000);
                assertThat(populated).isTrue();
            } finally {
                closeDialog(dialog);
            }
        } finally {
            taskService.shutdown();
            timerService.shutdown();
            db.close();
        }
    }
}
