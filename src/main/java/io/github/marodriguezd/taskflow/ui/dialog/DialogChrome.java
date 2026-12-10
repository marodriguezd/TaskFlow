package io.github.marodriguezd.taskflow.ui.dialog;

import io.github.marodriguezd.taskflow.ui.theme.ThemeManager;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * Shared window chrome for the glass dialogs: transparent modal stage, themed scene, drag by the
 * card and scene lifecycle. The dialogs used to duplicate this code verbatim; it lives here so
 * every dialog builds its window exactly the same way.
 */
final class DialogChrome {

    private DialogChrome() {}

    /** Creates the transparent, application-modal dialog stage owned by {@code owner}. */
    static Stage createStage(Stage owner) {
        Stage stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(Modality.APPLICATION_MODAL);
        stage.initStyle(StageStyle.TRANSPARENT);
        return stage;
    }

    /**
     * Creates the transparent-filled scene for {@code root}, registers it with the theme manager
     * and sets it on the stage. When the stage hides, the scene is unregistered again — dialogs are
     * recreated on every open, so without this the theme manager would keep every closed dialog's
     * scene (and its whole graph) reachable for the lifetime of the app. {@code onHidden}
     * (nullable) runs after the unregistration, for dialog-specific teardown.
     */
    static Scene createScene(
            Parent root, Stage stage, ThemeManager themeManager, Runnable onHidden) {
        Scene scene = new Scene(root);
        scene.setFill(Color.TRANSPARENT);
        themeManager.registerScene(scene);
        stage.setOnHidden(
                e -> {
                    themeManager.unregisterScene(scene);
                    if (onHidden != null) {
                        onHidden.run();
                    }
                });
        stage.setScene(scene);
        return scene;
    }

    /** Closes the stage when ESC is pressed anywhere in the scene. */
    static void closeOnEscape(Scene scene, Stage stage) {
        scene.setOnKeyPressed(
                event -> {
                    if (event.getCode() == KeyCode.ESCAPE) {
                        stage.close();
                    }
                });
    }

    /** Lets the user move the dialog by pressing and dragging {@code node}. */
    static void installDrag(Node node, Stage stage) {
        double[] offset = new double[2];
        node.setOnMousePressed(
                e -> {
                    offset[0] = e.getSceneX();
                    offset[1] = e.getSceneY();
                });
        node.setOnMouseDragged(
                e -> {
                    stage.setX(e.getScreenX() - offset[0]);
                    stage.setY(e.getScreenY() - offset[1]);
                });
    }
}
