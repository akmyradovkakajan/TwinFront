package com.twinfront.frontend.rendering;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MinimapGeometryTest {
    @Test void fitsSquareInsideWidePanelAndCentersTiles(){
        var g=MinimapGeometry.fit(220,160,160,160);
        assertEquals(30,g.left(),1e-9);assertEquals(0,g.top(),1e-9);
        assertEquals(new MinimapGeometry.Point(30.5,.5),g.pixel(0,0));
        assertEquals(new MinimapGeometry.Point(189.5,159.5),g.pixel(159,159));
        assertFalse(g.contains(20,30));assertTrue(g.contains(30,30));
    }
    @Test void roundTripsRectangularMapAndClampsDragAtEdges(){
        var g=MinimapGeometry.fit(180,200,120,80);
        var p=g.pixel(40.25,13.75);var world=g.world(p.x(),p.y());
        assertEquals(40.25,world.x(),1e-9);assertEquals(13.75,world.y(),1e-9);
        assertEquals(new MinimapGeometry.Point(0,0),g.world(-100,-100));
        assertEquals(new MinimapGeometry.Point(119,79),g.world(1000,1000));
    }
    @Test void sameFactionIsStillDistinguishedByPlayerSlot(){
        var a=new PreviewMap.MapObject("worker",1,2,1,1,1,0,"units","ottoman",60);
        var b=new PreviewMap.MapObject("worker",1,2,2,1,1,0,"units","ottoman",60);
        assertEquals(MinimapGeometry.Marker.FRIENDLY,MinimapGeometry.marker(a,1));
        assertEquals(MinimapGeometry.Marker.OPPONENT,MinimapGeometry.marker(b,1));
        assertEquals(MinimapGeometry.Marker.FRIENDLY,MinimapGeometry.marker(b,2));
    }
    @Test void depletedResourcesAndDeadEntitiesAreNotDisplayed(){
        var node=new PreviewMap.MapObject("wood",0,0,0,1,1,50,"resources","",0);
        var empty=new PreviewMap.MapObject("wood",0,0,0,1,1,0,"resources","",0);
        var corpse=new PreviewMap.MapObject("worker",0,0,1,1,1,0,"units","ottoman",0);
        assertEquals(MinimapGeometry.Marker.RESOURCE,MinimapGeometry.marker(node,1));
        assertEquals(MinimapGeometry.Marker.HIDDEN,MinimapGeometry.marker(empty,1));
        assertEquals(MinimapGeometry.Marker.HIDDEN,MinimapGeometry.marker(corpse,1));
        assertNotEquals(MinimapGeometry.terrainArgb("water"),MinimapGeometry.terrainArgb("bridge"));
    }
}
