package com.twinfront.frontend.rendering;

import com.twinfront.shared.protocol.Frames;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.twinfront.frontend.rendering.AnimationDirector.Clip.*;

class AnimationDirectorTest {
    private static final long T=1_000_000_000L;
    private static LiveSnapshot.Entity unit(String id,String type,int x,int y,String state,String target,int cooldown,int hp){
        return new LiveSnapshot.Entity(id,"p1",new PreviewMap.MapObject(type,x,y,1,1,1,0,"units","ottoman",hp),
                100,state,"SOUTH",0,0,true,List.of(),target,5,"artillery".equals(type)?80:20,cooldown);
    }
    private static LiveSnapshot.Entity node(int x,int y){
        return new LiveSnapshot.Entity("n","",new PreviewMap.MapObject("wood",x,y,0,1,1,500,"resources","",0),0);
    }
    private static LiveSnapshot.Entity building(int x,int y,boolean complete){
        return new LiveSnapshot.Entity("b","p1",new PreviewMap.MapObject("barracks",x,y,1,3,3,0,"buildings","ottoman",400),
                400,"IDLE","SOUTH",0,100,complete,List.of(),"");
    }
    private static LiveSnapshot snap(long tick,LiveSnapshot.Entity... entities){
        return new LiveSnapshot(tick,1,1,0,Map.of(),List.of(entities),"IN_GAME","ottoman");
    }
    @Test void workingOnlyWhenActuallyAdjacent(){
        var d=new AnimationDirector();
        var far=unit("w","worker",5,5,"GATHERING","n",0,100);
        d.accept(snap(1,far,node(8,5)),T);
        assertEquals(IDLE,d.visual(far,null,T).clip());
        var close=unit("w","worker",7,5,"GATHERING","n",0,100);
        d.accept(snap(2,close,node(8,5)),T+100_000_000L);
        assertEquals(WORK,d.visual(close,null,T+100_000_000L).clip());
        assertEquals("EAST",d.visual(close,null,T+100_000_000L).facing());
        assertTrue(d.active(T+100_000_000L));
        var idle=unit("w","worker",7,5,"IDLE","",0,100);
        d.accept(snap(3,idle,node(8,5)),T+200_000_000L);
        assertEquals(IDLE,d.visual(idle,null,T+200_000_000L).clip());
        assertFalse(d.active(T+200_000_000L));
    }
    @Test void workChecksFullBuildingFootprintAndCompletion(){
        var d=new AnimationDirector();var w=unit("w","worker",8,7,"BUILDING","b",0,100);
        d.accept(snap(1,w,building(5,5,false)),T);
        assertEquals(WORK,d.visual(w,null,T).clip());
        d.accept(snap(2,w,building(5,5,true)),T+100);
        assertEquals(IDLE,d.visual(w,null,T+100).clip());
    }
    @Test void walkingUsesActualInterpolatedMovementAndFacing(){
        var d=new AnimationDirector();var motion=new SnapshotMotion(x->4);
        var first=unit("u","swordsman",5,5,"MOVING","",0,100);
        var next=unit("u","swordsman",6,5,"IDLE","",0,100);
        d.accept(snap(1,first),T);motion.accept(snap(1,first),T);
        d.accept(snap(2,next),T+100_000_000L);motion.accept(snap(2,next),T+100_000_000L);
        assertEquals(WALK,d.visual(next,motion,T+101_000_000L).clip());
        assertEquals("EAST",d.visual(next,motion,T+101_000_000L).facing());
        assertNotEquals(d.visual(next,motion,T+101_000_000L).frame(),d.visual(next,motion,T+246_000_000L).frame());
        assertEquals(IDLE,d.visual(next,motion,T+400_000_000L).clip());
    }
    @Test void onlyServerConfirmedCooldownResetPlaysAttack(){
        var d=new AnimationDirector();var target=building(8,5,true);
        var u=unit("u","artillery",5,5,"ATTACKING","b",0,100);
        d.accept(snap(1,u,target),T);
        assertEquals(IDLE,d.visual(u,null,T).clip());
        var fired=unit("u","artillery",5,5,"ATTACKING","b",80,100);
        long shot=T+100_000_000L;
        d.accept(snap(2,fired,target),shot);
        assertEquals(ATTACK,d.visual(fired,null,shot).clip());
        assertEquals(0,d.visual(fired,null,shot).frame());
        assertEquals(4,d.visual(fired,null,shot+AnimationDirector.attackDurationNanos("artillery",80)/2).frame());
        assertTrue(d.projectiles(shot).isEmpty());
        assertEquals(1,d.projectiles(shot+AnimationDirector.attackDurationNanos("artillery",80)/2+200_000_000L).size());
        assertEquals("artillery",d.projectiles(shot+AnimationDirector.attackDurationNanos("artillery",80)/2+200_000_000L).getFirst().type());
        assertTrue(d.projectiles(shot+AnimationDirector.attackDurationNanos("artillery",80)/2+400_000_000L).isEmpty());
        // Reload continues after the projectile animation ends.
        assertEquals(ATTACK,d.visual(fired,null,shot+AnimationDirector.attackDurationNanos("artillery",80)/2+400_000_000L).clip());
        assertTrue(d.projectiles(shot+AnimationDirector.attackDurationNanos("artillery",80)+30_000_000L).isEmpty());
        var count=unit("u","artillery",5,5,"ATTACKING","b",79,100);
        d.accept(snap(3,count,target),shot+100_000_000L);
        assertEquals(IDLE,d.visual(count,null,shot+AnimationDirector.attackDurationNanos("artillery",80)+30_000_000L).clip());
    }
    @Test void onlyExplicitDeathEventCreatesNonSelectableGhost(){
        var d=new AnimationDirector();var u=unit("u","swordsman",5,5,"IDLE","",0,100);
        d.accept(snap(1,u),T);d.accept(snap(2),T+100);
        assertTrue(d.ghosts(T+100).isEmpty()); // disappearance could be garrison
        d.event("UNIT_DIED","u",null,T+200);
        assertEquals(1,d.ghosts(T+300).size());
        assertEquals("u",d.ghosts(T+300).getFirst().entity().id());
        assertFalse(d.active(T+AnimationDirector.DEATH_NS+300));
    }
    @Test void eventBeforeSnapshotWaitsForRemoval(){
        var d=new AnimationDirector();var b=building(5,5,true);
        d.accept(snap(1,b),T);
        d.event("BUILDING_DESTROYED","b",null,T+10);
        assertTrue(d.ghosts(T+20).isEmpty());
        d.accept(snap(2),T+30);
        assertEquals(1,d.ghosts(T+40).size());
    }
    @Test void hpLossIsVisualOnlyAndDoesNotInventAttack(){
        var d=new AnimationDirector();var u=unit("u","swordsman",5,5,"IDLE","",0,100);
        d.accept(snap(1,u),T);
        var wounded=unit("u","swordsman",5,5,"IDLE","",0,70);
        d.accept(snap(2,wounded),T+100);
        assertEquals(IDLE,d.visual(wounded,null,T+100).clip());
        assertEquals(0,d.visual(wounded,null,T+100).hitProgress());
        assertEquals(70,wounded.sprite().hp());
        assertEquals(1,d.visual(wounded,null,T+AnimationDirector.HIT_NS+200).hitProgress());
    }
    @Test void wireFieldsAreReadWithoutChangingProtocol()throws Exception{
        var json=Frames.JSON.readTree("""
                {"matchTick":2,"players":[{"playerId":"p1","slot":1,"factionId":"ottoman"}],
                 "units":[{"unitId":"u","ownerPlayerId":"p1","type":"artillery","factionId":"ottoman",
                 "position":{"x":1,"y":2},"hp":100,"maxHp":100,"state":"ATTACKING","facing":"EAST",
                 "targetId":"b","range":7,"attackCooldownTicks":20,"cooldownRemainingTicks":17}]}
                """);
        var u=LiveSnapshot.from(json,"p1").entity("u");
        assertEquals(7,u.range());assertEquals(20,u.cooldownTicks());assertEquals(17,u.cooldownRemaining());
    }
    @Test void stationaryAttackAimsAtNearestFootprintCellEvenBeforeCooldownReset(){
        var d=new AnimationDirector();
        var attacker=unit("u","swordsman",7,4,"ATTACKING","b",0,100);
        d.accept(snap(1,attacker,building(5,5,true)),T);
        var v=d.visual(attacker,null,T);
        assertEquals(IDLE,v.clip());
        assertEquals("SOUTH",v.facing());
        var west=unit("u","swordsman",8,7,"ATTACKING","b",0,100);
        d.accept(snap(3,west,building(5,5,true)),T+100);
        assertEquals("WEST",d.visual(west,null,T+100).facing());
    }
    @Test void attackUpdatesFacingWithinSamePulseAsTargetMoves(){
        var d=new AnimationDirector();
        var arrow=unit("u","archer",5,5,"ATTACKING","v",0,100);
        var east=unit("v","swordsman",6,5,"IDLE","",0,100);
        d.accept(snap(1,arrow,east),T);
        assertEquals("EAST",d.visual(arrow,null,T).facing());
        long shot=T+100_000_000L;
        var fired=unit("u","archer",5,5,"ATTACKING","v",20,100);
        d.accept(snap(3,fired,east),shot);
        assertEquals(ATTACK,d.visual(fired,null,shot).clip());
        var north=unit("v","swordsman",5,4,"IDLE","",0,100);
        var counting=unit("u","archer",5,5,"ATTACKING","v",18,100);
        d.accept(snap(5,counting,north),shot+100_000_000L);
        var v=d.visual(counting,null,shot+100_000_000L);
        assertEquals("NORTH",v.facing());
        assertEquals(ATTACK,v.clip());
        assertEquals(0.1,v.actionProgress(),1e-9);
        // Cosmetic facing doesn't redirect the already-fired projectile.
        var projectile=d.projectiles(shot+600_000_000L).getFirst();
        assertEquals(6,projectile.toX());
        assertEquals(5,projectile.toY());
    }
    @Test void diagonalGaitAdvancesByEuclideanDistance(){
        var d=new AnimationDirector();var motion=new SnapshotMotion(t->2);
        var first=unit("u","swordsman",5,5,"MOVING","",0,100);
        var next=unit("u","swordsman",6,6,"MOVING","",0,100);
        d.accept(snap(1,first),T);motion.accept(snap(1,first),T);
        long start=T+100_000_000L;
        d.accept(snap(3,next),start);motion.accept(snap(3,next),start);
        d.visual(next,motion,start);
        var v=d.visual(next,motion,start+250_000_000L);
        assertEquals(WALK,v.clip());assertEquals("SOUTHEAST",v.facing());
        assertEquals(0.45,v.actionProgress(),1e-8);
    }
    public static void main(String[] args)throws Exception{
        var t=new AnimationDirectorTest();
        t.workingOnlyWhenActuallyAdjacent();t.workChecksFullBuildingFootprintAndCompletion();
        t.walkingUsesActualInterpolatedMovementAndFacing();t.onlyServerConfirmedCooldownResetPlaysAttack();
        t.onlyExplicitDeathEventCreatesNonSelectableGhost();t.eventBeforeSnapshotWaitsForRemoval();
        t.hpLossIsVisualOnlyAndDoesNotInventAttack();t.wireFieldsAreReadWithoutChangingProtocol();
        t.stationaryAttackAimsAtNearestFootprintCellEvenBeforeCooldownReset();
        t.attackUpdatesFacingWithinSamePulseAsTargetMoves();
        t.diagonalGaitAdvancesByEuclideanDistance();
        System.out.println("11/11 animation state tests PASS");
    }
}
