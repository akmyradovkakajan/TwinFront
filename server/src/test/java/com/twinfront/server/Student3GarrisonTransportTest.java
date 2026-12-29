package com.twinfront.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.server.tools.SnapshotAssembler;
import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import com.twinfront.shared.protocol.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.twinfront.server.Student3MatchChecks.*;

/** Student 3：真实TCP路由、驻守公共字段及分片，不替代Student 2战斗实现。 */
class Student3GarrisonTransportTest {
    private static final String A="00000000-0000-4000-8000-000000000001";
    private static final String B="00000000-0000-4000-8000-000000000002";
    private static void ok(ObjectNode m){assertTrue(m.path("payload").path("accepted").asBoolean(),m.toString());}
    private static void begin(Peer a,Peer b)throws Exception{
        a.create();b.join(a.room);a.faction();b.faction();a.ready();b.ready();
        ok(a.call(a.msg("START_GAME")));
        ok(a.call(a.load(a.event("GAME_LOADING"),true)));
        ok(b.call(b.load(b.event("GAME_LOADING"),true)));
        a.event("GAME_STARTED");b.event("GAME_STARTED");
    }
    private static ObjectNode command(Peer a,String type,String commander,String keep){
        ObjectNode m=a.msg(type);m.withObject("/payload").put("commanderId",commander).put("keepId",keep);return m;
    }
    private static void code(ObjectNode m,String expected){assertEquals(expected,m.path("payload").path("code").asText(),m.toString());}
    @Test void tcpRoutesTypedCommandsAndRejectsMalformedOrForeignRequests()throws Exception{
        try(var h=new Harness(30000)){
            var a=h.peer();var b=h.peer();var c=h.peer();var d=h.peer();
            begin(a,b);begin(c,d);
            var snap=a.event("STATE_SNAPSHOT").path("payload");
            String own=null,foreign=null,keep=null;
            for(var u:snap.path("units")){
                assertTrue(u.path("garrisonedInBuildingId").isNull());
                if("sultan".equals(u.path("type").asText())){
                    if(a.id.equals(u.path("ownerPlayerId").asText()))own=u.path("unitId").asText();
                    else foreign=u.path("unitId").asText();
                }
            }
            for(var v:snap.path("buildings")){
                assertTrue(v.path("garrisonedCommanderId").isNull());
                if(a.id.equals(v.path("ownerPlayerId").asText()))keep=v.path("buildingId").asText();
            }
            assertNotNull(own);assertNotNull(foreign);assertNotNull(keep);
            for(String type:List.of("ENTER_KEEP","EXIT_KEEP")){
                var malformed=command(a,type,own,keep);malformed.withObject("/payload").put("keepId",1);
                code(a.call(malformed),"BAD_REQUEST");
                var extra=command(a,type,own,keep);extra.withObject("/payload").put("targetX",1);
                code(a.call(extra),"BAD_REQUEST");
                code(a.call(command(a,type,foreign,keep)),"NOT_OWNER");
                code(a.call(command(a,type,own,keep).put("roomId",c.room)),"INVALID_STATE");
                var valid=command(a,type,own,keep);var reply=a.call(valid);
                assertEquals("COMMAND_RESULT",reply.path("type").asText());
                assertEquals(valid.path("requestId"),reply.path("requestId"));
                // 94076b7仅含合同：规则由Student 2实现；网络必须如实返回引擎结果。
                assertTrue(reply.path("payload").path("accepted").isBoolean());
                assertEquals(reply,a.call(valid));
                var conflict=valid.deepCopy();conflict.withObject("/payload").put("keepId","999999");
                code(a.call(conflict),"BAD_REQUEST");
            }
            assertEquals(c.room,c.waitFor("STATE_SNAPSHOT",m->m.path("serverTick").asLong()>0).path("roomId").asText());
            ok(a.call(a.msg("SURRENDER")));ok(c.call(c.msg("SURRENDER")));
        }
    }
    @Test void fourHundredUnitFixtureSurvivesRealFrameCodecAndFragmentAssembly()throws Exception{
        var meta=OfficialMatchMetadata.loadDefault();
        var units=new ArrayList<Unit>();
        units.add(new Unit(1003,A,FactionType.OTTOMAN,UnitType.SULTAN,null,300,300,30,1,2,20,0,
                UnitState.GARRISONED,Facing.NORTH,null,null,101L));
        for(int i=0;i<399;i++)units.add(new Unit(2000+i,i%2==0?B:A,FactionType.OTTOMAN,UnitType.WORKER,
                new GridCell(20+i%40,40+i/40),50,50,1,1,2,20,0,UnitState.IDLE,Facing.NORTH,null,null));
        var cell=new GridCell(16,16);
        var keep=new Building(101,A,FactionType.OTTOMAN,BuildingType.KEEP,cell,cell,3,3,1000,1000,100,100,true,false,List.of(),1003L);
        var stock=Map.of(ResourceType.WOOD,300,ResourceType.GOLD,200,ResourceType.IRON,200,ResourceType.FOOD,300,ResourceType.STONE,200);
        var players=List.of(new Player(A,1,FactionType.OTTOMAN,stock,200,0,1,0),
                new Player(B,2,FactionType.OTTOMAN,stock,200,0,0,0));
        var snapshot=new GameSnapshot("synthetic",meta.mapId(),meta.mapVersion(),meta.mapHash(),meta.balanceVersion(),
                42,Status.IN_GAME,meta.width(),meta.height(),players,units,List.of(keep),List.of(),null);
        var full=Frames.message("STATE_SNAPSHOT").put("roomId","123456").put("serverTick",42).put("eventId","e");
        full.set("payload",new GameWireAdapter(meta).snapshotData(snapshot));
        var parts=SnapshotFrames.split(full);assertTrue(parts.size()>1);
        var assembler=new SnapshotAssembler("123456");ObjectNode assembled=null;
        // 分片经实际长度前缀codec往返；反序和重复均不产生半快照。
        for(int i=parts.size()-1;i>=0;i--){
            var out=new ByteArrayOutputStream();Frames.write(new DataOutputStream(out),parts.get(i));
            assertTrue(out.size()<=Frames.MAX_LENGTH+4);
            var received=Frames.read(new DataInputStream(new ByteArrayInputStream(out.toByteArray())));
            var result=assembler.accept(received);
            if(i>0){assertNull(result);assertNull(assembler.accept(received));}else assembled=result;
        }
        assertNotNull(assembled);
        // 比较真实线上JSON（LongNode/IntNode的内部类型不要求一致）。
        assertTrue(Frames.JSON.readTree(Frames.JSON.writeValueAsBytes(full.path("payload"))).equals(assembled),"Reassembled wire payload differs");
        assertEquals(400,assembled.path("units").size());
        assertEquals("101",assembled.path("units").get(0).path("garrisonedInBuildingId").asText());
        assertEquals("1003",assembled.path("buildings").get(0).path("garrisonedCommanderId").asText());
        assertNull(assembler.accept(parts.getFirst()));
        System.out.println("400-unit synthetic fixture: "+parts.size()+" frames; complete payload verified");
    }
    @Test void publicEventEnvelopePreservesAutomaticAndManualExitData()throws Exception{
        var service=new RoomService();var room=new Room("123456");room.tick=31;
        var auto=service.gameEventFrame(room,GameEvent.commanderExited(10,30,A,1003,101,2001L,GameEvent.ExitReason.AUTO_DEFEND).withTick(31));
        var manual=service.gameEventFrame(room,GameEvent.commanderExited(11,31,A,1003,101,null,GameEvent.ExitReason.MANUAL));
        assertEquals("GAME_EVENT",auto.path("type").asText());
        assertEquals("123456",auto.path("roomId").asText());assertEquals(31,auto.path("serverTick").asLong());
        assertNotEquals(auto.path("eventId"),manual.path("eventId"));
        var data=auto.path("payload").path("data");
        assertEquals("1003",data.path("commanderId").asText());assertEquals("101",data.path("keepId").asText());
        assertEquals("2001",data.path("targetId").asText());assertEquals("AUTO_DEFEND",data.path("reason").asText());
        assertTrue(manual.path("payload").path("data").path("targetId").isNull());
    }
}
