package com.twinfront.frontend.rendering;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ContinuousMotionTest {
    private static final long MS=1_000_000L;
    private static LiveSnapshot.Entity unit(String type,int x,int y){
        return new LiveSnapshot.Entity("1","p",new PreviewMap.MapObject(type,x,y,1,1,1,0,"units","ottoman",60),60);
    }
    private static LiveSnapshot frame(long tick,LiveSnapshot.Entity e){
        return new LiveSnapshot(tick,1,1,0,Map.of(),List.of(e),"IN_GAME");
    }
    @Test void readsOfficialMoveSpeeds() {
        var map=PreviewMap.load();
        assertEquals(2.0,map.moveSpeed("worker"));
        assertEquals(3.0,map.moveSpeed("horseArcher"));
        assertEquals(1.0,map.moveSpeed("artillery"));
    }
    @Test void workerUsesFullStepTimeInsteadOfJumpThenPause(){
        var m=new SnapshotMotion(t->2);
        m.accept(frame(0,unit("worker",10,10)),0);
        for(int i=2;i<=10;i+=2)m.accept(frame(i,unit("worker",11,10)),(i/2)*100*MS);
        assertEquals(10.2,m.position(unit("worker",11,10),200*MS).x(),1e-8);
        assertEquals(10.8,m.position(unit("worker",11,10),500*MS).x(),1e-8);
        m.accept(frame(12,unit("worker",12,10)),600*MS);
        assertEquals(11,m.position(unit("worker",12,10),600*MS).x(),1e-8);
        assertEquals(11.5,m.position(unit("worker",12,10),850*MS).x(),1e-8);
        assertEquals(12,m.position(unit("worker",12,10),1100*MS).x(),1e-8);
    }
    @Test void horseHandlesEarlyStepAndTurnsWithoutCuttingCorner(){
        var m=new SnapshotMotion(t->3);
        m.accept(frame(0,unit("horseArcher",10,10)),0);
        m.accept(frame(2,unit("horseArcher",11,10)),100*MS);
        m.accept(frame(4,unit("horseArcher",11,10)),200*MS);
        m.accept(frame(6,unit("horseArcher",11,10)),300*MS);
        var end=unit("horseArcher",11,11);
        m.accept(frame(8,end),400*MS);
        assertEquals(10.9,m.position(end,400*MS).x(),1e-6);
        assertEquals(10,m.position(end,400*MS).y(),1e-8);
        assertEquals("EAST",m.facing(end,400*MS));
        assertEquals(11,m.position(end,500*MS).x(),1e-8);
        assertEquals(10.2,m.position(end,500*MS).y(),1e-6);
        assertEquals("SOUTH",m.facing(end,500*MS));
        assertEquals(11,m.position(end,800*MS).y());
        assertFalse(m.active(800*MS));
    }
    @Test void artilleryVisualTimingMatchesOneCellPerSecond(){
        var m=new SnapshotMotion(t->1);
        var end=unit("artillery",11,10);
        m.accept(frame(0,unit("artillery",10,10)),0);
        m.accept(frame(2,end),100*MS);
        assertEquals(10.5,m.position(end,600*MS).x(),1e-8);
        assertTrue(m.moving(end,1050*MS));
        assertEquals(11,m.position(end,1100*MS).x());
        assertFalse(m.moving(end,1100*MS));
    }
    @Test void burstCorrectionDoesNotQueueLargeBacklog(){
        var m=new SnapshotMotion(t->2);
        m.accept(frame(0,unit("worker",10,10)),0);
        m.accept(frame(2,unit("worker",11,10)),100*MS);
        var end=unit("worker",12,10);
        m.accept(frame(4,end),200*MS);
        assertEquals(12,m.position(end,200*MS).x());
        assertFalse(m.active(200*MS));
    }
    public static void main(String[] args){
        var t=new ContinuousMotionTest();
        t.readsOfficialMoveSpeeds();
        t.workerUsesFullStepTimeInsteadOfJumpThenPause();
        t.horseHandlesEarlyStepAndTurnsWithoutCuttingCorner();
        t.artilleryVisualTimingMatchesOneCellPerSecond();
        t.burstCorrectionDoesNotQueueLargeBacklog();
        System.out.println("5/5 continuous-motion tests PASS");
    }
}
