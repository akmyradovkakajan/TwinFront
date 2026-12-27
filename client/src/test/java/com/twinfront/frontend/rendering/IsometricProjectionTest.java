package com.twinfront.frontend.rendering;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class IsometricProjectionTest {
    @Test void fourDirectionsAndZoomRoundTrip() {
        double[] positions={0,16,79.5,141,159};
        for (int d=0;d<4;d++) for(double zoom:new double[]{0.5,1,2})
            for(double x:positions) for(double y:positions) {
                var screen=IsometricProjection.gridToScreen(x,y,d,400,200,zoom);
                var grid=IsometricProjection.screenToGrid(screen.getX(),screen.getY(),d,400,200,zoom);
                assertEquals(x,grid.getX(),1e-8);
                assertEquals(y,grid.getY(),1e-8);
            }
    }
    @Test void cameraFocusAndZoomAnchor() {
        Camera camera = new Camera();
        camera.focusOn(100,101);
        for(int d=0;d<4;d++) {
            var p = camera.screenToGrid(600,350,1200,700);
            assertEquals(100,p.getX(),1e-8);
            assertEquals(101,p.getY(),1e-8);
            camera.rotate(1);
        }
        var before=camera.screenToGrid(700,400,1200,700);
        camera.zoomAt(0.25,700,400,1200,700);
        var after=camera.screenToGrid(700,400,1200,700);
        assertEquals(before.getX(),after.getX(),1e-8);
        assertEquals(before.getY(),after.getY(),1e-8);
    }
}
