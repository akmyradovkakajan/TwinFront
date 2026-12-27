
package com.twinfront.frontend.rendering;

import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

public final class TerrainRenderer {
    private final AssetManager assets;
    public TerrainRenderer(AssetManager assets) { this.assets = assets; }

    public void render(
            GraphicsContext gc,
            Camera camera,
            PreviewMap map,
            double width,
            double height,
            int selectedX,
            int selectedY) {

        double zoom = camera.getZoom();

        double halfWidth =
                IsometricProjection.TILE_WIDTH / 2 * zoom;

        double halfHeight =
                IsometricProjection.TILE_HEIGHT / 2 * zoom;

        Point2D origin = camera.getOrigin(width, height);

        double[] px = new double[4];
        double[] py = new double[4];

        int size = IsometricProjection.MAP_SIZE;

        for (int y = 0; y < size; y++) {

            for (int x = 0; x < size; x++) {

                Point2D screen =
                        IsometricProjection.gridToScreen(
                                x, y,
                                camera.getDirection(),
                                origin.getX(),
                                origin.getY(),
                                zoom
                        );

                double sx = screen.getX();
                double sy = screen.getY();

                if (sx + halfWidth < 0
                        || sx - halfWidth > width
                        || sy + halfHeight < 0
                        || sy - halfHeight > height) {

                    continue;
                }

                px[0] = sx;
                px[1] = sx + halfWidth;
                px[2] = sx;
                px[3] = sx - halfWidth;

                py[0] = sy - halfHeight;
                py[1] = sy;
                py[2] = sy + halfHeight;
                py[3] = sy;

                String terrain = map.getTerrain(x, y);

                gc.setFill(getTerrainColor(terrain, x, y));
                gc.fillPolygon(px, py, 4);

                gc.setStroke(Color.web("#263823", 0.25));
                gc.setLineWidth(0.5);

                gc.strokePolygon(px, py, 4);

                if (x == selectedX && y == selectedY) {

                    gc.setFill(Color.web("#FFD45B", 0.35));
                    gc.fillPolygon(px, py, 4);

                    gc.setStroke(Color.web("#FFD45B"));
                    gc.setLineWidth(2);

                    gc.strokePolygon(px, py, 4);
                }
            }
        }
    }

    private Color getTerrainColor(
            String terrain, int x, int y) {

        boolean light = (x + y) % 2 == 0;

        return switch (terrain) {

            case "forest" -> Color.web(
                    light ? "#42633B" : "#395732"
            );

            case "rock" -> Color.web(
                    light ? "#85877D" : "#77796F"
            );

            case "water" -> Color.web(
                    light ? "#467FAD" : "#3D739D"
            );

            case "bridge" -> Color.web(
                    light ? "#B88D59" : "#A87C4B"
            );

            case "farm" -> Color.web(
                    light ? "#C9B76A" : "#B7A65A"
            );

            default -> Color.web(
                    light ? "#789754" : "#708D4E"
            );
        };
    }
}
