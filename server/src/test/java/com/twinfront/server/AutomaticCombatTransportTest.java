package com.twinfront.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.twinfront.server.game.AutomaticCombatTransportScenario;
import org.junit.jupiter.api.Test;
import static com.twinfront.server.Student3MatchChecks.*;
import static com.twinfront.server.Student3CombatTransportTest.*;
import static org.junit.jupiter.api.Assertions.*;

class AutomaticCombatTransportTest {
    private static boolean fighting(JsonNode snapshot,String a,String b) {
        var x=unit(snapshot,a);var y=unit(snapshot,b);
        return x.path("hp").asInt()<x.path("maxHp").asInt()
                &&y.path("hp").asInt()<y.path("maxHp").asInt()
                &&"ATTACKING".equals(x.path("state").asText())
                &&"ATTACKING".equals(y.path("state").asText())
                &&b.equals(x.path("targetId").asText())&&a.equals(y.path("targetId").asText());
    }
    @Test void bothPeersSeeAutomaticCombatWithoutAttackCommands() throws Exception {
        var fixture=new AutomaticCombatTransportScenario();
        try(var h=new Harness(30000,60000,fixture.metadata(),fixture::create)){
            var a=h.peer();var b=h.peer();begin(a,b);
            var first=a.event("STATE_SNAPSHOT");
            String x=own(first,a,"units","sultan","unitId"),y=own(first,b,"units","sultan","unitId");
            var frame=fighting(first,x,y)?first:a.waitFor("STATE_SNAPSHOT",m->fighting(m,x,y));
            var other=b.waitFor("STATE_SNAPSHOT",m->m.path("serverTick").asLong()>=frame.path("serverTick").asLong()&&fighting(m,x,y));
            assertTrue(fighting(frame,x,y));assertTrue(fighting(other,x,y));
            assertEquals(a.room,other.path("roomId").asText());
        }
    }

    @Test void bothPeersReceiveIdenticalConfirmedHitsBeforeHpSnapshot() throws Exception {
        var fixture=new AutomaticCombatTransportScenario();
        try(var h=new Harness(30000,60000,fixture.metadata(),fixture::create)){
            var a=h.peer();var b=h.peer();begin(a,b);
            var eventA=a.waitFor("GAME_EVENT",m->"COMBAT_HITS".equals(m.path("payload").path("eventType").asText()));
            var eventB=b.waitFor("GAME_EVENT",m->"COMBAT_HITS".equals(m.path("payload").path("eventType").asText()));
            assertEquals(eventA,eventB);
            long tick=eventA.path("serverTick").asLong();var hits=eventA.path("payload").path("hits");
            assertEquals(2,hits.size());
            var snap=a.waitFor("STATE_SNAPSHOT",m->m.path("serverTick").asLong()>=tick);
            var other=b.waitFor("STATE_SNAPSHOT",m->m.path("serverTick").asLong()>=tick);
            for(var hit:hits){
                assertEquals("sultan",hit.path("sourceType").asText());assertEquals(30,hit.path("damage").asInt());
                String id=hit.path("targetId").asText();
                for(var frame:new JsonNode[]{snap,other}){
                    var unit=unit(frame,id);
                    assertEquals(unit.path("maxHp").asInt()-30,unit.path("hp").asInt());
                }
            }
        }
    }
}
