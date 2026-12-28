package com.twinfront.frontend.rendering;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.twinfront.frontend.rendering.AnimationDirector.Clip.*;

class AnimationTimelineTest {
    private static final long T=1_000_000_000L;
    private static LiveSnapshot.Entity unit(int x,int y,String state,String target){
        return new LiveSnapshot.Entity("w","p1",new PreviewMap.MapObject("worker",x,y,1,1,1,0,"units","ottoman",60),
                60,state,"SOUTH",0,0,true,List.of(),target,0,0,0);
    }
    private static LiveSnapshot snapshot(long tick,LiveSnapshot.Entity... entities){
        return new LiveSnapshot(tick,1,1,0,Map.of(),List.of(entities),"IN_GAME","ottoman");
    }
    @Test void allEightFramesHaveExactTimeBoundaries(){
        for(int i=0;i<8;i++){
            assertEquals(i,AnimationDirector.frame((i+0.5)/8.0));
            assertEquals(i,AnimationAtlas.index(WALK,i));assertEquals(i+8,AnimationAtlas.index(ATTACK,i));
            assertEquals(i+8,AnimationAtlas.index(WORK,i));
        }
        assertEquals(7,AnimationDirector.frame(1));
        assertEquals(0,AnimationDirector.frame(AnimationDirector.loop(1)));
        assertEquals(768,AnimationAtlas.x(15));assertEquals(768,AnimationAtlas.y(15));
    }
    @Test void movementUsesDistanceAndDuplicateRepaintDoesNotAdvance(){
        var motion=new SnapshotMotion(x->2);var d=new AnimationDirector();
        var a=unit(5,5,"MOVING","");var b=unit(6,5,"MOVING","");
        d.accept(snapshot(1,a),T);motion.accept(snapshot(1,a),T);
        long start=T+100_000_000L;
        d.accept(snapshot(2,b),start);motion.accept(snapshot(2,b),start);
        assertEquals(0,d.visual(b,motion,start).frame());
        var v=d.visual(b,motion,start+300_000_000L);
        assertEquals(WALK,v.clip());assertEquals(4,v.frame());
        assertEquals(v,d.visual(b,motion,start+300_000_000L));
        assertEquals(IDLE,d.visual(b,motion,start+500_000_000L).clip());
    }
    @Test void consecutiveKnownTileTurnKeepsGaitFromActualTravel(){
        var motion=new SnapshotMotion(x->2);var d=new AnimationDirector();
        var a=unit(5,5,"MOVING","");var b=unit(6,5,"MOVING","");var c=unit(6,6,"MOVING","");
        d.accept(snapshot(1,a),T);motion.accept(snapshot(1,a),T);
        long start=T+100_000_000L;
        d.accept(snapshot(2,b),start);motion.accept(snapshot(2,b),start);
        d.visual(b,motion,start);
        long next=start+450_000_000L;
        var prior=d.visual(b,motion,next);
        d.accept(snapshot(3,c),next);motion.accept(snapshot(3,c),next);
        var after=d.visual(c,motion,next);
        assertEquals(prior.frame(),after.frame());
        assertEquals("EAST",after.facing());
        var turning=d.visual(c,motion,start+530_000_000L);
        assertEquals("SOUTH",turning.facing());assertEquals(WALK,turning.clip());
    }
    @Test void workerCyclesAllEightThenStopsWhenAuthoritativeStateStops(){
        var d=new AnimationDirector();
        var worker=unit(5,5,"GATHERING","n");
        var node=new LiveSnapshot.Entity("n","",new PreviewMap.MapObject("wood",6,5,0,1,1,500,"resources","",0),0);
        d.accept(snapshot(1,worker,node),T);
        for(int i=0;i<8;i++){
            var v=d.visual(worker,null,T+i*(AnimationDirector.WORK_CYCLE_NS/8));
            assertEquals(WORK,v.clip());assertEquals(i,v.frame());
        }
        assertEquals(0,d.visual(worker,null,T+AnimationDirector.WORK_CYCLE_NS).frame());
        var idle=unit(5,5,"IDLE","");
        d.accept(snapshot(2,idle,node),T+AnimationDirector.WORK_CYCLE_NS);
        assertEquals(IDLE,d.visual(idle,null,T+AnimationDirector.WORK_CYCLE_NS).clip());
    }
    @Test void shortSnapshotGapHoldsPoseWithoutWalkingInPlace(){
        var motion=new SnapshotMotion(x->2);var d=new AnimationDirector();
        var a=unit(5,5,"MOVING","");var b=unit(6,5,"MOVING","");
        d.accept(snapshot(1,a),T);motion.accept(snapshot(1,a),T);
        long start=T+100_000_000L;d.accept(snapshot(2,b),start);motion.accept(snapshot(2,b),start);
        d.visual(b,motion,start);
        var last=d.visual(b,motion,start+490_000_000L);
        var held=d.visual(b,motion,start+520_000_000L);
        assertEquals(WALK,held.clip());assertEquals(last.frame(),held.frame());
        assertEquals(last.actionProgress(),held.actionProgress());
        assertEquals(IDLE,d.visual(b,motion,start+650_000_000L).clip());
    }
    @Test void attackClipsAreSlowerAndRespectAuthoritativeCooldown(){
        assertEquals(850_000_000L,AnimationDirector.attackDurationNanos("swordsman",20));
        assertEquals(1_200_000_000L,AnimationDirector.attackDurationNanos("archer",30));
        assertEquals(1_200_000_000L,AnimationDirector.attackDurationNanos("horseArcher",30));
        assertEquals(2_400_000_000L,AnimationDirector.attackDurationNanos("artillery",80));
        assertEquals(850_000_000L,AnimationDirector.attackDurationNanos("sultan",20));
        assertEquals(850_000_000L,AnimationDirector.attackDurationNanos("emperor",20));
        assertEquals(250_000_000L,AnimationDirector.attackDurationNanos("artillery",5));
        assertEquals(960_000_000L,AnimationDirector.WORK_CYCLE_NS);
    }
    @Test void pursuingAttackKeepsWalkingPoseAcrossSmallSnapshotGap(){
        var d=new AnimationDirector();var motion=new SnapshotMotion(x->2);
        var a=new LiveSnapshot.Entity("u","p1",new PreviewMap.MapObject("swordsman",5,5,1,1,1,0,"units","ottoman",100),
                100,"ATTACKING","EAST",0,0,true,List.of(),"target",1,20,0);
        var b=new LiveSnapshot.Entity("u","p1",new PreviewMap.MapObject("swordsman",6,5,1,1,1,0,"units","ottoman",100),
                100,"ATTACKING","EAST",0,0,true,List.of(),"target",1,20,0);
        var target=new LiveSnapshot.Entity("target","p2",new PreviewMap.MapObject("swordsman",10,5,2,1,1,0,"units","byzantine",100),100);
        d.accept(snapshot(1,a,target),T);motion.accept(snapshot(1,a,target),T);
        long start=T+100_000_000L;
        d.accept(snapshot(3,b,target),start);motion.accept(snapshot(3,b,target),start);
        d.visual(b,motion,start);
        var moving=d.visual(b,motion,start+490_000_000L);
        var held=d.visual(b,motion,start+520_000_000L);
        assertEquals(WALK,held.clip());assertEquals(moving.frame(),held.frame());
        assertEquals(IDLE,d.visual(b,motion,start+650_000_000L).clip());
    }
    public static void main(String[] args){
        var t=new AnimationTimelineTest();
        t.allEightFramesHaveExactTimeBoundaries();t.movementUsesDistanceAndDuplicateRepaintDoesNotAdvance();
        t.consecutiveKnownTileTurnKeepsGaitFromActualTravel();t.workerCyclesAllEightThenStopsWhenAuthoritativeStateStops();t.shortSnapshotGapHoldsPoseWithoutWalkingInPlace();
        t.attackClipsAreSlowerAndRespectAuthoritativeCooldown();t.pursuingAttackKeepsWalkingPoseAcrossSmallSnapshotGap();
        System.out.println("7/7 eight-frame timeline tests PASS");
    }
}
