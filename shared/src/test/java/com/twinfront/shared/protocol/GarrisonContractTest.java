package com.twinfront.shared.protocol;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameEvent.ExitReason;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class GarrisonContractTest {
    private static final String A="00000000-0000-4000-8000-000000000001";
    private static final String B="00000000-0000-4000-8000-000000000002";
    private static final long COMMANDER=1003, KEEP=101, ENEMY=2001;
    private static final GridCell KEEP_CELL=new GridCell(16,16);
    private static final GridCell OUTSIDE_CELL=new GridCell(19,19);
    private static ObjectNode json(String s)throws Exception{return (ObjectNode)Frames.JSON.readTree(s);}
    private static GameWireAdapter adapter()throws Exception{return new GameWireAdapter(OfficialMatchMetadata.loadDefault());}
    private static Unit unit(UnitType type,UnitState state,GridCell position,Long target,GridCell destination,Long keep){
        return new Unit(COMMANDER,A,FactionType.OTTOMAN,type,position,300,300,30,1,2,20,0,state,Facing.NORTH,target,destination,keep);
    }
    private static Building building(String owner,BuildingType type,boolean complete,Long occupant){
        return new Building(KEEP,owner,FactionType.OTTOMAN,type,KEEP_CELL,KEEP_CELL,3,3,1000,1000,
                100,100,complete,false,List.of(),occupant);
    }
    private static GameSnapshot snapshot(Unit u,Building b)throws Exception{
        var m=OfficialMatchMetadata.loadDefault();
        return new GameSnapshot("test",m.mapId(),m.mapVersion(),m.mapHash(),m.balanceVersion(),
                2,Status.IN_GAME,m.width(),m.height(),
                List.of(new Player(A,1,FactionType.OTTOMAN,Map.of(ResourceType.WOOD,300,ResourceType.STONE,200,
                        ResourceType.FOOD,300,ResourceType.GOLD,200,ResourceType.IRON,200),3,0,1,0)),
                List.of(u),List.of(b),List.of(),null);
    }
    @Test void enterMapsExactlyToActorAndTarget()throws Exception{
        var r=adapter().decode("ENTER_KEEP",json("{\"commanderId\":\"1003\",\"keepId\":\"101\"}"));
        assertFalse(r.grouped());assertEquals(GameCommand.Type.ENTER_KEEP,r.type());
        assertEquals(List.of(GameCommand.enterKeep(COMMANDER,KEEP)),r.commands());
        assertEquals(COMMANDER,r.commands().getFirst().actorId());assertEquals(KEEP,r.commands().getFirst().targetId());
        assertNull(r.commands().getFirst().position());
    }
    @Test void exitMapsExactlyToActorAndTarget()throws Exception{
        var r=adapter().decode("EXIT_KEEP",json("{\"commanderId\":\"1003\",\"keepId\":\"101\"}"));
        assertFalse(r.grouped());assertEquals(GameCommand.Type.EXIT_KEEP,r.type());
        assertEquals(List.of(GameCommand.exitKeep(COMMANDER,KEEP)),r.commands());
    }
    @Test void bothCommandsRejectInvalidOrExtraFields()throws Exception{
        var a=adapter();
        for(String type:List.of("ENTER_KEEP","EXIT_KEEP")){
            for(String input:List.of("{}", "{\"commanderId\":\"1003\"}",
                    "{\"unitId\":\"1003\",\"keepId\":\"101\"}",
                    "{\"commanderId\":1003,\"keepId\":\"101\"}",
                    "{\"commanderId\":\"1003\",\"keepId\":101}",
                    "{\"commanderId\":\"0\",\"keepId\":\"101\"}",
                    "{\"commanderId\":\"01\",\"keepId\":\"101\"}",
                    "{\"commanderId\":\"-1\",\"keepId\":\"101\"}",
                    "{\"commanderId\":\"9223372036854775808\",\"keepId\":\"101\"}",
                    "{\"commanderId\":\"1003\",\"keepId\":null}",
                    "{\"commanderId\":\"1003\",\"keepId\":\"101\",\"ownerPlayerId\":\"forged\"}",
                    "{\"commanderId\":\"1003\",\"keepId\":\"101\",\"targetX\":12}")){
                var p=json(input);assertThrows(IllegalArgumentException.class,()->a.decode(type,p),type+": "+input);
            }
        }
    }
    @Test void garrisonedProjectionUsesNullPositionAndStringLinks()throws Exception{
        var s=snapshot(unit(UnitType.SULTAN,UnitState.GARRISONED,null,null,null,KEEP),
                building(A,BuildingType.KEEP,true,COMMANDER));
        var p=adapter().snapshotData(s);var u=p.path("units").get(0);var b=p.path("buildings").get(0);
        assertEquals("GARRISONED",u.path("state").asText());assertEquals("sultan",u.path("type").asText());
        assertTrue(u.path("position").isNull());assertTrue(u.path("destination").isNull());assertTrue(u.path("targetId").isNull());
        assertTrue(u.path("garrisonedInBuildingId").isTextual());assertEquals("101",u.path("garrisonedInBuildingId").asText());
        assertTrue(b.path("garrisonedCommanderId").isTextual());assertEquals("1003",b.path("garrisonedCommanderId").asText());
        assertEquals(3,p.path("players").get(0).path("activePopulation").asInt());
    }
    @Test void outsideProjectionHasExplicitNullGarrisonLinks()throws Exception{
        var p=adapter().snapshotData(snapshot(unit(UnitType.SULTAN,UnitState.IDLE,OUTSIDE_CELL,null,null,null),
                building(A,BuildingType.KEEP,true,null)));
        var u=p.path("units").get(0);var b=p.path("buildings").get(0);
        assertTrue(u.path("position").isObject()); assertEquals(19,u.path("position").path("x").asInt());
        assertTrue(u.has("garrisonedInBuildingId")); assertTrue(u.path("garrisonedInBuildingId").isNull());
        assertTrue(b.has("garrisonedCommanderId")); assertTrue(b.path("garrisonedCommanderId").isNull());
    }
    @Test void invalidGarrisonedUnitIsRejected(){
        assertThrows(IllegalArgumentException.class,()->unit(UnitType.WORKER,UnitState.GARRISONED,null,null,null,KEEP));
        assertThrows(IllegalArgumentException.class,()->unit(UnitType.SULTAN,UnitState.GARRISONED,OUTSIDE_CELL,null,null,KEEP));
        assertThrows(IllegalArgumentException.class,()->unit(UnitType.SULTAN,UnitState.GARRISONED,null,ENEMY,null,KEEP));
        assertThrows(IllegalArgumentException.class,()->unit(UnitType.SULTAN,UnitState.GARRISONED,null,null,OUTSIDE_CELL,KEEP));
        assertThrows(IllegalArgumentException.class,()->unit(UnitType.SULTAN,UnitState.GARRISONED,null,null,null,null));
        assertThrows(IllegalArgumentException.class,()->unit(UnitType.SULTAN,UnitState.IDLE,OUTSIDE_CELL,null,null,KEEP));
    }
    @Test void nonKeepOrIncompleteBuildingCannotContainCommander(){
        assertThrows(IllegalArgumentException.class,()->building(A,BuildingType.BARRACKS,true,COMMANDER));
        assertThrows(IllegalArgumentException.class,()->building(A,BuildingType.KEEP,false,COMMANDER));
    }
    @Test void snapshotRequiresMatchingBidirectionalLinksAndOwnership(){
        var inside=unit(UnitType.SULTAN,UnitState.GARRISONED,null,null,null,KEEP);
        assertThrows(IllegalArgumentException.class,()->snapshot(inside,building(A,BuildingType.KEEP,true,null)));
        assertThrows(IllegalArgumentException.class,()->snapshot(inside,building(B,BuildingType.KEEP,true,COMMANDER)));
        var outside=unit(UnitType.SULTAN,UnitState.IDLE,OUTSIDE_CELL,null,null,null);
        assertThrows(IllegalArgumentException.class,()->snapshot(outside,building(A,BuildingType.KEEP,true,COMMANDER)));
    }
    @Test void automaticExitEventUsesTypedDataAndStringIds()throws Exception{
        var e=GameEvent.commanderExited(10,30,A,COMMANDER,KEEP,ENEMY,ExitReason.AUTO_DEFEND);
        var p=adapter().eventData(e.withTick(31));
        assertEquals("COMMANDER_EXITED",p.path("eventType").asText());assertEquals(A,p.path("playerId").asText());
        assertEquals("1003",p.path("entityId").asText());
        assertEquals(json("{\"commanderId\":\"1003\",\"keepId\":\"101\",\"targetId\":\"2001\",\"reason\":\"AUTO_DEFEND\"}"),p.path("data"));
        assertEquals(31,e.withTick(31).tick());assertEquals(e.data(),e.withTick(31).data());
    }
    @Test void manualExitHasNullTarget()throws Exception{
        var e=GameEvent.commanderExited(10,30,A,COMMANDER,KEEP,null,ExitReason.MANUAL);
        var p=adapter().eventData(e);
        assertEquals("MANUAL",p.path("data").path("reason").asText());assertTrue(p.path("data").path("targetId").isNull());
    }
    @Test void invalidEventDataRejected(){
        assertThrows(IllegalArgumentException.class,()->GameEvent.commanderExited(10,30,A,COMMANDER,KEEP,null,ExitReason.AUTO_DEFEND));
        assertThrows(IllegalArgumentException.class,()->GameEvent.commanderExited(10,30,A,COMMANDER,KEEP,ENEMY,ExitReason.MANUAL));
        assertThrows(IllegalArgumentException.class,()->new GameEvent(1,2,GameEvent.Type.COMMANDER_EXITED,COMMANDER,A,"missing"));
    }
    @Test void existingGameEventWireShapeUnchanged()throws Exception{
        var e=new GameEvent(1,2,GameEvent.Type.UNIT_DIED,23,A,"dead");
        var p=adapter().eventData(e);
        assertEquals(json("{\"eventType\":\"UNIT_DIED\",\"playerId\":\""+A+"\",\"detail\":\"dead\",\"entityId\":\"23\"}"),p);
        assertNull(e.withTick(3).data());assertFalse(p.has("data"));
    }
}
