
package com.twinfront.frontend.rendering;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

public final class GameRenderer {

    private final PreviewMap map = PreviewMap.load();

    private final AssetManager assets = new AssetManager();
    private final TerrainRenderer terrainRenderer = new TerrainRenderer(assets);

    private final EntityRenderer entityRenderer = new EntityRenderer(assets);

    public void render(
            Canvas canvas,
            Camera camera,
            int selectedX,
            int selectedY) {

        double width = canvas.getWidth();
        double height = canvas.getHeight();

        if (width <= 0 || height <= 0) {
            return;
        }

        GraphicsContext gc =
                canvas.getGraphicsContext2D();

        gc.setFill(Color.web("#171C23"));
        gc.fillRect(0, 0, width, height);

        terrainRenderer.render(
                gc,
                camera,
                map,
                width,
                height,
                selectedX,
                selectedY
        );

        entityRenderer.render(
                gc,
                camera,
                map,
                width,
                height
        );
    }

    public PreviewMap getMap() { return map; }

    public void focusBase(int slot, Camera camera) {

        map.getObjects().stream()
                .filter(object ->
                        "keep".equals(object.type())
                                && object.slot() == slot)
                .findFirst()
                .ifPresent(object -> camera.focusOn(
                        object.x() + (object.width() - 1) / 2.0,
                        object.y() + (object.height() - 1) / 2.0
                ));
    }
}
