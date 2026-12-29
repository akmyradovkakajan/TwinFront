package com.twinfront.frontend.ui;

import com.twinfront.frontend.rendering.AnimationDirector;
import com.twinfront.frontend.rendering.LiveSnapshot;
import com.twinfront.frontend.rendering.PreviewMap;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class MatchEndCinematicTest {
    private static final long T=10_000_000_000L;
    private static AnimationDirector.Ghost ghost(String id,String owner,String type,double progress){
        var e=new LiveSnapshot.Entity(id,owner,new PreviewMap.MapObject(type,20,30,2,3,3,0,"buildings","byzantine",10),400);
        return new AnimationDirector.Ghost(e,20,30,progress,"SOUTH");
    }
    @Test void keepDeathFocusesLosingFortressAndWaitsBeforeOverlay(){
        var c=new MatchEndCinematic();
        assertTrue(c.begin("KEEP_DESTROYED","p1","p1",T));assertTrue(c.pending());
        var target=ghost("enemy","p2","keep",0);
        var step=c.advance(T,List.of(ghost("own","p1","keep",0),target));
        assertEquals(target,step.focus());assertFalse(step.showResult());
        long end=T+AnimationDirector.BUILDING_COLLAPSE_NS+MatchEndCinematic.DUST_HOLD_NS;
        assertFalse(c.advance(end-1,List.of()).showResult());
        assertTrue(c.advance(end,List.of()).showResult());assertFalse(c.pending());
        assertFalse(c.advance(end+1,List.of()).showResult());
    }
    @Test void gameOverBeforeFinalSnapshotWaitsForActualGhost(){
        var c=new MatchEndCinematic();c.begin("KEEP_DESTROYED","p1","p2",T);
        assertFalse(c.advance(T,List.of()).showResult());
        var target=ghost("own","p2","keep",0);
        assertEquals(target,c.advance(T+300_000_000L,List.of(target)).focus());
        assertFalse(c.advance(T+1_000_000_000L,List.of()).showResult());
    }
    @Test void noGhostFallsBackToResultWithoutFabricatingKeep(){
        var c=new MatchEndCinematic();c.begin("KEEP_DESTROYED","p1","p2",T);
        assertFalse(c.advance(T,List.of(ghost("other","p2","barracks",0))).showResult());
        assertTrue(c.advance(T+MatchEndCinematic.SNAPSHOT_WAIT_NS,List.of()).showResult());
    }
    @Test void drawPrefersOwnDestroyedKeep(){
        var c=new MatchEndCinematic();c.begin("DRAW_BOTH_KEEP",null,"p2",T);
        var own=ghost("b","p2","keep",0);
        assertEquals(own,c.advance(T,List.of(ghost("a","p1","keep",0),own)).focus());
    }
    @Test void nonDestructionResultRemainsImmediateAndClearCancelsPending(){
        var c=new MatchEndCinematic();
        assertFalse(c.begin("SURRENDER","p1","p1",T));assertFalse(c.pending());
        assertFalse(c.begin("DRAW_TIME_LIMIT",null,"p1",T));
        assertTrue(c.begin("KEEP_DESTROYED","p1","p1",T));
        assertFalse(c.begin("KEEP_DESTROYED","p1","p1",T+1));
        c.clear();assertFalse(c.pending());
    }
}
