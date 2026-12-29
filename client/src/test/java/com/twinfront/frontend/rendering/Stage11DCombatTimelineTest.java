package com.twinfront.frontend.rendering;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.twinfront.frontend.rendering.AnimationDirector.Clip.*;

class Stage11DCombatTimelineTest {
    private static final long T=1_000_000_000L;
    private static final long RELEASE=1_200_000_000L;
    private static LiveSnapshot.Entity unit(String id,String type,int x,int y,String state,String target,int cd,int hp){
        return new LiveSnapshot.Entity(id,"p1",new PreviewMap.MapObject(type,x,y,1,1,1,0,"units","ottoman",hp),
                100,state,"SOUTH",0,0,true,List.of(),target,5,"artillery".equals(type)?80:20,cd);
    }
    private static LiveSnapshot snap(long tick,LiveSnapshot.Entity... entities){
        return new LiveSnapshot(tick,1,1,0,Map.of(),List.of(entities),"IN_GAME","ottoman");
    }
    private static LiveSnapshot.Entity target(){return unit("v","swordsman",6,5,"IDLE","",0,100);}
    private static LiveSnapshot.Entity cannon(int cooldown){return unit("a","artillery",5,5,"ATTACKING","v",cooldown,100);}
    private static AnimationDirector fired(){
        var d=new AnimationDirector();
        d.accept(snap(1,cannon(0),target()),T-50_000_000L);
        d.accept(snap(2,cannon(80),target()),T);
        return d;
    }
    @Test void firstSnapshotAndHpOnlyDoNotInventShots(){
        var d=new AnimationDirector();d.accept(snap(1,cannon(80),target()),T);
        assertEquals(IDLE,d.visual(cannon(80),null,T).clip());
        d.accept(snap(2,cannon(79),unit("v","swordsman",6,5,"IDLE","",0,80)),T+50_000_000);
        assertTrue(d.projectiles(T+RELEASE).isEmpty()); assertTrue(d.impacts(T+RELEASE).isEmpty());
    }
    @Test void timelineHasReleaseFlightImpactAndNoDuplicateOnRepeatedTick(){
        var d=fired();d.accept(snap(2,cannon(80),target()),T+1);
        assertTrue(d.muzzles(T+RELEASE-1).isEmpty());assertTrue(d.projectiles(T+RELEASE-1).isEmpty());
        var muzzle=d.muzzles(T+RELEASE);assertEquals(1,muzzle.size());assertEquals(5,muzzle.getFirst().fromX());
        assertEquals(1,d.projectiles(T+RELEASE).size());assertTrue(d.impacts(T+RELEASE).isEmpty());
        long impact=T+RELEASE+380_000_000L;
        assertTrue(d.projectiles(impact).isEmpty());assertEquals(1,d.impacts(impact).size());
        assertEquals(AnimationDirector.ImpactKind.CANNON,d.impacts(impact).getFirst().kind());
        assertEquals(6,d.impacts(impact).getFirst().x());
        assertFalse(d.active(T+3_000_000_000L));
    }
    @Test void confirmedShotPersistsAfterShooterRemoval(){
        var d=fired();d.accept(snap(3,target()),T+50_000_000);
        assertEquals(1,d.projectiles(T+RELEASE+100_000_000).size());
        assertEquals(1,d.muzzles(T+RELEASE).size());
        assertEquals(1,d.impacts(T+RELEASE+390_000_000).size());
    }
    @Test void pendingDeathStartsOnActualRemovalAndKeepsLastPose(){
        var d=new AnimationDirector();var u=target();
        d.accept(snap(1,u),T);
        var last=d.presentation(u,null,T).current();
        d.event("UNIT_DIED","v",null,T+10);assertTrue(d.ghosts(T+500_000_000).isEmpty());
        long removed=T+600_000_000;
        d.accept(snap(2),removed);
        assertEquals(0,d.ghosts(removed).getFirst().progress());
        assertEquals(last,d.ghosts(removed).getFirst().lastPose());
        d.active(removed+AnimationDirector.DEATH_NS+1);
        d.event("UNIT_DIED","v",null,removed+AnimationDirector.DEATH_NS+2);
        assertTrue(d.ghosts(removed+AnimationDirector.DEATH_NS+3).isEmpty());
    }
    @Test void garrisonDoesNotCreateDeathSilhouette(){
        var d=new AnimationDirector();var u=unit("s","sultan",5,5,"IDLE","",0,100);
        d.accept(snap(1,u),T);d.presentation(u,null,T);
        d.accept(new LiveSnapshot(2,1,1,0,Map.of(),List.of(),"IN_GAME","ottoman",Map.of(),Set.of("s")),T+1);
        d.event("UNIT_DIED","s",null,T+2);
        assertTrue(d.ghosts(T+3).isEmpty());assertFalse(d.ambientActive());
    }
    @Test void reconnectClearDropsAllPresentationState(){
        var d=fired();d.clear();
        assertTrue(d.projectiles(T+RELEASE).isEmpty());assertTrue(d.muzzles(T+RELEASE).isEmpty());
        assertTrue(d.impacts(T+RELEASE+400_000_000).isEmpty());assertFalse(d.ambientActive());assertFalse(d.active(T+RELEASE));
    }
    @Test void livingIdleUnitsRequestAmbientRedrawNotActiveAttack(){
        var d=new AnimationDirector();var u=target();d.accept(snap(1,u),T);
        assertTrue(d.ambientActive());assertFalse(d.active(T));assertEquals(IDLE,d.presentation(u,null,T).current().clip());
        d.accept(new LiveSnapshot(2,1,1,0,Map.of(),List.of(u),"FINISHED","ottoman"),T+100);
        assertFalse(d.ambientActive());
    }
}
