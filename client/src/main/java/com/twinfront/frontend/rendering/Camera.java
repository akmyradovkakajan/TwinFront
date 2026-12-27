
package com.twinfront.frontend.rendering;

import javafx.geometry.Point2D;

public final class Camera {

    private static final double MIN_ZOOM = 0.50;
    private static final double MAX_ZOOM = 2.00;

    private double centerX = (IsometricProjection.MAP_SIZE - 1) / 2.0;
    private double centerY = (IsometricProjection.MAP_SIZE - 1) / 2.0;

    private double zoom = 1.0;
    private int direction = 0;

    public Point2D getOrigin(double width, double height) {

        Point2D center = IsometricProjection.gridToScreen(
                centerX, centerY,
                direction, 0, 0, zoom
        );

        return new Point2D(
                width / 2 - center.getX(),
                height / 2 - center.getY()
        );
    }

    public Point2D screenToGrid(
            double x, double y,
            double width, double height) {

        Point2D origin = getOrigin(width, height);

        return IsometricProjection.screenToGrid(
                x, y, direction,
                origin.getX(), origin.getY(), zoom
        );
    }

    public void rotate(int step) {
        direction = Math.floorMod(direction + step, 4);
    }

    public void move(
            double dx, double dy,
            double width, double height) {

        Point2D target = screenToGrid(
                width / 2 + dx,
                height / 2 + dy,
                width, height
        );

        centerX = target.getX();
        centerY = target.getY();

        clampPosition();
    }

    public void zoomAt(
            double amount,
            double mouseX,
            double mouseY,
            double width,
            double height) {

        Point2D before = screenToGrid(
                mouseX, mouseY, width, height
        );

        zoom = Math.max(
                MIN_ZOOM,
                Math.min(MAX_ZOOM, zoom + amount)
        );

        Point2D after = screenToGrid(
                mouseX, mouseY, width, height
        );

        centerX += before.getX() - after.getX();
        centerY += before.getY() - after.getY();

        clampPosition();
    }

    private void clampPosition() {

        double max = IsometricProjection.MAP_SIZE - 1;

        centerX = Math.max(0, Math.min(max, centerX));
        centerY = Math.max(0, Math.min(max, centerY));
    }

    public void reset() {

        centerX = (IsometricProjection.MAP_SIZE - 1) / 2.0;
        centerY = (IsometricProjection.MAP_SIZE - 1) / 2.0;

        zoom = 1.0;
        direction = 0;
    }

    public double getZoom() {
        return zoom;
    }

    public int getDirection() {
        return direction;
    }

    public double getCenterX() {
        return centerX;
    }

    public double getCenterY() {
        return centerY;
    }
    public void focusOn(double x, double y) {

    centerX = x;
    centerY = y;

    clampPosition();
}
}
