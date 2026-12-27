
package com.twinfront.frontend.rendering;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;

public final class EntityRenderer {
    private final AssetManager assets;
    public EntityRenderer(AssetManager assets) { this.assets = assets; }

    private record DrawItem(
            PreviewMap.MapObject object,
            double x,
            double y,
            double depth
    ) {}

    public void render(
            GraphicsContext gc,
            Camera camera,
            PreviewMap map,
            double width,
            double height) {

        List<DrawItem> items = new ArrayList<>();

        Point2D origin = camera.getOrigin(width, height);

        double zoom = camera.getZoom();

        for (PreviewMap.MapObject object : map.getObjects()) {

            double centerX =
                    object.x() + (object.width() - 1) / 2.0;

            double centerY =
                    object.y() + (object.height() - 1) / 2.0;

            Point2D screen =
                    IsometricProjection.gridToScreen(
                            centerX, centerY,
                            camera.getDirection(),
                            origin.getX(),
                            origin.getY(),
                            zoom
                    );

            double depth = screen.getY()
                    + (object.width() + object.height())
                    * IsometricProjection.TILE_HEIGHT
                    * zoom / 4.0;

            items.add(new DrawItem(
                    object,
                    screen.getX(),
                    screen.getY(),
                    depth
            ));
        }

        items.sort(
                Comparator.comparingDouble(DrawItem::depth)
                        .thenComparingDouble(DrawItem::x)
        );

        for (DrawItem item : items) {

            double margin = 180 * zoom;

            if (item.x() < -margin
                    || item.x() > width + margin
                    || item.y() < -margin
                    || item.y() > height + margin) {

                continue;
            }

            gc.save();

            gc.translate(item.x(), item.y());
            gc.scale(zoom, zoom);

            drawObject(gc, item.object(), camera.getDirection());

            gc.restore();
        }
    }

    private void drawObject(
            GraphicsContext gc,
            PreviewMap.MapObject object, int direction) {

        String path = object.category() + "/" +
                (object.faction().isBlank() ? "" : object.faction() + "/") + object.type() + ".png";
        var sprite = assets.getDirectionalImage(path, direction);
        if (sprite != null) {
            double w = object.category().equals("buildings") ? (object.width() + object.height()) * 32.0 : 64.0;
            double h = w * sprite.getHeight() / sprite.getWidth();
            // Contract: static sprite anchor is bottom-center of the occupied footprint.
            double foot = object.category().equals("buildings") ?
                    (object.width() + object.height()) * 8.0 : 0;
            gc.drawImage(sprite, -w/2, foot-h, w, h);
        } else switch (object.type()) {

            case "tree", "wood" -> drawTree(gc);

            case "boulder", "stone" ->
                    drawRock(gc, Color.web("#9A9A92"));

            case "gold" ->
                    drawRock(gc, Color.web("#D9AE36"));

            case "iron" ->
                    drawRock(gc, Color.web("#64737E"));

            case "food" -> drawFood(gc);

            case "keep" -> drawKeep(gc, object.slot());

            case "worker" -> drawWorker(gc, object.slot());
            case "sultan", "emperor" -> {
                gc.save(); gc.scale(1.2, 1.2); drawWorker(gc, object.slot()); gc.restore();
                gc.setFill(Color.GOLD); gc.fillText(object.type().equals("sultan") ? "S" : "E", -4, -43);
            }

            default -> {
                gc.setFill(Color.ORANGE);
                gc.fillOval(-8, -16, 16, 16);
            }
        }

        if (object.slot() > 0) {
            gc.setStroke(slotColor(object.slot()));
            gc.setLineWidth(2);
            gc.strokeOval(-10, -4, 20, 8);
        }
        if (object.amount() > 0) {

            gc.setFill(Color.web("#172018", 0.85));
            gc.fillRoundRect(-23, 10, 46, 13, 4, 4);

            gc.setFill(Color.WHITE);
            gc.setFont(Font.font(9));

            gc.fillText(
                    object.type().toUpperCase(),
                    -19, 20
            );
        }
    }

