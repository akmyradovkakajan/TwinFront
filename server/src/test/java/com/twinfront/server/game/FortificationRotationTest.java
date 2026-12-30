package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.model.*;
import com.twinfront.shared.protocol.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import static com.twinfront.server.game.Task56Support.*;
import static com.twinfront.shared.game.CommandResult.Code.*;
import static org.junit.jupiter.api.Assertions.*;

public class FortificationRotationTest {
    @Test void allOrientationsPersistThroughConstruction() throws Exception {
        for(var faction: FactionType.values()){
            var g=game(funded(),map(),faction,faction);long w=worker(g);
            for(int rotation:List.of(0,90,180,270)){
                int i=rotation/90;
                for(var type:List.of(BuildingType.WALL,BuildingType.GATE)){
                    var pos=p(13+i, type==BuildingType.WALL?8:11);
                    long id=ok(g.execute(A,GameCommand.build(w,type,pos,rotation))).entityId();
                    assertEquals(rotation,building(g,id).rotationDegrees());
                    idle(g,w);
                    var b=building(g,id);
                    assertTrue(b.complete());assertEquals(rotation,b.rotationDegrees());
                    assertEquals(1,b.footprintW());assertEquals(1,b.footprintH());
                }
            }
            reject(g,A,GameCommand.build(w,BuildingType.WALL,p(19,8),45),BAD_REQUEST);
            reject(g,A,GameCommand.build(w,BuildingType.BARRACKS,p(19,8),90),BAD_REQUEST);
            reject(g,A,GameCommand.build(w,BuildingType.GATE,p(19,8),360),BAD_REQUEST);
        }
    }

    @Test void sealedPerimeterAndGatePassage() throws Exception {
        var g=game();long w=worker(g);
        // Build from outside every edge so the builder cannot accidentally seal itself inside.
        int[][] walls={{15,8,15,7,90},{16,8,16,7,90},{17,8,17,7,90},
                {17,9,18,9,0},{17,10,17,11,270},{16,10,16,11,270},{15,10,15,11,270}};
        for(var a:walls){
            ok(g.execute(A,GameCommand.move(w,p(a[2],a[3]))));idle(g,w);
            ok(g.execute(A,GameCommand.build(w,BuildingType.WALL,p(a[0],a[1]),a[4])));idle(g,w);
        }
        ok(g.execute(A,GameCommand.move(w,p(14,9))));idle(g,w);
        long gate=ok(g.execute(A,GameCommand.build(w,BuildingType.GATE,p(15,9),180))).entityId();
        idle(g,w);
        reject(g,A,GameCommand.move(w,p(16,9)),NO_PATH);
        reject(g,B,GameCommand.gate(gate,true),NOT_OWNER);
        ok(g.execute(A,GameCommand.gate(gate,true)));
        ok(g.execute(A,GameCommand.move(w,p(15,9))));idle(g,w);
        reject(g,A,GameCommand.gate(gate,false),INVALID_POSITION);
        ok(g.execute(A,GameCommand.move(w,p(16,9))));idle(g,w);
        ok(g.execute(A,GameCommand.gate(gate,false)));
        reject(g,A,GameCommand.move(w,p(14,9)),NO_PATH);
        ok(g.execute(A,GameCommand.gate(gate,true)));
        ok(g.execute(A,GameCommand.move(w,p(14,9))));idle(g,w);
        assertEquals(p(14,9),unit(g,w).position());
        assertEquals(180,building(g,gate).rotationDegrees());
    }
    @Test void wireValidatesOptionalAngleAndPublishesAuthoritativeOrientation() throws Exception {
        var metadata=OfficialMatchMetadata.loadDefault();var wire=new GameWireAdapter(metadata);
        var g=GameEngine.createDefault("rotation-test",new GameEngine.PlayerSpec(A,1,FactionType.OTTOMAN),
                new GameEngine.PlayerSpec(B,2,FactionType.BYZANTINE));
        long w=worker(g); GridCell pos=null;
        var origin=unit(g,w).position();
        for(int dy=-3;dy<=3&&pos==null;dy++)for(int dx=-3;dx<=3;dx++){
            var candidate=p(origin.x()+dx,origin.y()+dy);
            if(g.previewBuild(A,w,BuildingType.GATE,candidate).accepted()){pos=candidate;break;}
        }
        assertNotNull(pos);
        var payload=Frames.JSON.createObjectNode().put("unitId",Long.toString(w)).put("buildingType","gate").put("x",pos.x()).put("y",pos.y());
        assertEquals(0,wire.decode("BUILD",payload).commands().getFirst().rotationDegrees());
        for(int bad:List.of(-90,1,45,360,450)){
            payload.put("rotationDegrees",bad);
            assertThrows(IllegalArgumentException.class,()->wire.decode("BUILD",payload));
        }
        payload.put("rotationDegrees","90");assertThrows(IllegalArgumentException.class,()->wire.decode("BUILD",payload));
        payload.putNull("rotationDegrees");assertThrows(IllegalArgumentException.class,()->wire.decode("BUILD",payload));
        payload.put("rotationDegrees",270);
        payload.put("buildingType","tower");assertThrows(IllegalArgumentException.class,()->wire.decode("BUILD",payload));
        payload.put("buildingType","gate");
        long id=ok(g.execute(A,wire.decode("BUILD",payload).commands().getFirst())).entityId();
        idle(g,w);
        ok(g.execute(A,wire.decode("SET_GATE",Frames.JSON.createObjectNode().put("buildingId",Long.toString(id)).put("open",true)).commands().getFirst()));
        var row=wire.snapshotData(g.snapshot()).path("buildings").get(2);
        for(var b:wire.snapshotData(g.snapshot()).path("buildings"))if(b.path("buildingId").asText().equals(Long.toString(id)))row=b;
        assertEquals(Long.toString(id),row.path("buildingId").asText());
        assertTrue(row.path("gateOpen").asBoolean());assertEquals(270,row.path("rotationDegrees").asInt(-1));
    }
}
