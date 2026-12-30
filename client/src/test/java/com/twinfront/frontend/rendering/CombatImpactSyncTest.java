package com.twinfront.frontend.rendering;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.twinfront.shared.protocol.Frames;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class CombatImpactSyncTest {
    private static final long T=10_000_000_000L;
    private static final long MS=1_000_000L;
    private static LiveSnapshot.Entity entity(String id,String type,int x,int hp,String owner,boolean building){
        return new LiveSnapshot.Entity(id,owner,new PreviewMap.MapObject(type,x,5,owner.equals("a")?1:2,
                1,1,0,building?"buildings":"units","ottoman",hp),100,"IDLE","EAST",0,0,true,List.of(),"",8,80,0);
    }
    private static LiveSnapshot snap(long tick,LiveSnapshot.Entity... e){
        return new LiveSnapshot(tick,1,1,0,Map.of(),List.of(e),"IN_GAME","ottoman");
    }
    private static ArrayNode batch(){return Frames.JSON.createArrayNode();}
    private static ArrayNode strike(ArrayNode rows,String source,String target,String type,int cd,int damage,String owner){
        var o=rows.addObject().put("sourceId",source).put("targetId",target).put("sourceType",type)
                .put("sourceOwner",owner).put("targetOwner",owner.equals("a")?"b":"a")
                .put("cooldownTicks",cd).put("damage",damage);
        o.putObject("from").put("x",5).put("y",5);o.putObject("to").put("x",6).put("y",5);
        return rows;
    }
    private static ArrayNode strike(String type,int cd,int damage){return strike(batch(),"a1","b1",type,cd,damage,"a");}
    private static LiveSnapshot.Entity victim(int hp){return entity("b1","swordsman",6,hp,"b",false);}
    private static LiveSnapshot.Entity cannon(){return entity("a1","artillery",5,100,"a",false);}
    @Test void cannonHpFlashAndImpactOccurTogetherNotAtReceipt(){
        var d=new AnimationDirector();d.accept(snap(1,cannon(),victim(100)),T-MS);
        var hits=strike("artillery",80,40);d.confirmedHits(hits,2,"a");
        d.confirmedHits(hits,2,"a"); // duplicate data must not double damage or effect
        // Delayed snapshot: no projectile, health change or fire before snapshot acceptance.
        assertTrue(d.projectiles(T+2000*MS).isEmpty());
        d.accept(snap(2,cannon(),victim(60)),T);
        var v=victim(60);long release=T+1200*MS,impact=release+380*MS;
        assertEquals(100,d.displayHp(v,T));assertEquals(100,d.displaySprite(v,impact-1).hp());
        assertEquals(1,d.visual(v,null,T).hitProgress());
        assertEquals(60,v.sprite().hp()); // authoritative data remains unchanged
        assertTrue(d.drainSounds(release-1).isEmpty());
        assertEquals(List.of(AnimationDirector.SoundKind.CANNON),d.drainSounds(release));
        assertEquals(1,d.muzzles(release).size());assertEquals(1,d.projectiles(impact-1).size());
        assertTrue(d.impacts(impact-1).isEmpty());
        d.active(impact);
        assertEquals(60,d.displaySprite(v,impact).hp());assertEquals(0,d.visual(v,null,impact).hitProgress());
        assertEquals(1,d.impacts(impact).size());assertTrue(d.projectiles(impact).isEmpty());
    }
    @Test void arrowAndMeleeFollowTheirOwnContactTimes(){
        for(var type:List.of("swordsman","archer","horseArcher","tower")){
            int cd=type.equals("swordsman")?20:30;long delta=type.equals("swordsman")?425*MS:900*MS;
            var d=new AnimationDirector();var a=entity("a1",type,5,100,"a",type.equals("tower"));
            d.accept(snap(1,a,victim(100)),T-MS);d.confirmedHits(strike(type,cd,30),2,"b");
            var v=victim(70);d.accept(snap(2,a,v),T);
            long impact=T+delta;
            assertEquals(100,d.displayHp(v,impact-1),type);
            d.active(impact);assertEquals(70,d.displayHp(v,impact),type);
            assertEquals(0,d.visual(v,null,impact).hitProgress(),type);
            assertEquals(1,d.impacts(impact).size(),type);
        }
    }
    @Test void multipleAttackersRevealOnlyDamageThatHasVisuallyLanded(){
        var d=new AnimationDirector();d.accept(snap(1,cannon(),victim(100)),T-MS);
        var rows=strike("artillery",80,40);
        strike(rows,"a2","b1","swordsman",20,20,"a");
        d.confirmedHits(rows,2,"b");var v=victim(40);d.accept(snap(2,cannon(),v),T);
        assertEquals(100,d.displayHp(v,T));assertEquals(80,d.displayHp(v,T+425*MS));
        d.active(T+425*MS);assertEquals(80,d.displayHp(v,T+1000*MS));
        d.active(T+1580*MS);assertEquals(40,d.displayHp(v,T+1580*MS));
    }
    @Test void fatalCannonHitKeepsVictimStandingUntilProjectileImpact(){
        var d=new AnimationDirector();d.accept(snap(1,cannon(),victim(40)),T-MS);
        d.confirmedHits(strike("artillery",80,40),2,"a");
        d.event("UNIT_DIED","b1",null,T-1);d.accept(snap(2,cannon()),T);
        assertEquals(40,d.awaitingImpact(T).getFirst().entity().sprite().hp());
        assertTrue(d.ghosts(T+1580*MS-1).isEmpty());assertEquals(1,d.projectiles(T+1400*MS).size());
        long impact=T+1580*MS;d.active(impact);
        assertTrue(d.awaitingImpact(impact).isEmpty());assertEquals(0,d.ghosts(impact).getFirst().progress());
        assertEquals(1,d.impacts(impact).size());
        assertNull(snap(2,cannon()).entity("b1"));
    }
    @Test void mutualLethalHitsRemainVisibleEvenWithBothAttackersRemoved(){
        var d=new AnimationDirector();d.accept(snap(1,cannon(),victim(100)),T-MS);
        var rows=strike("artillery",80,100);
        strike(rows,"b1","a1","swordsman",20,100,"b");
        d.confirmedHits(rows,2,"a");d.event("UNIT_DIED","a1",null,T-1);d.event("UNIT_DIED","b1",null,T-1);
        d.accept(snap(2),T);assertEquals(2,d.awaitingImpact(T).size());
        d.active(T+425*MS);assertEquals(1,d.awaitingImpact(T+425*MS).size());
        assertEquals("a1",d.ghosts(T+425*MS).getFirst().entity().id());
        assertEquals(1,d.projectiles(T+1400*MS).size());
        assertEquals(2,d.ghosts(T+1580*MS).size());
    }
    @Test void keepCollapseAndAudioWaitForFatalImpact(){
        var d=new AnimationDirector();var keep=entity("b1","keep",6,40,"b",true);
        d.accept(snap(1,cannon(),keep),T-MS);d.confirmedHits(strike("artillery",80,40),2,"a");
        d.event("BUILDING_DESTROYED","b1",null,T-1);d.accept(snap(2,cannon()),T);
        assertEquals(1,d.awaitingImpact(T).size());assertTrue(d.ghosts(T+1579*MS).isEmpty());
        assertEquals(List.of(AnimationDirector.SoundKind.CANNON),d.drainSounds(T+1200*MS));
        assertTrue(d.drainSounds(T+1579*MS).isEmpty());
        assertEquals(List.of(AnimationDirector.SoundKind.COLLAPSE),d.drainSounds(T+1580*MS));
        assertEquals(0,d.ghosts(T+1580*MS).getFirst().progress());
    }
    @Test void staleAndRecoveredDataCannotAddPhantomHpOrSound(){
        var d=new AnimationDirector();d.accept(snap(5,cannon(),victim(60)),T);
        d.confirmedHits(strike("artillery",80,40),5,"a");
        assertEquals(60,d.displayHp(victim(60),T));
        d.confirmedHits(strike("artillery",80,40),6,"a");d.clear();
        d.accept(snap(6,cannon(),victim(20)),T+100*MS);
        assertEquals(20,d.displayHp(victim(20),T+100*MS));assertTrue(d.projectiles(T+1400*MS).isEmpty());
        assertTrue(d.drainSounds(T+1400*MS).isEmpty());
    }
    @Test void projectileTracksRenderedMovingTargetAndImpactStaysFixed(){
        var d=new AnimationDirector();d.accept(snap(1,cannon(),victim(100)),T-MS);
        d.confirmedHits(strike("artillery",80,40),2,"a");d.accept(snap(2,cannon(),victim(60)),T);
        var moved=entity("b1","swordsman",7,60,"b",false);
        d.accept(snap(3,cannon(),moved),T+100*MS);
        assertEquals(7,d.projectiles(T+1400*MS).getFirst().toX());
        assertEquals(7,d.impacts(T+1580*MS).getFirst().x());
        d.accept(snap(4,cannon(),entity("b1","swordsman",8,60,"b",false)),T+1600*MS);
        assertEquals(7,d.impacts(T+1600*MS).getFirst().x());
    }
}
