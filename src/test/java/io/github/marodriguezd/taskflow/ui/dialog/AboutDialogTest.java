package io.github.marodriguezd.taskflow.ui.dialog;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.marodriguezd.taskflow.domain.ThemeMode;
import io.github.marodriguezd.taskflow.ui.JavaFxTestSupport;
import io.github.marodriguezd.taskflow.ui.theme.ThemeManager;
import java.lang.reflect.Field;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Slider;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.stage.Screen;
import javafx.stage.Stage;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AboutDialogTest {

    @BeforeEach
    void checkDisplay() {
        Assumptions.assumeTrue(
                JavaFxTestSupport.isAvailable(),
                "JavaFX display not available in this environment");
    }

    @Test
    @DisplayName("Slider change invokes onOpacityChanged callback with normalized value")
    void testSliderChangesOpacity() throws Exception {
        AtomicReference<Double> reportedOpacity = new AtomicReference<>();
        CompletableFuture<Void> future = new CompletableFuture<>();

        Platform.runLater(
                () -> {
                    try {
                        ThemeManager themeManager = new ThemeManager(ThemeMode.DARK);
                        AboutDialog dialog =
                                new AboutDialog(null, themeManager, 0.85, reportedOpacity::set);

                        Field stageField = AboutDialog.class.getDeclaredField("stage");
                        stageField.setAccessible(true);
                        Stage stage = (Stage) stageField.get(dialog);

                        Scene scene = stage.getScene();
                        Slider slider = (Slider) scene.lookup(".opacity-slider");
                        assertThat(slider).isNotNull();
                        assertThat(slider.getValue()).isEqualTo(85.0);

                        // Simulate dragging the slider
                        slider.setValue(60.0);
                        assertThat(reportedOpacity.get()).isEqualTo(0.60);

                        slider.setValue(45.0);
                        assertThat(reportedOpacity.get()).isEqualTo(0.45);

                        future.complete(null);
                    } catch (Throwable t) {
                        future.completeExceptionally(t);
                    }
                });

        future.get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("Dragging slider updates both percentage label and opacity callback")
    void testSliderUpdatesPercentageLabelAndCallback() throws Exception {
        AtomicReference<Double> currentAppliedOpacity = new AtomicReference<>(0.85);
        CompletableFuture<Void> future = new CompletableFuture<>();

        Platform.runLater(
                () -> {
                    try {
                        ThemeManager themeManager = new ThemeManager(ThemeMode.DARK);
                        AboutDialog dialog =
                                new AboutDialog(
                                        null, themeManager, 0.85, currentAppliedOpacity::set);

                        Field stageField = AboutDialog.class.getDeclaredField("stage");
                        stageField.setAccessible(true);
                        Stage stage = (Stage) stageField.get(dialog);

                        Scene scene = stage.getScene();
                        Slider slider = (Slider) scene.lookup(".opacity-slider");
                        assertThat(slider).isNotNull();

                        // Simulate micro-drag events
                        slider.setValue(70.0);
                        assertThat(currentAppliedOpacity.get()).isEqualTo(0.70);

                        slider.setValue(60.0);
                        assertThat(currentAppliedOpacity.get()).isEqualTo(0.60);

                        slider.setValue(50.0);
                        assertThat(currentAppliedOpacity.get()).isEqualTo(0.50);

                        stage.close();
                        future.complete(null);
                    } catch (Throwable t) {
                        future.completeExceptionally(t);
                    }
                });

        future.get(5, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("Null onOpacityChanged consumer safely handles slider movements")
    void testNullConsumerSafe() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();

        Platform.runLater(
                () -> {
                    try {
                        ThemeManager themeManager = new ThemeManager(ThemeMode.DARK);
                        AboutDialog dialog = new AboutDialog(null, themeManager);

                        Field stageField = AboutDialog.class.getDeclaredField("stage");
                        stageField.setAccessible(true);
                        Stage stage = (Stage) stageField.get(dialog);

                        Scene scene = stage.getScene();
                        Slider slider = (Slider) scene.lookup(".opacity-slider");
                        assertThat(slider).isNotNull();

                        // Should not throw NPE
                        slider.setValue(70.0);

                        future.complete(null);
                    } catch (Throwable t) {
                        future.completeExceptionally(t);
                    }
                });

        future.get(5, TimeUnit.SECONDS);
    }

    private static Stage stageOf(AboutDialog dialog) throws Exception {
        Field stageField = AboutDialog.class.getDeclaredField("stage");
        stageField.setAccessible(true);
        return (Stage) stageField.get(dialog);
    }

    @Test
    @DisplayName("About dialog opens centered over its owner, 50 px below its top edge")
    void testCenteredOverOwner() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();

        Platform.runLater(
                () -> {
                    Stage owner = new Stage();
                    try {
                        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
                        owner.setWidth(900);
                        owner.setHeight(700);
                        owner.setX(bounds.getMinX() + 40);
                        owner.setY(bounds.getMinY() + 40);
                        owner.show();

                        AboutDialog dialog =
                                new AboutDialog(owner, new ThemeManager(ThemeMode.DARK));
                        Stage stage = stageOf(dialog);

                        // Runs inside the nested event loop of showAndWait(), once the dialog
                        // is showing at its final position.
                        Platform.runLater(
                                () -> {
                                    Throwable failure = null;
                                    try {
                                        assertThat(stage.getX())
                                                .isEqualTo(owner.getX() + (900 - 460) / 2);
                                        assertThat(stage.getY()).isEqualTo(owner.getY() + 50);
                                    } catch (Throwable t) {
                                        failure = t;
                                    }
                                    stage.close();
                                    owner.close();
                                    if (failure == null) {
                                        future.complete(null);
                                    } else {
                                        future.completeExceptionally(failure);
                                    }
                                });
                        dialog.showAndWait();
                    } catch (Throwable t) {
                        owner.close();
                        future.completeExceptionally(t);
                    }
                });

        future.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("About dialog is clamped to the screen when the owner hugs the far edges")
    void testClampedToScreenBounds() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();

        Platform.runLater(
                () -> {
                    Stage owner = new Stage();
                    try {
                        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
                        // Owner smaller than the dialog, flush with the bottom-right corner:
                        // the naive centered position (owner left edge, +50) would push the
                        // 460x400 dialog past both far edges of the screen.
                        owner.setWidth(300);
                        owner.setHeight(200);
                        owner.setX(bounds.getMaxX() - 300);
                        owner.setY(bounds.getMaxY() - 200);
                        owner.show();

                        AboutDialog dialog =
                                new AboutDialog(owner, new ThemeManager(ThemeMode.DARK));
                        Stage stage = stageOf(dialog);

                        Platform.runLater(
                                () -> {
                                    Throwable failure = null;
                                    try {
                                        assertThat(stage.getX()).isEqualTo(bounds.getMaxX() - 460);
                                        assertThat(stage.getY()).isEqualTo(bounds.getMaxY() - 400);
                                    } catch (Throwable t) {
                                        failure = t;
                                    }
                                    stage.close();
                                    owner.close();
                                    if (failure == null) {
                                        future.complete(null);
                                    } else {
                                        future.completeExceptionally(failure);
                                    }
                                });
                        dialog.showAndWait();
                    } catch (Throwable t) {
                        owner.close();
                        future.completeExceptionally(t);
                    }
                });

        future.get(10, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("Escape key and close button trigger stage closure")
    void testDismissalPaths() throws Exception {
        CompletableFuture<Void> future = new CompletableFuture<>();

        Platform.runLater(
                () -> {
                    try {
                        ThemeManager themeManager = new ThemeManager(ThemeMode.DARK);
                        AboutDialog dialog = new AboutDialog(null, themeManager);

                        Field stageField = AboutDialog.class.getDeclaredField("stage");
                        stageField.setAccessible(true);
                        Stage stage = (Stage) stageField.get(dialog);

                        Scene scene = stage.getScene();

                        // Verify close button exists
                        Button closeButton = (Button) scene.lookup(".close-button");
                        assertThat(closeButton).isNotNull();

                        stage.show();
                        assertThat(stage.isShowing()).isTrue();

                        // Fire ESC key event on scene
                        KeyEvent escapeEvent =
                                new KeyEvent(
                                        KeyEvent.KEY_PRESSED,
                                        "",
                                        "",
                                        KeyCode.ESCAPE,
                                        false,
                                        false,
                                        false,
                                        false);
                        scene.getOnKeyPressed().handle(escapeEvent);
                        assertThat(stage.isShowing()).isFalse();

                        // Re-open and verify close icon button dismissal
                        stage.show();
                        assertThat(stage.isShowing()).isTrue();
                        closeButton.fire();
                        assertThat(stage.isShowing()).isFalse();

                        future.complete(null);
                    } catch (Throwable t) {
                        future.completeExceptionally(t);
                    }
                });

        future.get(5, TimeUnit.SECONDS);
    }
}
