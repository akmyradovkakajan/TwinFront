package com.twinfront.server;

import org.junit.jupiter.api.Test;
import static com.twinfront.server.Student3MatchChecks.*;
import static com.twinfront.server.Student3CombatTransportTest.*;
import static org.junit.jupiter.api.Assertions.*;

class MatchStatisticsTransportTest{
    @Test void terminalSnapshotAndGameOverContainIdenticalStatisticsForBothPeers()throws Exception{
        try(var h=new Harness(30000)){
            var a=h.peer();var b=h.peer();begin(a,b);a.event("STATE_SNAPSHOT");b.event("STATE_SNAPSHOT");
            ok(a.call(a.msg("SURRENDER")));
            var sa=a.waitFor("STATE_SNAPSHOT",m->m.path("payload").path("outcome").isObject());
            var sb=b.waitFor("STATE_SNAPSHOT",m->m.path("payload").path("outcome").isObject());
            var oa=a.event("GAME_OVER").path("payload");var ob=b.event("GAME_OVER").path("payload");
            assertEquals(oa,ob);assertEquals(oa,sa.path("payload").path("outcome"));assertEquals(oa,sb.path("payload").path("outcome"));
            var stats=oa.path("statistics");assertEquals(2,stats.size());
            assertEquals(a.id,stats.get(0).path("playerId").asText());
            assertEquals(b.id,stats.get(1).path("playerId").asText());
            assertEquals(3,stats.get(0).path("unitsRemaining").asInt());
            assertEquals(0,stats.get(0).path("damageDealt").asLong());
            assertEquals(5,stats.get(0).path("gathered").size());
            assertEquals(5,stats.get(0).path("finalResources").size());
        }
    }
}
