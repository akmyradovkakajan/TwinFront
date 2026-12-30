package com.twinfront.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.twinfront.server.game.Student3TransportScenario;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.twinfront.server.Student3MatchChecks.*;

/** Student 3：在真实TCP连接上验收Student 2第7–9项的网络同步。 */
class Student3CombatTransportTest {
    static void ok(JsonNode m){assertTrue(m.path("payload").path("accepted").asBoolean(),m.toString());}
    static void reject(JsonNode m,String c){
        assertFalse(m.path("payload").path("accepted").asBoolean(),m.toString());
        assertEquals(c,m.path("payload").path("code").asText(),m.toString());
    }
    static JsonNode entity(JsonNode frame,String collection,String key,String id){
        for(var e:frame.path("payload").path(collection))if(e.path(key).asText().equals(id))return e;
        return MissingNode.getInstance();
    }
    static String own(JsonNode f,Peer p,String collection,String type,String key){
        for(var e:f.path("payload").path(collection))
            if(p.id.equals(e.path("ownerPlayerId").asText())&&type.equals(e.path("type").asText()))return e.path(key).asText();
        throw new AssertionError("Missing "+type);
    }
    static JsonNode unit(JsonNode f,String id){return entity(f,"units","unitId",id);}
    static JsonNode keep(JsonNode f,String id){return entity(f,"buildings","buildingId",id);}
    static ObjectNode garrison(Peer p,String type,String u,String k){
        var f=p.msg(type);f.withObject("/payload").put("commanderId",u).put("keepId",k);return f;
    }
    static ObjectNode attack(Peer p,String u,String target){
        var f=p.msg("ATTACK");f.withObject("/payload").put("unitId",u).put("targetId",target);return f;
    }
    static String begin(Peer a,Peer b)throws Exception{
        a.create();b.join(a.room);a.faction();b.faction();a.ready();b.ready();
        ok(a.call(a.msg("START_GAME")));
        ok(a.call(a.load(a.event("GAME_LOADING"),true)));
        ok(b.call(b.load(b.event("GAME_LOADING"),true)));
        var token=a.event("GAME_STARTED").path("payload").path("reconnectToken").asText();
        b.event("GAME_STARTED");return token;
    }
    static ObjectNode hidden(Peer p,String u,String k)throws Exception{
        var f=p.waitFor("STATE_SNAPSHOT",m->"GARRISONED".equals(unit(m,u).path("state").asText()));
        var row=unit(f,u);assertEquals(k,row.path("garrisonedInBuildingId").asText());
        assertTrue(row.path("position").isNull());assertTrue(row.path("destination").isNull());
        assertTrue(row.path("targetId").isNull());
        assertEquals(u,keep(f,k).path("garrisonedCommanderId").asText());assertEquals(p.room,f.path("roomId").asText());
        return f;
    }
    static ObjectNode exitEvent(Peer p,String u)throws Exception{
        return p.waitFor("GAME_EVENT",m->"COMMANDER_EXITED".equals(m.path("payload").path("eventType").asText())
                &&u.equals(m.path("payload").path("data").path("commanderId").asText()));
    }
    static void exitFields(JsonNode f,String room,String owner,String u,String k,String target,String reason){
        assertEquals(room,f.path("roomId").asText());assertTrue(f.path("serverTick").asLong()>0);
        assertFalse(f.path("eventId").asText().isBlank());
        assertEquals(owner,f.path("payload").path("playerId").asText());
        var d=f.path("payload").path("data");
        assertEquals(u,d.path("commanderId").asText());assertEquals(k,d.path("keepId").asText());
        assertEquals(reason,d.path("reason").asText());
        if(target==null)assertTrue(d.path("targetId").isNull());else assertEquals(target,d.path("targetId").asText());
    }
    static ObjectNode outside(Peer p,String u,String k,long tick)throws Exception{
        var f=p.waitFor("STATE_SNAPSHOT",m->m.path("serverTick").asLong()>=tick
                &&unit(m,u).path("position").isObject()&&unit(m,u).path("garrisonedInBuildingId").isNull());
        assertTrue(keep(f,k).path("garrisonedCommanderId").isNull());return f;
    }
    static Harness scenario(boolean lethal)throws Exception{
        var fixture=new Student3TransportScenario(lethal);
        return new Harness(30000,60000,fixture.metadata(),fixture::create);
    }
    @Test void officialMapReconnectPreservesGarrisonAndRequestReplay()throws Exception{
        try(var h=new Harness(30000)){
            var a=h.peer();var b=h.peer();var token=begin(a,b);
            var initial=a.event("STATE_SNAPSHOT");
            String u=own(initial,a,"units","sultan","unitId"), k=own(initial,a,"buildings","keep","buildingId");
            String enemy=own(initial,b,"units","sultan","unitId");
            var enter=garrison(a,"ENTER_KEEP",u,k);var accepted=a.call(enter);ok(accepted);
            assertEquals(accepted,a.call(enter));
            hidden(a,u,k);hidden(b,u,k);
            var stop=a.msg("STOP");stop.withObject("/payload").put("unitId",u);
            reject(a.call(stop),"INVALID_GARRISON");reject(a.call(attack(a,u,enemy)),"INVALID_GARRISON");
            reject(b.call(attack(b,enemy,u)),"BAD_REQUEST");
            reject(b.call(garrison(b,"EXIT_KEEP",u,k)),"NOT_OWNER");
            var room=a.room;var id=a.id;a.close();
            var down=b.waitFor("GAME_EVENT",m->"PLAYER_DISCONNECTED".equals(m.path("payload").path("eventType").asText()));
            assertEquals(id,down.path("payload").path("playerId").asText());
            var restored=h.peer(id);restored.room=room;
            var re=restored.msg("RECONNECT");re.withObject("/payload").put("reconnectToken",token);
            var result=restored.call(re);ok(result);assertNotEquals(token,result.path("payload").path("reconnectToken").asText());
            hidden(restored,u,k);assertEquals(accepted,restored.call(enter));
            b.waitFor("GAME_EVENT",m->"PLAYER_RECONNECTED".equals(m.path("payload").path("eventType").asText()));
            var exit=garrison(restored,"EXIT_KEEP",u,k);var reply=restored.call(exit);ok(reply);
            var x=exitEvent(restored,u);var y=exitEvent(b,u);assertEquals(x,y);
            exitFields(x,room,id,u,k,null,"MANUAL");
            assertEquals(reply,restored.call(exit));
            outside(restored,u,k,x.path("serverTick").asLong());outside(b,u,k,x.path("serverTick").asLong());
            reject(restored.call(garrison(restored,"EXIT_KEEP",u,k)),"INVALID_GARRISON");
            ok(restored.call(restored.msg("SURRENDER")));assertEquals(restored.event("GAME_OVER"),b.event("GAME_OVER"));
            assertEquals(0,restored.events.stream().filter(m->"COMMANDER_EXITED".equals(m.path("payload").path("eventType").asText())).count());
            assertEquals(0,b.events.stream().filter(m->"COMMANDER_EXITED".equals(m.path("payload").path("eventType").asText())).count());
        }
    }
    @Test void realAutoDefenceAtSixCellsIsBroadcastOnlyInsideItsRoom()throws Exception{
        try(var h=scenario(false)){
            var a=h.peer();var b=h.peer();var c=h.peer();var d=h.peer();
            begin(a,b);begin(c,d);var initial=a.event("STATE_SNAPSHOT");
            String u=own(initial,a,"units","sultan","unitId"),k=own(initial,a,"buildings","keep","buildingId");
            String enemy=own(initial,b,"units","sultan","unitId");
            ok(a.call(garrison(a,"ENTER_KEEP",u,k)));var first=hidden(a,u,k);hidden(b,u,k);
            long start=first.path("serverTick").asLong();
            // 与Student 2的边界测试一致：7格不出堡，6格触发。
            var stable=a.waitFor("STATE_SNAPSHOT",m->m.path("serverTick").asLong()>=start+20);
            assertEquals("GARRISONED",unit(stable,u).path("state").asText());
            var move=b.msg("MOVE_UNIT");move.withObject("/payload").put("unitId",enemy).put("targetX",15).put("targetY",8);
            ok(b.call(move));var x=exitEvent(a,u);var y=exitEvent(b,u);assertEquals(x,y);
            exitFields(x,a.room,a.id,u,k,enemy,"AUTO_DEFEND");
            var after=outside(a,u,k,x.path("serverTick").asLong());outside(b,u,k,x.path("serverTick").asLong());
            assertEquals("ATTACKING",unit(after,u).path("state").asText());
            assertEquals(enemy,unit(after,u).path("targetId").asText());
            ok(c.call(c.msg("SURRENDER")));var over=c.event("GAME_OVER");assertEquals(c.room,over.path("roomId").asText());
            assertEquals(over,d.event("GAME_OVER"));
            for(var p:new Peer[]{c,d})assertTrue(p.events.stream().noneMatch(m->a.room.equals(m.path("roomId").asText())));
            ok(a.call(a.msg("SURRENDER")));a.event("GAME_OVER");b.event("GAME_OVER");
            for(var p:new Peer[]{a,b})assertTrue(p.events.stream().noneMatch(m->"COMMANDER_EXITED".equals(m.path("payload").path("eventType").asText())));
        }
    }
    @Test void mixedAttackResultsAndKeepDestructionReachBothPeers()throws Exception{
        try(var h=scenario(true)){
            var a=h.peer();var b=h.peer();begin(a,b);var initial=a.event("STATE_SNAPSHOT");
            String u=own(initial,a,"units","sultan","unitId"),k=own(initial,a,"buildings","keep","buildingId");
            String enemy=own(initial,b,"units","sultan","unitId"), worker=own(initial,a,"units","worker","unitId");
            ok(a.call(garrison(a,"ENTER_KEEP",u,k)));hidden(a,u,k);hidden(b,u,k);
            var malformed=attack(b,enemy,k);malformed.withObject("/payload").put("targetId",42);reject(b.call(malformed),"BAD_REQUEST");
            reject(b.call(attack(b,enemy,u)),"BAD_REQUEST");
            // 组指令中合法己方单位与非法对手单位分别返回结果；不重复执行。
            var grouped=b.msg("ATTACK");grouped.withObject("/payload").put("targetId",worker).putArray("unitIds").add(enemy).add(u);
            var gr=b.call(grouped);reject(gr,"NOT_OWNER");
            var results=gr.path("payload").path("results");assertEquals(2,results.size());
            assertEquals(enemy,results.get(0).path("unitId").asText());assertTrue(results.get(0).path("accepted").asBoolean());
            assertEquals(u,results.get(1).path("unitId").asText());assertEquals("NOT_OWNER",results.get(1).path("code").asText());
            assertEquals(gr,b.call(grouped));
            ok(b.call(attack(b,enemy,k)));
            for(String type:new String[]{"UNIT_DIED","BUILDING_DESTROYED"}){
                String target=type.equals("UNIT_DIED")?u:k;
                var x=a.waitFor("GAME_EVENT",m->type.equals(m.path("payload").path("eventType").asText())&&target.equals(m.path("payload").path("entityId").asText()));
                var y=b.waitFor("GAME_EVENT",m->type.equals(m.path("payload").path("eventType").asText())&&target.equals(m.path("payload").path("entityId").asText()));
                assertEquals(x,y);
            }
            var finalA=a.waitFor("STATE_SNAPSHOT",m->"FINISHED".equals(m.path("payload").path("status").asText()));
            var finalB=b.waitFor("STATE_SNAPSHOT",m->"FINISHED".equals(m.path("payload").path("status").asText()));
            var over=a.event("GAME_OVER");assertEquals(over,b.event("GAME_OVER"));
            assertEquals("KEEP_DESTROYED",over.path("payload").path("resultReason").asText());
            assertEquals(b.id,over.path("payload").path("winnerPlayerId").asText());
            for(var finalState:new JsonNode[]{finalA,finalB}){
                assertTrue(unit(finalState,u).isMissingNode());assertTrue(keep(finalState,k).isMissingNode());
                assertEquals(over.path("serverTick"),finalState.path("serverTick"));
            }
        }
    }
}
