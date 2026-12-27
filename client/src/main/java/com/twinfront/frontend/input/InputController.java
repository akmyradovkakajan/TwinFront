
package com.twinfront.frontend.input;

import com.twinfront.frontend.rendering.Camera;
import com.twinfront.frontend.rendering.IsometricProjection;

import javafx.geometry.Point2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.input.MouseButton;

public final class InputController {

    private final Canvas canvas;
    private final Camera camera;
    private final Runnable renderCallback;

    private int selectedX = -1;
    private int selectedY = -1;

    public InputController(
            Canvas canvas,
            Camera camera,
            Runnable renderCallback) {

        this.canvas = canvas;
        this.camera = camera;
        this.renderCallback = renderCallback;
    }

    public void install() {

        canvas.setFocusTraversable(true);

        canvas.setOnMouseClicked(event -> {

            canvas.requestFocus();

            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }

            Point2D grid = camera.screenToGrid(
                    event.getX(),
                    event.getY(),
                    canvas.getWidth(),
                    canvas.getHeight()
            );

            selectedX =
                    (int) Math.floor(grid.getX() + 0.5);

            selectedY =
                    (int) Math.floor(grid.getY() + 0.5);

            int size = IsometricProjection.MAP_SIZE;

            if (selectedX < 0 || selectedX >= size
                    || selectedY < 0 || selectedY >= size) {

                selectedX = -1;
                selectedY = -1;
            }

            renderCallback.run();
        });

        canvas.setOnKeyPressed(event -> {

            double width = canvas.getWidth();
            double height = canvas.getHeight();

            switch (event.getCode()) {

                case Q -> camera.rotate(-1);

                case E -> camera.rotate(1);

                case W, UP ->
                        camera.move(0, -30, width, height);

                case S, DOWN ->
                        camera.move(0, 30, width, height);

                case A, LEFT ->
                        camera.move(-30, 0, width, height);

                case D, RIGHT ->
                        camera.move(30, 0, width, height);

                case R -> camera.reset();

                case ESCAPE -> {
                    selectedX = -1;
                    selectedY = -1;
                }

                default -> {
                    return;
                }
            }

            event.consume();

            renderCallback.run();
        });

        canvas.setOnScroll(event -> {

            if (event.getDeltaY() == 0) {
                return;
            }

            double step = event.getDeltaY() > 0
                    ? 0.25 : -0.25;

            camera.zoomAt(
                    step,
                    event.getX(),
                    event.getY(),
                    canvas.getWidth(),
                    canvas.getHeight()
            );

            renderCallback.run();

            event.consume();
        });
    }

    public int getSelectedX() {
        return selectedX;
    }

    public int getSelectedY() {
        return selectedY;
    }
}
