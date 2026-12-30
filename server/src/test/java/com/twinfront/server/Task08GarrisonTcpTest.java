package com.twinfront.server;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import com.twinfront.server.Student3MatchChecks.Harness;
import com.twinfront.server.Student3MatchChecks.Peer;
import static org.junit.jupiter.api.Assertions.*;

/** 通过现有TCP测试工具验证驻守协议，不修改网络实现。 */
class Task08GarrisonTcpTest {
    static void ok(JsonNode message){assertTrue(message.path("payload").path("accepted").asBoolean(),message.toString());}
    static JsonNode entity(JsonNode snapshot,String collection,String name,String id){
        for(var e:snapshot.path("payload").path(collection))if(e.path(name).asText().equals(id))return e;
        return com.fasterxml.jackson.databind.node.MissingNode.getInstance();
    }
    @Test void actualTcpEntryExitSnapshotAndEvent()throws Exception{
        try(var h=new Harness(30000)){
            Peer a=h.peer(),b=h.peer();
            a.create();b.join(a.room);a.faction();b.faction();a.ready();b.ready();
            ok(a.call(a.msg("START_GAME")));
            ok(a.call(a.load(a.event("GAME_LOADING"),true)));
            ok(b.call(b.load(b.event("GAME_LOADING"),true)));
            a.event("GAME_STARTED");b.event("GAME_STARTED");
            var initial=a.event("STATE_SNAPSHOT");String uid=null,kid=null;
            for(var u:initial.path("payload").path("units"))
                if(a.id.equals(u.path("ownerPlayerId").asText())&&"sultan".equals(u.path("type").asText()))uid=u.path("unitId").asText();
            for(var k:initial.path("payload").path("buildings"))
                if(a.id.equals(k.path("ownerPlayerId").asText())&&"keep".equals(k.path("type").asText()))kid=k.path("buildingId").asText();
            assertNotNull(uid);assertNotNull(kid);final String u=uid,k=kid;
            var entry=a.msg("ENTER_KEEP");entry.withObject("/payload").put("commanderId",u).put("keepId",k);
            var result=a.call(entry);ok(result);assertEquals(result,a.call(entry));
            for(Peer p:new Peer[]{a,b}){
                var state=p.waitFor("STATE_SNAPSHOT",m->"GARRISONED".equals(entity(m,"units","unitId",u).path("state").asText()));
                assertEquals(k,entity(state,"units","unitId",u).path("garrisonedInBuildingId").asText());
                assertEquals(u,entity(state,"buildings","buildingId",k).path("garrisonedCommanderId").asText());
                assertTrue(entity(state,"units","unitId",u).path("position").isNull());
            }
            var exit=a.msg("EXIT_KEEP");exit.withObject("/payload").put("commanderId",u).put("keepId",k);
            ok(a.call(exit));
            for(Peer p:new Peer[]{a,b}){
                var event=p.waitFor("GAME_EVENT",m->"COMMANDER_EXITED".equals(m.path("payload").path("eventType").asText()));
                var d=event.path("payload").path("data");assertEquals("MANUAL",d.path("reason").asText());assertTrue(d.path("targetId").isNull());
                assertEquals(u,d.path("commanderId").asText());assertEquals(k,d.path("keepId").asText());
            }
            ok(a.call(a.msg("SURRENDER")));a.event("GAME_OVER");b.event("GAME_OVER");
        }
    }
}
