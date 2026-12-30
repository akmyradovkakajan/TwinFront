package com.twinfront.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.server.tools.SnapshotAssembler;
import com.twinfront.shared.protocol.Frames;
import org.junit.jupiter.api.Test;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class Stage16PeakServerTest {
    private static void ok(ObjectNode m){assertTrue(m.path("payload").path("accepted").asBoolean(),
            ()->m.path("payload").path("code").asText());}
    private static ObjectNode complete(Student3MatchChecks.Peer p,SnapshotAssembler a)throws Exception{
        var result=new AtomicReference<ObjectNode>();
        p.waitFor("STATE_SNAPSHOT", f->{
            assertEquals(f.path("payload").path("matchTick").asLong(),f.path("serverTick").asLong());
            var s=a.accept(f);if(s==null)return false;result.set(s);return true;
        });return result.get();
    }
    @Test void testServerUsesRealRoomAndDeliversContinuous400UnitSnapshots()throws Exception{
        var service=Stage16PeakServer.rooms("LOK-ASSET-"+"a".repeat(64));
        try(var listen=new ServerSocket(0,4,InetAddress.getLoopbackAddress())){
            Thread.ofVirtual().start(()->{
                try{while(!listen.isClosed()){var s=listen.accept();Thread.ofVirtual().start(()->ServerMain.serve(s,service));}}
                catch(java.io.IOException e){if(!listen.isClosed())throw new java.io.UncheckedIOException(e);}
            });
            try(var a=new Student3MatchChecks.Peer(listen.getLocalPort(),UUID.randomUUID().toString());
                var b=new Student3MatchChecks.Peer(listen.getLocalPort(),UUID.randomUUID().toString())){
                a.create();b.join(a.room);a.faction();
                var f=b.msg("SELECT_FACTION");f.withObject("/payload").put("factionId","BYZANTINE");ok(b.call(f));
                a.ready();b.ready();ok(a.call(a.msg("START_GAME")));
                ok(a.call(a.load(a.event("GAME_LOADING"),true)));
                ok(b.call(b.load(b.event("GAME_LOADING"),true)));
                a.event("GAME_STARTED");b.event("GAME_STARTED");
                var aa=new SnapshotAssembler(a.room);var bb=new SnapshotAssembler(b.room);
                long previous=-1;
                for(int i=0;i<20;i++){
                    var x=complete(a,aa);var y=complete(b,bb);
                    assertEquals(x,y,"Both peers receive identical authoritative state");
                    assertEquals(400,x.path("units").size());
                    assertEquals("IN_GAME",x.path("status").asText());
                    for(var p:x.path("players"))assertEquals(200,p.path("activePopulation").asInt());
                    assertEquals(200,x.path("units").findValuesAsText("ownerPlayerId").stream().filter(a.id::equals).count());
                    assertEquals(200,x.path("units").findValuesAsText("ownerPlayerId").stream().filter(b.id::equals).count());
                    long tick=x.path("matchTick").asLong();
                    if(i==0)assertEquals(16160,tick);
                    if(previous>=0)assertEquals(previous+2,tick);
                    previous=tick;
                }
                ok(a.call(a.msg("SURRENDER")));a.event("GAME_OVER");b.event("GAME_OVER");
                System.out.println("STAGE16 TCP SMOKE PASS: 20 complete consecutive snapshots to each peer, 400 units, official RoomService, terminal result");
            }
        }
    }
    @Test void manifestGuardRejectsTestOnly() {assertThrows(IllegalArgumentException.class,()->Stage16PeakServer.rooms("TEST_ONLY"));}
}
