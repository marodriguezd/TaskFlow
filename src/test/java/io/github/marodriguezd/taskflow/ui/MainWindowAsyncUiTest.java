package io.github.marodriguezd.taskflow.ui;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.marodriguezd.taskflow.domain.Priority;
import io.github.marodriguezd.taskflow.domain.ThemeMode;
import io.github.marodriguezd.taskflow.domain.UserPreferences;
import io.github.marodriguezd.taskflow.domain.WindowGeometry;
import io.github.marodriguezd.taskflow.persistence.DatabaseManager;
import io.github.marodriguezd.taskflow.persistence.PreferenceRepository;
import io.github.marodriguezd.taskflow.persistence.SqliteHistoryRepository;
import io.github.marodriguezd.taskflow.persistence.SqliteTaskRepository;
import io.github.marodriguezd.taskflow.service.PlatformService;
import io.github.marodriguezd.taskflow.service.SoundService;
import io.github.marodriguezd.taskflow.service.TaskService;
import io.github.marodriguezd.taskflow.service.TimerService;
import io.github.marodriguezd.taskflow.ui.i18n.LocaleManager;
import io.github.marodriguezd.taskflow.ui.theme.ThemeManager;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Coverage for the asynchronous UI persistence model: task loads and card actions run on the
 * window's background persistence executor and only the repaint touches the FX thread. Tests await
 * the painted result with a bounded poll instead of assuming a synchronous render.
 */
class MainWindowAsyncUiTest {

    private static final long AWAIT_MILLIS = 10_000;

    @BeforeEach
    void checkDisplay() {
        Assumptions.assumeTrue(
                JavaFxTestSupport.isAvailable(),
                "JavaFX display not available in this environment");
    }

    private static final class Fixture {
        DatabaseManager db;
        TaskService taskService;
        TimerService timerService;
        Stage stage;
        MainWindow window;
    }

    private static PreferenceRepository stubPreferences() {
        return new PreferenceRepository() {
            @Override
            public UserPreferences loadPreferences(boolean defaultAlwaysOnTop) {
                return UserPreferences.defaults(false);
            }

            @Override
            public void savePreferences(UserPreferences preferences) {}

            @Override
            public Optional<WindowGeometry> loadGeometry() {
                return Optional.empty();
            }

            @Override
            public void saveGeometry(WindowGeometry geometry) {}
        };
    }

    private Fixture createWindow(String... taskNames) throws Exception {
        CompletableFuture<Fixture> future = new CompletableFuture<>();
        Platform.runLater(
                () -> {
                    try {
                        Fixture fixture = new Fixture();
                        fixture.db = DatabaseManager.inMemory();
                        SqliteTaskRepository taskRepo = new SqliteTaskRepository(fixture.db);
                        SqliteHistoryRepository histRepo = new SqliteHistoryRepository(fixture.db);
                        PlatformService platformService = new PlatformService();
                        fixture.timerService = new TimerService();
                        SoundService soundService = new SoundService(platformService);
                        fixture.taskService =
                                new TaskService(
                                        taskRepo, histRepo, fixture.timerService, soundService);
                        for (String name : taskNames) {
                            fixture.taskService.createTask(name, Priority.MEDIUM, 25);
                        }
                        fixture.stage = new Stage();
                        fixture.window =
                                new MainWindow(
                                        fixture.stage,
                                        fixture.taskService,
                                        fixture.timerService,
                                        stubPreferences(),
                                        platformService,
                                        new ThemeManager(ThemeMode.DARK),
                                        new LocaleManager("en"));
                        fixture.stage.show();
                        future.complete(fixture);
                    } catch (Throwable t) {
                        future.completeExceptionally(t);
                    }
                });
        return future.get(AWAIT_MILLIS, TimeUnit.MILLISECONDS);
    }

