package com.twinfront.frontend.rendering;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

/** Headless rendering-model regression checks. */
public class VisualPolishTest {
    @Test void regionsCoverOfficialMapExactly() {
        var map=PreviewMap.load();
        var regions=TerrainRegions.of(map);
        int[][] coverage=new int[map.width()][map.height()];
        for(var r:regions) for(int x=r.x();x<r.x()+r.width();x++)
            for(int y=r.y();y<r.y()+r.height();y++){
                assertEquals(map.getTerrain(x,y),r.type());
                coverage[x][y]++;
            }
        for(int[] row:coverage) for(int n:row) assertEquals(1,n);
        assertTrue(regions.size()<500,"terrain rectangle batching");
        System.out.println("PASS all "+map.width()*map.height()+" cells covered exactly; "+regions.size()+" regions");
    }

    private static LiveSnapshot.Entity unit(int x,int y){
        return new LiveSnapshot.Entity("42","player",new PreviewMap.MapObject("worker",x,y,1,1,1,0,"units","ottoman",60),60);
    }
    private static LiveSnapshot frame(long tick,LiveSnapshot.Entity... entities){
        return new LiveSnapshot(tick,1,1,0,Map.of(),List.of(entities),"IN_GAME");
    }
    @Test void interpolatesOnlyBetweenAuthoritativePositions(){
        var m=new SnapshotMotion(type->2.0);
        m.accept(frame(0,unit(10,20)),0);
        m.accept(frame(2,unit(11,20)),100_000_000);
        assertEquals(10,m.position(unit(11,20),100_000_000).x());
        assertEquals(10.5,m.position(unit(11,20),350_000_000).x());
        assertEquals(11,m.position(unit(11,20),600_000_000).x());
        assertEquals(11,m.position(unit(11,20),999_000_000).x());
        assertEquals(20,m.position(unit(11,20),350_000_000).y());
        assertFalse(m.active(600_000_000));
        System.out.println("PASS adjacent unit motion without extrapolation");
    }
    @Test void stationaryAndStaleFramesDoNotResetTrack(){
        var m=new SnapshotMotion(type->2.0);
        m.accept(frame(0,unit(10,20)),0);
        m.accept(frame(2,unit(11,20)),100_000_000);
        m.accept(frame(4,unit(11,20)),150_000_000);
        m.accept(frame(2,unit(1,1)),160_000_000);
        assertEquals(10.75,m.position(unit(11,20),475_000_000).x());
        assertEquals(11,m.position(unit(11,20),600_000_000).x());
        System.out.println("PASS unchanged and older frames");
    }
    @Test void noSmoothingThroughUnknownPath(){
        var m=new SnapshotMotion(type->2.0);
        m.accept(frame(0,unit(10,20)),0);
        m.accept(frame(10,unit(12,21)),500_000_000);
        assertEquals(new SnapshotMotion.Position(12,21),m.position(unit(12,21),500_000_000));
        assertFalse(m.active(500_000_000));
        System.out.println("PASS no invented route on missed snapshots");
    }
    @Test void removedEntityDoesNotRetainMotion(){
        var m=new SnapshotMotion(type->2.0);
        m.accept(frame(0,unit(10,20)),0);
        m.accept(frame(2,unit(11,20)),100_000_000);
        m.accept(frame(4),150_000_000);
        assertFalse(m.active(150_000_000));
        m.accept(frame(6,unit(20,20)),200_000_000);
        assertEquals(20,m.position(unit(20,20),200_000_000).x());
        System.out.println("PASS removed and newly appearing units");
    }
    public static void main(String[] args){
        var t=new VisualPolishTest();
        t.regionsCoverOfficialMapExactly();
        t.interpolatesOnlyBetweenAuthoritativePositions();
        t.stationaryAndStaleFramesDoNotResetTrack();
        t.noSmoothingThroughUnknownPath();
        t.removedEntityDoesNotRetainMotion();
        System.out.println("5/5 PASS");
    }
}
