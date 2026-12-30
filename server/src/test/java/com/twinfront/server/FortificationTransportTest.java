package com.twinfront.server;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.twinfront.server.Student3MatchChecks.*;
import static com.twinfront.server.Student3CombatTransportTest.*;

/** Verify construction angle and gate toggle travel through the actual TCP room service. */
public class FortificationTransportTest {
    @Test void twoPeersReceiveSameFortificationState() throws Exception {
        try(var h=new Harness(30000)){
            var a=h.peer();var b=h.peer();begin(a,b);
            var initial=a.event("STATE_SNAPSHOT");
            String worker=own(initial,a,"units","worker","unitId");
            var build=a.msg("BUILD");
            build.withObject("/payload").put("unitId",worker).put("buildingType","gate")
                    .put("x",20).put("y",16).put("rotationDegrees",90);
            var ack=a.call(build);ok(ack);
            String id=ack.path("payload").path("entityId").asText();
            assertFalse(id.isBlank());
            for(var peer:new Peer[]{a,b}){
                var f=peer.waitFor("STATE_SNAPSHOT",m->keep(m,id).path("complete").asBoolean());
                var row=keep(f,id);
                assertEquals(90,row.path("rotationDegrees").asInt(-1));
                assertFalse(row.path("gateOpen").asBoolean());
            }
            var enemy=b.msg("SET_GATE");
            enemy.withObject("/payload").put("buildingId",id).put("open",true);
            reject(b.call(enemy),"NOT_OWNER");
            for(boolean open:new boolean[]{true,false}){
                var toggle=a.msg("SET_GATE");toggle.withObject("/payload").put("buildingId",id).put("open",open);
                var response=a.call(toggle);ok(response);
                assertEquals(response,a.call(toggle));
                long tick=response.path("serverTick").asLong();
                for(var peer:new Peer[]{a,b}){
                    var f=peer.waitFor("STATE_SNAPSHOT",m->m.path("serverTick").asLong()>=tick
                            &&keep(m,id).path("gateOpen").isBoolean()&&keep(m,id).path("gateOpen").asBoolean()==open);
                    assertEquals(90,keep(f,id).path("rotationDegrees").asInt(-1));
                }
            }
        }
    }
}
