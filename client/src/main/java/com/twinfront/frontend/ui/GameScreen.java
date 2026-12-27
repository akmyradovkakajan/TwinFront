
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

        Label title = new Label("LORDS OF KINGS");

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

        Label hud = new Label(initialHud());
        hud.setStyle("-fx-text-fill: #E6C78C; -fx-font-size: 15px; -fx-padding: 6 12 10 12;");
        root.setTop(new javafx.scene.layout.VBox(top, hud));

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
        gameRenderer.focusBase(1, camera);

        Platform.runLater(() -> {

            canvas.requestFocus();

            render();
        });

        return root;
    }

    private String initialHud() {
        var map = gameRenderer.getMap();
        var r = map.startingResources();
        long population = map.getObjects().stream()
                .filter(o -> o.slot() == 1 && "units".equals(o.category())).count();
        return "OFFLINE PREVIEW  |  Wood " + r.get("wood") + "  Stone " + r.get("stone")
                + "  Food " + r.get("food") + "  Gold " + r.get("gold") + "  Iron " + r.get("iron")
                + "  |  Population " + population + "/" + map.maxPopulation()
                + "  |  " + map.maxMatchMinutes() + ":00 (initial)";
    }

    private String selectedInfo() {
        int x = inputController.getSelectedX(), y = inputController.getSelectedY();
        if (x < 0 || y < 0) return "";
        var map = gameRenderer.getMap();
        var object = map.getObjects().stream()
                .filter(o -> o.occupies(x, y) && (o.slot() > 0 || o.amount() > 0))
                .findFirst().orElse(null);
        if (object == null) return " | " + map.getTerrain(x, y)
                + " | walkable terrain " + map.isWalkable(x,y);
        return " | " + object.type() + (object.slot() > 0 ? " (Player " + object.slot() + ")" : "")
                + (object.hp() > 0 ? " HP " + object.hp() : "")
                + (object.amount() > 0 ? " amount " + object.amount() : "");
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
                + " | R: Reset" + selectedInfo()
        );
    }
    
}
