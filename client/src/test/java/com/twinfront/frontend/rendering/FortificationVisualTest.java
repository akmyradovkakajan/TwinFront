package com.twinfront.frontend.rendering;

import com.twinfront.shared.protocol.Frames;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

public class FortificationVisualTest {
    @Test void worldRotationAndCameraComposeIndependently(){
        for(var type:List.of("wall","gate")){
            int rotation=0;
            for(int r=0;r<4;r++){
                assertEquals(r*90,rotation);
                for(int view=0;view<4;view++)assertEquals((r+view)%4*90,FortificationVisual.angle(type,rotation,view));
                rotation=FortificationVisual.next(rotation);
            }
            assertEquals(0,rotation);
        }
        assertEquals(90,FortificationVisual.angle("tower",270,1));
        assertTrue(FortificationVisual.mirror("wall","byzantine",0));
        assertTrue(FortificationVisual.mirror("wall","byzantine",180));
        assertFalse(FortificationVisual.mirror("wall","byzantine",90));
        assertFalse(FortificationVisual.mirror("gate","byzantine",0));
    }
    @Test void gateAvailableAndGhostPreservesRotation(){
        var rules=new InteractionRules();
        var map=PreviewMap.load();
        for(var faction:List.of("OTTOMAN","BYZANTINE")){
            var worker=new LiveSnapshot.Entity("1","p1",new PreviewMap.MapObject("worker",5,5,1,1,1,0,"units",faction.toLowerCase(Locale.ROOT),60),60);
            var snapshot=new LiveSnapshot(1,1,1,0,Map.of("wood",1000,"stone",1000),List.of(worker),"IN_GAME",faction);
            for(var type:List.of("gate","wall")){
                var option=rules.buildings(faction).stream().filter(o->o.type().equals(type)).findFirst().orElseThrow();
                var p=rules.placement(map,snapshot,worker,option,20,20,270);
                assertTrue(p.valid());assertEquals(270,p.ghost().rotationDegrees());
                assertEquals(type,p.ghost().type());assertEquals(faction.toLowerCase(Locale.ROOT),p.ghost().faction());
            }
        }
    }
    @Test void snapshotsExposeGateStateForBothClientsAndLegacyDefaults(){
        var root=Frames.JSON.createObjectNode().put("status","IN_GAME");
        var players=root.putArray("players");
        players.addObject().put("playerId","a").put("slot",1).put("factionId","OTTOMAN");
        players.addObject().put("playerId","b").put("slot",2).put("factionId","BYZANTINE");
        var gate=root.putArray("buildings").addObject().put("buildingId","12").put("ownerPlayerId","a").put("factionId","OTTOMAN")
                .put("type","gate").put("hp",600).put("complete",true).put("footprintW",1).put("footprintH",1).put("rotationDegrees",180).put("gateOpen",true);
        gate.putObject("footprintTopLeft").put("x",20).put("y",20);
        for(var id:List.of("a","b")){
            var o=LiveSnapshot.from(root,id).entity("12").sprite();
            assertTrue(o.gateOpen());assertEquals(180,o.rotationDegrees());
        }
        gate.remove("rotationDegrees");gate.put("gateOpen",false);
        var o=LiveSnapshot.from(root,"a").entity("12").sprite();
        assertEquals(0,o.rotationDegrees());assertFalse(o.gateOpen());
        gate.put("rotationDegrees",45);
        assertThrows(IllegalArgumentException.class,()->LiveSnapshot.from(root,"a"));
    }
    @Test void allGateArtworkHasBoundedDoorAperture(){
        for(var faction:List.of("ottoman","byzantine"))for(int angle:List.of(0,90,180,270)){
            var points=FortificationVisual.aperture(faction,angle);
            assertTrue(points.length>=6&&points.length%2==0);
            for(double x:points)assertTrue(x>=0&&x<=1);
        }
    }
}
