package com.twinfront.frontend.rendering;

import org.junit.jupiter.api.Test;
import com.twinfront.shared.protocol.Frames;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

public class InteractionRulesTest {
    final PreviewMap map=PreviewMap.load();
    final InteractionRules rules=new InteractionRules();
    final Map<String,Integer> money=Map.of("wood",1000,"stone",1000,"food",1000,"gold",1000,"iron",1000);

    static LiveSnapshot.Entity entity(String id,int slot,String type,String category,int x,int y,int w,int h){
        return new LiveSnapshot.Entity(id,"player"+slot,new PreviewMap.MapObject(type,x,y,slot,w,h,0,category,"ottoman",60),60);
    }
    LiveSnapshot snap(Map<String,Integer> resources,int active,int reserved,LiveSnapshot.Entity... es){
        return new LiveSnapshot(0,1,active,reserved,resources,List.of(es),"IN_GAME","OTTOMAN");
    }
    @Test void constructionPreviewChecksBothDimensionsTerrainAndOccupancy(){
        var worker=entity("1",1,"worker","units",5,5,1,1);
        var other=entity("2",2,"keep","buildings",10,10,3,3);
        var s=snap(money,2,0,worker,other);
        var barracks=rules.buildings("OTTOMAN").stream().filter(b->b.type().equals("barracks")).findFirst().orElseThrow();
        assertTrue(rules.placement(map,s,worker,barracks,20,20).valid());
        assertFalse(rules.placement(map,s,worker,barracks,159,159).valid());
        assertFalse(rules.placement(map,s,worker,barracks,76,76).valid());
        assertFalse(rules.placement(map,s,worker,barracks,9,9).valid());
        assertFalse(rules.placement(map,snap(Map.of(),2,0,worker),worker,barracks,20,20).valid());
        assertFalse(rules.placement(map,s,other,barracks,20,20).valid());
        System.out.println("PASS building preview footprint, terrain, entities, cost, builder");
    }
    @Test void trainingUsesOfficialFactionBuildingAndPopulationRules(){
        assertEquals(List.of("worker"),rules.trainable("keep","OTTOMAN").stream().map(InteractionRules.UnitOption::type).toList());
        assertEquals(List.of("swordsman"),rules.trainable("barracks","OTTOMAN").stream().map(InteractionRules.UnitOption::type).toList());
        assertEquals(List.of("swordsman","archer"),rules.trainable("barracks","BYZANTINE").stream().map(InteractionRules.UnitOption::type).toList());
        assertEquals(List.of("horseArcher"),rules.trainable("stable","OTTOMAN").stream().map(InteractionRules.UnitOption::type).toList());
        assertTrue(rules.trainable("stable","BYZANTINE").isEmpty());
        var keep=entity("1",1,"keep","buildings",10,10,3,3);
        var worker=rules.trainable("keep","OTTOMAN").getFirst();
        assertEquals("",rules.trainingBlock(snap(money,3,0,keep),keep,worker));
        assertEquals("Population limit",rules.trainingBlock(snap(money,199,1,keep),keep,worker));
        assertEquals("Insufficient resources",rules.trainingBlock(snap(Map.of(),3,0,keep),keep,worker));
        System.out.println("PASS faction-specific training, Keep, reserved population and cost");
    }
    @Test void snapshotPreservesQueueAndFiltersHiddenUnits(){
        var p=Frames.JSON.createObjectNode().put("matchTick",8).put("status","IN_GAME");
        var players=p.putArray("players");
        var a=players.addObject().put("playerId","p1").put("factionId","OTTOMAN").put("slot",1).put("activePopulation",3).put("reservedPopulation",2);
        a.putObject("resources").put("wood",300);
        var units=p.putArray("units");
        var u=units.addObject().put("unitId","25").put("ownerPlayerId","p1").put("type","worker").put("factionId","OTTOMAN").put("hp",60).put("maxHp",60).put("state","IDLE").put("facing","NORTH");
        u.putObject("position").put("x",5).put("y",6);
        units.addObject().put("unitId","26").put("ownerPlayerId","p1").put("type","sultan").put("state","GARRISONED").put("hp",300)
                .put("maxHp",300).putNull("position").putNull("targetId").putNull("destination").put("garrisonedInBuildingId","5");
        var b=p.putArray("buildings").addObject().put("buildingId","4").put("ownerPlayerId","p1").put("type","barracks").put("factionId","OTTOMAN")
                .put("hp",100).put("maxHp",500).put("footprintW",2).put("footprintH",2).put("complete",false).put("buildTicks",10).put("requiredBuildTicks",200);
        b.putObject("footprintTopLeft").put("x",7).put("y",8);
        b.putArray("trainingQueue").addObject().put("unitType","swordsman").put("remainingTicks",80).put("reservedPopulation",1);
        var keep=((com.fasterxml.jackson.databind.node.ArrayNode)p.path("buildings")).addObject().put("buildingId","5")
                .put("ownerPlayerId","p1").put("type","keep").put("factionId","OTTOMAN")
                .put("hp",1000).put("maxHp",1000).put("footprintW",3).put("footprintH",3)
                .put("complete",true).put("garrisonedCommanderId","26");
        keep.putObject("footprintTopLeft").put("x",20).put("y",20);
        p.putArray("resourceNodes");
        var s=LiveSnapshot.from(p,"p1");
        assertEquals(3,s.entities().size());assertNull(s.entity("26"));assertEquals("26",s.garrisons().get("5").commanderId());assertEquals("NORTH",s.entity("25").facing());
        assertFalse(s.entity("4").complete());assertEquals(10,s.entity("4").buildTicks());
        assertEquals(80,s.entity("4").queue().getFirst().remainingTicks());
        assertEquals(2,s.reservedPopulation());
        System.out.println("PASS snapshot HP, progress, queue and hidden entity projection");
    }
    @Test void spriteDirectionTracksFacingAndCamera(){
        String[] directions={"NORTH","EAST","SOUTH","WEST"};
        for(int f=0;f<4;f++)for(int c=0;c<4;c++)
            assertEquals((f+c)%4,SpriteDirection.forUnit(directions[f],c));
        System.out.println("PASS 16 facing/camera combinations");
    }
    public static void main(String[] args){
        var tests=new InteractionRulesTest();
        tests.constructionPreviewChecksBothDimensionsTerrainAndOccupancy();
        tests.trainingUsesOfficialFactionBuildingAndPopulationRules();
        tests.snapshotPreservesQueueAndFiltersHiddenUnits();
        tests.spriteDirectionTracksFacingAndCamera();
        System.out.println("4/4 PASS");
    }
}
