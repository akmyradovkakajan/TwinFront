package com.twinfront.frontend.audio;

import com.twinfront.frontend.rendering.LiveSnapshot;
import com.twinfront.frontend.rendering.PreviewMap;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class BattleAudioCuesTest {
    private static LiveSnapshot.Entity unit(String id,String owner,String type,String state,String target,int cooldown){
        return new LiveSnapshot.Entity(id,owner,new PreviewMap.MapObject(type,5,5,1,1,1,0,"units","ottoman",80),
                80,state,"SOUTH",0,0,true,List.of(),target,3,20,cooldown);
    }
    private static LiveSnapshot snapshot(long tick,LiveSnapshot.Entity... entities){
        return new LiveSnapshot(tick,1,1,0,Map.of(),List.of(entities),"IN_GAME","OTTOMAN");
    }
    private final LiveSnapshot.Entity target=unit("2","opponent","worker","IDLE","",0);

    @Test void cooldownResetTriggersRealAttackNotMovementOrCountdown(){
        var a=snapshot(10,unit("1","me","artillery","ATTACKING","2",0),target);
        var b=snapshot(12,unit("1","me","artillery","ATTACKING","2",19),target);
        var c=snapshot(14,unit("1","me","artillery","ATTACKING","2",17),target);
        assertEquals(EnumSet.of(AudioCue.CANNON),BattleAudioCues.attacks(a,b,"me"));
        assertTrue(BattleAudioCues.attacks(b,c,"me").isEmpty());
        var move=snapshot(16,unit("1","me","artillery","MOVING","",0),target);
        assertTrue(BattleAudioCues.attacks(c,move,"me").isEmpty());
    }
    @Test void initialDuplicateStaleAndUnrelatedAttacksAreSilent(){
        var a=snapshot(20,unit("1","me","archer","ATTACKING","2",10),target);
        assertTrue(BattleAudioCues.attacks(null,a,"me").isEmpty());
        assertTrue(BattleAudioCues.attacks(a,a,"me").isEmpty());
        var unrelated=snapshot(22,unit("1","me","archer","ATTACKING","2",20),target);
        assertTrue(BattleAudioCues.attacks(a,unrelated,"third").isEmpty());
        assertTrue(BattleAudioCues.attacks(unrelated,a,"me").isEmpty());
    }
    @Test void weaponTypesCoalesceAndGarrisonDoesNotFire(){
        var a=snapshot(20,unit("1","me","archer","ATTACKING","2",0),unit("3","me","horseArcher","ATTACKING","2",0),
                unit("4","me","swordsman","ATTACKING","2",0),unit("5","me","sultan","ATTACKING","2",0),target);
        var b=snapshot(22,unit("1","me","archer","ATTACKING","2",20),unit("3","me","horseArcher","ATTACKING","2",20),
                unit("4","me","swordsman","ATTACKING","2",20),unit("5","me","sultan","GARRISONED","2",20),target);
        assertEquals(EnumSet.of(AudioCue.ARROW,AudioCue.SWORD),BattleAudioCues.attacks(a,b,"me"));
    }
    @Test void onlyOwnCompletionAndGatherEventsGenerateEffects(){
        assertEquals(Optional.of(AudioCue.CONSTRUCTION),BattleAudioCues.event("BUILD_COMPLETED","me","me"));
        assertEquals(Optional.of(AudioCue.GATHER),BattleAudioCues.event("RESOURCE_GATHERED","me","me"));
        assertEquals(Optional.empty(),BattleAudioCues.event("BUILD_STARTED","me","me"));
        assertEquals(Optional.empty(),BattleAudioCues.event("BUILD_COMPLETED","opponent","me"));
    }
}