    private void closeFixture(Fixture fixture) throws Exception {
        CompletableFuture<Void> done = new CompletableFuture<>();
        Platform.runLater(
                () -> {
                    try {
                        fixture.window.shutdown();
                        fixture.stage.close();
                        done.complete(null);
                    } catch (Throwable t) {
                        done.completeExceptionally(t);
                    }
                });
        done.get(AWAIT_MILLIS, TimeUnit.MILLISECONDS);
        fixture.taskService.shutdown();
        fixture.timerService.shutdown();
        fixture.db.close();
    }

    private static int cardCount(Fixture fixture) {
        // Only call on the FX thread (inside awaitFxCondition probes).
        return fixture.stage.getScene().getRoot().lookupAll(".task-card").size();
    }

    private void fireCardButton(Fixture fixture, String styleClass) throws Exception {
        CompletableFuture<Void> fired = new CompletableFuture<>();
        Platform.runLater(
                () -> {
                    try {
                        Button button =
                                (Button) fixture.stage.getScene().getRoot().lookup(styleClass);
                        assertThat(button).isNotNull();
                        button.fire();
                        fired.complete(null);
                    } catch (Throwable t) {
                        fired.completeExceptionally(t);
                    }
                });
        fired.get(AWAIT_MILLIS, TimeUnit.MILLISECONDS);
    }

    @Test
    @DisplayName("Initial render paints the tasks loaded in the background")
    void testRendersTasksLoadedInBackground() throws Exception {
        Fixture fixture = createWindow("Alpha", "Beta");
        try {
            boolean rendered =
                    JavaFxTestSupport.awaitFxCondition(() -> cardCount(fixture) == 2, AWAIT_MILLIS);
            assertThat(rendered).isTrue();

            CompletableFuture<List<String>> names = new CompletableFuture<>();
            Platform.runLater(
                    () ->
                            names.complete(
                                    fixture
                                            .stage
                                            .getScene()
                                            .getRoot()
                                            .lookupAll(".task-name")
                                            .stream()
                                            .map(node -> ((Label) node).getText())
                                            .toList()));
            assertThat(names.get(AWAIT_MILLIS, TimeUnit.MILLISECONDS))
                    .containsExactlyInAnyOrder("Alpha", "Beta");
        } finally {
            closeFixture(fixture);
        }
    }

    @Test
    @DisplayName("Deleting from a card persists the delete before the repaint drops the card")
    void testDeleteFromCardRemovesTaskAndRepaints() throws Exception {
        Fixture fixture = createWindow("Alpha");
        try {
            assertThat(
                            JavaFxTestSupport.awaitFxCondition(
                                    () -> cardCount(fixture) == 1, AWAIT_MILLIS))
                    .isTrue();

            fireCardButton(fixture, ".card-delete-button");

            assertThat(
                            JavaFxTestSupport.awaitFxCondition(
                                    () -> cardCount(fixture) == 0, AWAIT_MILLIS))
                    .isTrue();
            // The card only disappears in the render that follows the write, so by the time it
            // is gone the delete must already be persisted.
            assertThat(fixture.taskService.getAllTasks()).isEmpty();
            assertThat(fixture.taskService.getHistory()).hasSize(1);
        } finally {
            closeFixture(fixture);
        }
    }

    @Test
    @DisplayName("Completing from a card moves the task to history and repaints without it")
    void testCompleteFromCardMovesTaskToHistory() throws Exception {
        Fixture fixture = createWindow("Alpha");
        try {
            assertThat(
                            JavaFxTestSupport.awaitFxCondition(
                                    () -> cardCount(fixture) == 1, AWAIT_MILLIS))
                    .isTrue();

            fireCardButton(fixture, ".complete-button");

            assertThat(
                            JavaFxTestSupport.awaitFxCondition(
                                    () -> cardCount(fixture) == 0, AWAIT_MILLIS))
                    .isTrue();
            assertThat(fixture.taskService.getAllTasks()).isEmpty();
            assertThat(fixture.taskService.getHistory()).hasSize(1);
        } finally {
            closeFixture(fixture);
        }
    }
}
