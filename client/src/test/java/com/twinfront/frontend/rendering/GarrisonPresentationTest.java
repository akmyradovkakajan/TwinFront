package com.twinfront.frontend.rendering;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.shared.protocol.GameWireAdapter;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import com.twinfront.shared.game.GameCommand;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class GarrisonPresentationTest {
    private ObjectNode snapshot(boolean hidden){
        var p=Frames.JSON.createObjectNode().put("matchTick",1).put("status","IN_GAME");
        var players=p.putArray("players");
        players.addObject().put("playerId","own").put("slot",1).put("activePopulation",3).put("factionId","ottoman");
        players.addObject().put("playerId","opponent").put("slot",2).put("activePopulation",3).put("factionId","ottoman");
        var units=p.putArray("units");
        var buildings=p.putArray("buildings");
        for(String owner:new String[]{"own","opponent"}){
            String uid=owner.equals("own")?"1003":"2003", kid=owner.equals("own")?"101":"201";
            var u=units.addObject().put("unitId",uid).put("ownerPlayerId",owner).put("factionId","ottoman").put("type","sultan")
                    .put("hp",250).put("maxHp",300).put("state",hidden?"GARRISONED":"IDLE").putNull("targetId").putNull("destination");
            if(hidden)u.putNull("position").put("garrisonedInBuildingId",kid);
            else {u.putObject("position").put("x",12).put("y",13);u.putNull("garrisonedInBuildingId");}
            var b=buildings.addObject().put("buildingId",kid).put("ownerPlayerId",owner).put("factionId","ottoman").put("type","keep")
                    .put("hp",1000).put("maxHp",1000).put("complete",true).put("footprintW",3).put("footprintH",3);
            b.putObject("footprintTopLeft").put("x",10).put("y",10);
            if(hidden)b.put("garrisonedCommanderId",uid);else b.putNull("garrisonedCommanderId");
        }
        p.putArray("resourceNodes");
        return p;
    }
    @Test void ownGarrisonIsVisibleOnlyInKeepPanelAndPopulationUnchanged(){
        var s=LiveSnapshot.from(snapshot(true),"own");
        assertNull(s.entity("1003"));assertNull(s.entity("2003"));
        assertEquals(2,s.entities().size());assertEquals(3,s.activePopulation());
        assertEquals(1,s.garrisons().size());assertNull(s.garrisons().get("201"));
        var o=s.garrisons().get("101");
        assertEquals("1003",o.commanderId());assertEquals(250,o.hp());assertEquals(300,o.maxHp());
        assertEquals(2,s.hiddenCommanderIds().size());
    }
    @Test void legacyAndExitedSnapshotsWorkWithoutGarrisonData(){
        var p=snapshot(false);
        for(var u:p.path("units"))((ObjectNode)u).remove("garrisonedInBuildingId");
        for(var b:p.path("buildings"))((ObjectNode)b).remove("garrisonedCommanderId");
        var s=LiveSnapshot.from(p,"own");
        assertNotNull(s.entity("1003"));assertTrue(s.garrisons().isEmpty());
        var next=LiveSnapshot.from(snapshot(true),"own");
        assertNull(next.entity("1003"));assertNotNull(next.garrisons().get("101"));
        var exit=LiveSnapshot.from(snapshot(false),"own");
        assertNotNull(exit.entity("1003"));assertTrue(exit.garrisons().isEmpty());assertTrue(exit.hiddenCommanderIds().isEmpty());
    }
    @Test void validEnterRequiresOwnedCommanderAndCompletedOwnKeep(){
        var s=LiveSnapshot.from(snapshot(false),"own");
        assertEquals("",GarrisonPresentation.enterBlock(s,"own",s.entity("1003"),s.entity("101")));
        assertFalse(GarrisonPresentation.enterBlock(s,"own",s.entity("2003"),s.entity("101")).isEmpty());
        assertFalse(GarrisonPresentation.enterBlock(s,"own",s.entity("1003"),s.entity("201")).isEmpty());
        var p=snapshot(false);((ObjectNode)p.path("buildings").get(0)).put("complete",false);
        var incomplete=LiveSnapshot.from(p,"own");
        assertFalse(GarrisonPresentation.enterBlock(incomplete,"own",incomplete.entity("1003"),incomplete.entity("101")).isEmpty());
    }
    @Test void invalidCrossLinksAndPositionCannotBeRenderedAsGarrison(){
        var p=snapshot(true);((ObjectNode)p.path("units").get(0)).put("garrisonedInBuildingId","201");
        assertThrows(IllegalArgumentException.class,()->LiveSnapshot.from(p,"own"));
        var p2=snapshot(true);((ObjectNode)p2.path("units").get(0)).putObject("position").put("x",5).put("y",5);
        assertThrows(IllegalArgumentException.class,()->LiveSnapshot.from(p2,"own"));
        var p3=snapshot(true);((ObjectNode)p3.path("buildings").get(0)).putNull("garrisonedCommanderId");
        assertThrows(IllegalArgumentException.class,()->LiveSnapshot.from(p3,"own"));
    }
    @Test void enteringKeepClearsRecentDeathOrAttackVisuals(){
        var a=new AnimationDirector();
        a.accept(LiveSnapshot.from(snapshot(false),"own"),1);
        var inside=snapshot(true).put("matchTick",2);
        a.accept(LiveSnapshot.from(inside,"own"),2);
        a.event("UNIT_DIED","1003",null,3); // stale notification must not render at old position
        assertTrue(a.ghosts(4).isEmpty());
    }
    @Test void payloadCanonicalStringsAndNoExtraFields(){
        var body=GarrisonPresentation.payload("1003","101");
        assertEquals(2,body.size());assertTrue(body.get("commanderId").isTextual());assertEquals(1003,GameWireAdapter.parseEntityId(body.get("commanderId")));
        var adapter=new GameWireAdapter(new OfficialMatchMetadata("test","test","test","test",160,160));
        var enter=adapter.decode("ENTER_KEEP",body).commands().getFirst();
        var exit=adapter.decode("EXIT_KEEP",body).commands().getFirst();
        assertEquals(GameCommand.Type.ENTER_KEEP,enter.type());
        assertEquals(GameCommand.Type.EXIT_KEEP,exit.type());
        assertEquals(1003,enter.actorId());assertEquals(1003,exit.actorId());
        assertThrows(IllegalArgumentException.class,()->GarrisonPresentation.payload("01003","101"));
        assertThrows(IllegalArgumentException.class,()->GarrisonPresentation.payload("1003","0"));
    }
    @Test void manualAndAutoDefendNoticeAreDifferentAndOwnerScoped(){
        var event=Frames.JSON.createObjectNode().put("eventType","COMMANDER_EXITED").put("playerId","own").put("entityId","1003");
        var data=event.putObject("data").put("commanderId","1003").put("keepId","101").put("reason","MANUAL").putNull("targetId");
        assertEquals("Commander left the keep.",GarrisonPresentation.notice(event,"own").orElseThrow());
        assertTrue(GarrisonPresentation.notice(event,"opponent").isEmpty());
        data.put("reason","AUTO_DEFEND").put("targetId","2003");
        assertTrue(GarrisonPresentation.notice(event,"own").orElseThrow().contains("2003"));
        data.putNull("targetId");assertTrue(GarrisonPresentation.notice(event,"own").isEmpty());
        data.put("reason","MANUAL").put("targetId","2003");assertTrue(GarrisonPresentation.notice(event,"own").isEmpty());
    }
}
