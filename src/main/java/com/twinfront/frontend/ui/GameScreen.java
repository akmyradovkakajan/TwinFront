
package com.twinfront.frontend.ui;

import com.twinfront.frontend.input.InputController;
import com.twinfront.frontend.rendering.Camera;
import com.twinfront.frontend.rendering.GameRenderer;
import com.twinfront.frontend.rendering.IsometricProjection;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;

public class GameScreen {

    private final SceneManager sceneManager;

    private final Canvas canvas = new Canvas();

    private final Camera camera = new Camera();

    private final GameRenderer gameRenderer =
            new GameRenderer();

    private final Label information = new Label();

    private final InputController inputController =
            new InputController(
                    canvas,
                    camera,
                    this::render
            );

    public GameScreen(SceneManager sceneManager) {

        this.sceneManager = sceneManager;
    }

    public Parent createView() {

        BorderPane root = new BorderPane();

        root.setStyle("-fx-background-color: #171C23;");

        Label title = new Label("LORDS OF VICTORY");

        title.setStyle(
                "-fx-text-fill: #E6C78C;" +
                "-fx-font-size: 20px;" +
                "-fx-font-weight: bold;"
        );

        Button back = new Button("BACK");

        back.setOnAction(event ->
                sceneManager.showLobbyMenu()
        );

        Button resetCamera = new Button("RESET CAMERA");

        resetCamera.setOnAction(event -> {

            camera.reset();

            canvas.requestFocus();

            render();
        });
        
        Button playerOneBase = new Button("BASE 1");

playerOneBase.setOnAction(event -> {

    gameRenderer.focusBase(1, camera);

    canvas.requestFocus();

    render();
});

Button playerTwoBase = new Button("BASE 2");

playerTwoBase.setOnAction(event -> {

    gameRenderer.focusBase(2, camera);

    canvas.requestFocus();

    render();
});

        HBox top = new HBox(
        20,
        title,
        back,
        resetCamera,
        playerOneBase,
        playerTwoBase
);

        top.setPadding(new Insets(10));
        top.setAlignment(Pos.CENTER_LEFT);

        root.setTop(top);

        StackPane viewport = new StackPane(canvas);

        viewport.setMinSize(0, 0);

        canvas.setManaged(false);

        canvas.widthProperty().bind(
                viewport.widthProperty()
        );

        canvas.heightProperty().bind(
                viewport.heightProperty()
        );

        root.setCenter(viewport);

        information.setStyle(
                "-fx-text-fill: white;" +
                "-fx-padding: 10px;"
        );

        root.setBottom(information);

        canvas.widthProperty().addListener(
                (obs, oldValue, newValue) -> render()
        );

        canvas.heightProperty().addListener(
                (obs, oldValue, newValue) -> render()
        );

        inputController.install();

        Platform.runLater(() -> {

            canvas.requestFocus();

            render();
        });

        return root;
    }

    private void render() {

        gameRenderer.render(
                canvas,
                camera,
                inputController.getSelectedX(),
                inputController.getSelectedY()
        );

        int mapSize = IsometricProjection.MAP_SIZE;

        information.setText(

                "Frontend Preview"
                + " | Map: " + mapSize + " x " + mapSize
                + " | Rotation: "
                + camera.getDirection() * 90 + "\u00B0"
                + " | Zoom: "
                + (int) (camera.getZoom() * 100) + "%"
                + " | Selected: "
                + inputController.getSelectedX()
                + ", "
                + inputController.getSelectedY()
                + " | Q/E: Rotate"
                + " | WASD: Move"
                + " | R: Reset"
        );
    }
    
}
