package com.twinfront.frontend.rendering;

import javafx.geometry.Point2D;

public final class IsometricProjection {

    public static final int MAP_SIZE = 160;
    public static final double TILE_WIDTH = 64;
    public static final double TILE_HEIGHT = 32;

    private IsometricProjection() {
    }

    public static Point2D rotate(double x, double y, int direction) {

        double max = MAP_SIZE - 1;

        return switch (Math.floorMod(direction, 4)) {
            case 0 -> new Point2D(x, y);
            case 1 -> new Point2D(max - y, x);
            case 2 -> new Point2D(max - x, max - y);
            case 3 -> new Point2D(y, max - x);
            default -> throw new IllegalStateException();
        };
    }

    public static Point2D gridToScreen(
            double x,
            double y,
            int direction,
            double originX,
            double originY,
            double zoom) {

        Point2D rotated = rotate(x, y, direction);

        double u = rotated.getX();
        double v = rotated.getY();

        return new Point2D(
                originX + (u - v) * TILE_WIDTH / 2 * zoom,
                originY + (u + v) * TILE_HEIGHT / 2 * zoom
        );
    }

    public static Point2D screenToGrid(
            double screenX,
            double screenY,
            int direction,
            double originX,
            double originY,
            double zoom) {

        double a = (screenX - originX)
                / (TILE_WIDTH / 2 * zoom);

        double b = (screenY - originY)
                / (TILE_HEIGHT / 2 * zoom);

        double u = (a + b) / 2;
        double v = (b - a) / 2;

        return rotate(u, v, -direction);
    }
}