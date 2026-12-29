package com.twinfront.frontend.rendering;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.twinfront.frontend.rendering.AnimationDirector.SoundKind.*;

class Stage11DFixDestructionTest {
    private static final long T=10_000_000_000L;
    static LiveSnapshot.Entity building(String id,String type,String owner,int slot,int hp){
        return new LiveSnapshot.Entity(id,owner,new PreviewMap.MapObject(type,20,30,slot,3,3,0,"buildings",slot==1?"ottoman":"byzantine",hp),
                400,"IDLE","SOUTH",0,0,true,List.of(),"");
    }
    static LiveSnapshot.Entity unit(String id,String type,String owner,int slot,int cooldown,String target){
        return new LiveSnapshot.Entity(id,owner,new PreviewMap.MapObject(type,20,28,slot,1,1,0,"units","ottoman",100),
                100,"ATTACKING","SOUTH",0,0,true,List.of(),target,8,"artillery".equals(type)?80:20,cooldown);
    }
    static LiveSnapshot snap(long tick,String state,LiveSnapshot.Entity... entities){
        return new LiveSnapshot(tick,1,1,0,Map.of(),List.of(entities),state,"ottoman");
    }
    @Test void fullSnapshotRemovalMakesBuildingGhostWithoutDiscreteEvent(){
        var d=new AnimationDirector();var b=building("b","barracks","p2",2,50);
        d.accept(snap(1,"IN_GAME",b),T);
        d.accept(snap(2,"IN_GAME"),T+20);
        var ghost=d.ghosts(T+20).getFirst();
        assertEquals(b,ghost.entity());assertEquals(0,ghost.progress());
        assertEquals(List.of(COLLAPSE),d.drainSounds(T+20));
        assertTrue(d.drainSounds(T+21).isEmpty());
        d.event("BUILDING_DESTROYED","b",null,T+30);
        assertEquals(1,d.ghosts(T+30).size());assertTrue(d.drainSounds(T+30).isEmpty());
    }
    @Test void eventBeforeSnapshotStartsCollapseOnceAtRemoval(){
        var d=new AnimationDirector();var b=building("keep","keep","p2",2,8);
        d.accept(snap(1,"IN_GAME",b),T);
        d.event("BUILDING_DESTROYED","keep",null,T+1);
        assertTrue(d.ghosts(T+1).isEmpty());assertTrue(d.drainSounds(T+1).isEmpty());
        d.accept(snap(2,"FINISHED"),T+20);
        assertEquals(0,d.ghosts(T+20).getFirst().progress());
        assertEquals(List.of(COLLAPSE),d.drainSounds(T+20));
        assertEquals(.5,d.ghosts(T+20+AnimationDirector.BUILDING_COLLAPSE_NS/2).getFirst().progress(),1e-9);
        assertTrue(d.ghosts(T+20+AnimationDirector.BUILDING_COLLAPSE_NS).isEmpty());
        d.active(T+20+AnimationDirector.BUILDING_COLLAPSE_NS+1);
        assertFalse(d.active(T+20+AnimationDirector.BUILDING_COLLAPSE_NS+1));
    }
    @Test void restorationAndFirstSnapshotNeverInventDestruction(){
        var d=new AnimationDirector();var b=building("b","keep","p2",2,80);
        d.accept(snap(1,"IN_GAME",b),T);d.clear();
        d.accept(snap(2,"FINISHED"),T+1);
        assertTrue(d.ghosts(T+1).isEmpty());assertTrue(d.drainSounds(T+1).isEmpty());
    }
    @Test void staleSnapshotAndHpLossDoNotCollapseLivingBuilding(){
        var d=new AnimationDirector();var b=building("b","keep","p2",2,80);
        d.accept(snap(2,"IN_GAME",b),T);
        d.accept(snap(1,"IN_GAME"),T+1);
        d.accept(snap(3,"IN_GAME",building("b","keep","p2",2,20)),T+2);
        assertTrue(d.ghosts(T+3).isEmpty());assertTrue(d.drainSounds(T+3).isEmpty());
    }
    @Test void newCombatAudioFiresAtVisibleReleaseExactlyOnce(){
        var d=new AnimationDirector();var b=building("b","keep","p2",2,400);
        d.accept(snap(1,"IN_GAME",b,unit("u","artillery","p1",1,0,"b")),T);
        d.accept(snap(2,"IN_GAME",b,unit("u","artillery","p1",1,80,"b")),T+100);
        long release=T+100+1_200_000_000L;
        assertTrue(d.drainSounds(release-1).isEmpty());assertTrue(d.muzzles(release-1).isEmpty());
        assertEquals(List.of(CANNON),d.drainSounds(release));assertEquals(1,d.muzzles(release).size());
        assertTrue(d.drainSounds(release+1).isEmpty());
    }
    @Test void twoAttackTypesReleaseSeparatelyAndStaleCuesDontPlay(){
        var d=new AnimationDirector();var b=building("b","keep","p2",2,400);
        d.accept(snap(1,"IN_GAME",b,unit("a","artillery","p1",1,0,"b"),unit("s","swordsman","p1",1,0,"b")),T);
        d.accept(snap(2,"IN_GAME",b,unit("a","artillery","p1",1,80,"b"),unit("s","swordsman","p1",1,20,"b")),T+100);
        assertEquals(List.of(MELEE),d.drainSounds(T+100+AnimationDirector.ATTACK_NS/2));
        assertTrue(d.drainSounds(T+100+1_600_000_000L).isEmpty());
        d.clear();assertTrue(d.drainSounds(T+2_000_000_000L).isEmpty());
    }
    @Test void opponentCombatIsAudibleOnlyIfOwnPlayerParticipates(){
        var d=new AnimationDirector();var b=building("b","keep","p1",1,400);
        d.accept(snap(1,"IN_GAME",b,unit("a","artillery","p2",2,0,"b")),T);
        d.accept(snap(2,"IN_GAME",b,unit("a","artillery","p2",2,80,"b")),T+1);
        assertEquals(List.of(CANNON),d.drainSounds(T+1+1_200_000_000L));
    }
    @Test void originalTextureHasNineConnectedFragmentsAndSettles(){
        var intact=BuildingCollapse.fragments("keep",0,150,140);
        assertEquals(9,intact.size());assertEquals(1,intact.stream().mapToDouble(f->f.width()*f.height()).sum(),1e-9);
        assertTrue(intact.stream().allMatch(f->f.dx()==0&&f.dy()==0&&f.angle()==0&&f.scaleY()==1&&f.opacity()==1));
        var partial=BuildingCollapse.fragments("keep",.5,150,140);
        assertTrue(partial.stream().anyMatch(f->f.dy()>40));
        assertTrue(partial.stream().anyMatch(f->Math.abs(f.angle())>3));
        assertTrue(BuildingCollapse.fragments("keep",1,150,140).stream().allMatch(f->f.opacity()==0));
    }
    @Test void collapseDustAndStonesVisibleAndBounded(){
        var effects=CombatParticles.collapse("keep",true,.5,60);
        assertTrue(effects.stream().filter(f->f.kind()==CombatParticles.Kind.DEBRIS).count()>=10);
        assertTrue(effects.stream().anyMatch(f->f.kind()==CombatParticles.Kind.DUST&&f.width()>50&&f.opacity()>.55));
        assertTrue(effects.size()<=30);assertTrue(CombatParticles.collapse("keep",true,1,60).isEmpty());
    }
}
