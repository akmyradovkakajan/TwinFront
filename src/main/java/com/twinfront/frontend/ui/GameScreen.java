package com.twinfront.frontend.ui;

import com.twinfront.frontend.rendering.IsometricProjection;

import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.scene.Parent;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;

public class GameScreen {

    private final SceneManager sceneManager;

    private final Canvas canvas = new Canvas();

    private final Label information = new Label();

    private int direction = 0;

    private double zoom = 1.0;

    private double cameraX = 0;
    private double cameraY = 0;

    private int selectedX = -1;
    private int selectedY = -1;

    public GameScreen(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
    }

    public Parent createView() {

        BorderPane root = new BorderPane();

        root.setStyle("-fx-background-color: #171C23;");

        Label title = new Label("TWINFRONT");

        title.setStyle(
                "-fx-text-fill: #E6C78C;" +
                "-fx-font-size: 20px;"
        );

        Button back = new Button("BACK");

        back.setOnAction(event ->
                sceneManager.showLobbyMenu()
        );

        HBox top = new HBox(20, title, back);
        top.setPadding(new Insets(10));

        root.setTop(top);

        StackPane viewport = new StackPane(canvas);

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

        canvas.setFocusTraversable(true);

        canvas.setOnMouseClicked(event -> {

            canvas.requestFocus();

            Point2D grid = IsometricProjection.screenToGrid(
                    event.getX(),
                    event.getY(),
                    direction,
                    getOriginX(),
                    getOriginY(),
                    zoom
            );

            selectedX = (int) Math.floor(grid.getX() + 0.5);
            selectedY = (int) Math.floor(grid.getY() + 0.5);

            if (selectedX < 0 || selectedX >= 64
                    || selectedY < 0 || selectedY >= 64) {

                selectedX = -1;
                selectedY = -1;
            }

            render();
        });

        canvas.setOnKeyPressed(event -> {

            switch (event.getCode()) {

                case Q -> direction =
                        Math.floorMod(direction - 1, 4);

                case E -> direction =
                        Math.floorMod(direction + 1, 4);

                case W, UP -> cameraY += 30;

                case S, DOWN -> cameraY -= 30;

                case A, LEFT -> cameraX += 30;

                case D, RIGHT -> cameraX -= 30;

                default -> {
                    return;
                }
            }

            render();
        });

        canvas.setOnScroll(event -> {

            double oldZoom = zoom;

            Point2D grid = IsometricProjection.screenToGrid(
                    event.getX(),
                    event.getY(),
                    direction,
                    getOriginX(),
                    getOriginY(),
                    oldZoom
            );

            if (event.getDeltaY() > 0) {
                zoom = Math.min(1.50, zoom + 0.25);
            } else {
                zoom = Math.max(0.75, zoom - 0.25);
            }

            Point2D position = IsometricProjection.gridToScreen(
                    grid.getX(),
                    grid.getY(),
                    direction,
                    getOriginX(),
                    getOriginY(),
                    zoom
            );

            cameraX += event.getX() - position.getX();
            cameraY += event.getY() - position.getY();

            render();

            event.consume();
        });

        javafx.application.Platform.runLater(() -> {
            canvas.requestFocus();
            render();
        });

        return root;
    }

    private double getOriginX() {

        return canvas.getWidth() / 2 + cameraX;
    }

    private double getOriginY() {

        return canvas.getHeight() / 2

                - (IsometricProjection.MAP_SIZE - 1)
                * IsometricProjection.TILE_HEIGHT / 2
                * zoom

                + cameraY;
    }

    private void render() {

        GraphicsContext gc = canvas.getGraphicsContext2D();

        gc.setFill(Color.web("#171C23"));

        gc.fillRect(
                0, 0,
                canvas.getWidth(),
                canvas.getHeight()
        );

        double halfWidth = 32 * zoom;
        double halfHeight = 16 * zoom;

        for (int y = 0; y < 64; y++) {

            for (int x = 0; x < 64; x++) {

                Point2D position =
                        IsometricProjection.gridToScreen(
                                x,
                                y,
                                direction,
                                getOriginX(),
                                getOriginY(),
                                zoom
                        );

                double sx = position.getX();
                double sy = position.getY();

                double[] px = {
                        sx, sx + halfWidth,
                        sx, sx - halfWidth
                };

                double[] py = {
                        sy - halfHeight, sy,
                        sy + halfHeight, sy
                };

                if (x == selectedX && y == selectedY) {

                    gc.setFill(Color.web("#D9B45C"));

                } else if ((x + y) % 2 == 0) {

                    gc.setFill(Color.web("#789754"));

                } else {

                    gc.setFill(Color.web("#708D4E"));
                }

                gc.fillPolygon(px, py, 4);

                gc.setStroke(Color.web("#526C3C"));
                gc.setLineWidth(0.5);

                gc.strokePolygon(px, py, 4);
            }
        }

        information.setText(

                "Frontend Preview"
                        + " | Map: 64 x 64"
                        + " | Rotation: " + direction * 90 + "°"
                        + " | Zoom: " + (int) (zoom * 100) + "%"
                        + " | Selected: "
                        + selectedX + ", " + selectedY
                        + " | Q/E: Rotate | WASD: Move"
        );
    }
}