    private void drawTree(GraphicsContext gc) {

        gc.setFill(Color.web("#152718", 0.3));
        gc.fillOval(-16, -4, 32, 12);

        gc.setFill(Color.web("#67472E"));
        gc.fillRect(-3, -27, 6, 29);

        gc.setFill(Color.web("#24492A"));
        gc.fillOval(-21, -48, 42, 35);

        gc.setFill(Color.web("#477640"));
        gc.fillOval(-18, -52, 29, 28);

        gc.setFill(Color.web("#60894A"));
        gc.fillOval(-10, -49, 18, 16);
    }

    private void drawRock(
            GraphicsContext gc, Color color) {

        gc.setFill(Color.web("#202020", 0.25));
        gc.fillOval(-18, -3, 36, 12);

        gc.setFill(color.darker());

        gc.fillPolygon(
                new double[]{-19, -10, 10, 19, 10, -8},
                new double[]{-5, -24, -29, -9, 5, 6},
                6
        );

        gc.setFill(color);

        gc.fillPolygon(
                new double[]{-19, -10, 10, 7, -4},
                new double[]{-5, -24, -29, -12, -2},
                5
        );
    }

    private void drawFood(GraphicsContext gc) {

        gc.setFill(Color.web("#896A36"));
        gc.fillOval(-17, -7, 34, 14);

        gc.setStroke(Color.web("#F0D36A"));
        gc.setLineWidth(2);

        for (int i = -12; i <= 12; i += 4) {

            gc.strokeLine(i, 0, i - 3, -15);
        }
    }

    private void drawKeep(
            GraphicsContext gc, int slot) {

        Color team = slotColor(slot);

        // 3 x 3 tile footprint.

        gc.setFill(Color.web("#C6BDA9", 0.7));

        gc.fillPolygon(
                new double[]{0, 96, 0, -96},
                new double[]{-48, 0, 48, 0},
                4
        );

        gc.setFill(Color.web("#8F887A"));
        gc.fillOval(-53, 3, 106, 29);

        gc.setFill(Color.web("#C8BDA5"));
        gc.fillRect(-38, -57, 76, 70);

        gc.setFill(Color.web("#8A8274"));

        gc.fillPolygon(
                new double[]{38, 52, 52, 38},
                new double[]{-57, -72, -3, 13},
                4
        );

        gc.setFill(Color.web("#DED3BA"));

        gc.fillPolygon(
                new double[]{-38, -24, 52, 38},
                new double[]{-57, -72, -72, -57},
                4
        );

        // Towers.

        drawTower(gc, -49, -12, team);
        drawTower(gc, 49, -12, team);

        // Main gate.

        gc.setFill(Color.web("#44392C"));
        gc.fillRoundRect(-12, -21, 24, 34, 12, 12);

        // Faction colour.

        gc.setFill(team);
        gc.fillRect(-8, -49, 16, 22);

        gc.setStroke(Color.web("#E4D2A4"));
        gc.strokeRect(-8, -49, 16, 22);
    }

    private void drawTower(
            GraphicsContext gc,
            double x,
            double y,
            Color team) {

        gc.setFill(Color.web("#AFA593"));
        gc.fillRect(x - 13, y - 54, 26, 64);

        gc.setStroke(Color.web("#817968"));
        gc.strokeRect(x - 13, y - 54, 26, 64);

        gc.setFill(team);

        gc.fillPolygon(
                new double[]{x - 17, x, x + 17},
                new double[]{y - 54, y - 76, y - 54},
                3
        );
    }

    private void drawWorker(
            GraphicsContext gc, int slot) {

        gc.setFill(Color.web("#152018", 0.35));
        gc.fillOval(-8, -3, 16, 8);

        gc.setStroke(Color.web("#3E3025"));
        gc.setLineWidth(3);

        gc.strokeLine(-3, -6, -4, 0);
        gc.strokeLine(3, -6, 4, 0);

        gc.setFill(slotColor(slot));
        gc.fillRoundRect(-6, -22, 12, 17, 4, 4);

        gc.setFill(Color.web("#DFC3A0"));
        gc.fillOval(-4, -29, 8, 8);

        gc.setFill(Color.web("#695848"));
        gc.fillOval(-5, -31, 10, 5);
    }

    private Color slotColor(int slot) {

        return slot == 1
                ? Color.web("#B94E3D")
                : Color.web("#456EAE");
    }
}
