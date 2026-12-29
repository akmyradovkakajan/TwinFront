package com.twinfront.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.jupiter.api.Assertions.*;
import com.twinfront.server.Student3MatchChecks.Peer;

/** FR-066/AC-21, real loopback TCP; shortened retention only in test harness. */
class RoomRetentionTcpTest {
    static final class Harness implements AutoCloseable {
        final RoomService service;
        final ServerSocket listener=new ServerSocket(0,50,InetAddress.getLoopbackAddress());
        final List<Peer> peers=new ArrayList<>();
        Harness(long retentionMillis)throws Exception{
            service=new RoomService(OfficialMatchMetadata.loadDefault(),"TEST_ONLY",
                    TimeUnit.SECONDS.toNanos(30),TimeUnit.MILLISECONDS.toNanos(retentionMillis));
            Thread.ofVirtual().start(()->{
                try{while(!listener.isClosed()){
                    Socket socket=listener.accept();
                    Thread.ofVirtual().start(()->ServerMain.serve(socket,service));
                }}catch(IOException ex){if(!listener.isClosed())throw new UncheckedIOException(ex);}
            });
        }
        Peer peer()throws Exception{
            Peer p=new Peer(listener.getLocalPort(), UUID.randomUUID().toString());
            peers.add(p); return p;
        }
        // Inspect registry under the same lock: non-joinable is not enough to prove data release.
        boolean retained(String id)throws Exception{
            synchronized(service){
                var field=RoomService.class.getDeclaredField("rooms");field.setAccessible(true);
                return ((Map<?,?>)field.get(service)).containsKey(id);
            }
        }
        void awaitReleased(String id)throws Exception{
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(4);
            while(retained(id)&&System.nanoTime()<deadline)Thread.sleep(10);
            assertFalse(retained(id),"Room data must actually be removed");
        }
        public void close()throws IOException{for(Peer p:peers)p.close();listener.close();}
    }
    static void ok(ObjectNode m){assertTrue(m.path("payload").path("accepted").asBoolean(),m.toString());}
    static void begin(Peer a,Peer b)throws Exception{
        a.create(); b.join(a.room); a.faction(); b.faction(); a.ready(); b.ready();
        ok(a.call(a.msg("START_GAME")));
        ok(a.call(a.load(a.event("GAME_LOADING"),true)));
        ok(b.call(b.load(b.event("GAME_LOADING"),true)));
        a.event("GAME_STARTED"); b.event("GAME_STARTED");
    }
    static void finish(Peer a,Peer b)throws Exception{
        ok(a.call(a.msg("SURRENDER")));
        for(Peer p:List.of(a,b)){
            ObjectNode over=p.event("GAME_OVER");
            assertEquals(b.id,over.path("payload").path("winnerPlayerId").asText());
        }
    }
    static void leave(Peer p)throws Exception{ok(p.call(p.msg("LEAVE_ROOM")));p.room=null;}
    static void notJoinable(Peer p,String id)throws Exception{
        p.room=id;
        ObjectNode reply=p.call(p.msg("JOIN_ROOM"));
        assertEquals("ROOM_NOT_FOUND",reply.path("payload").path("code").asText());
        p.room=null;
    }
    @Test void firstLeaveKeepsResultAndOldRoomCannotResetNewRoom()throws Exception{
        try(Harness h=new Harness(60000)){
            Peer a=h.peer(),b=h.peer();begin(a,b);String old=a.room;finish(a,b);
            leave(a);assertTrue(h.retained(old));
            a.create();String fresh=a.room;assertNotEquals(old,fresh);
            assertEquals("MATCH_ENDED",b.call(b.msg("STOP")).path("payload").path("code").asText());
            leave(b);h.awaitReleased(old);assertTrue(h.retained(fresh));
            Peer c=h.peer();notJoinable(c,old);c.join(fresh);a.faction();
        }
    }
    @Test void automaticExpirationNotifiesBothAndRemovesRoom()throws Exception{
        try(Harness h=new Harness(1200)){
            Peer a=h.peer(),b=h.peer();begin(a,b);String old=a.room;finish(a,b);
            assertTrue(h.retained(old));
            for(Peer p:List.of(a,b)){
                p.waitFor("ROOM_UPDATE",m->"CLOSED".equals(m.path("payload").path("state").asText()));
                p.room=null;
            }
            h.awaitReleased(old);notJoinable(a,old);a.create();
        }
    }
    @Test void disconnectIsNotConfirmationAndOtherRoomUnaffected()throws Exception{
        try(Harness h=new Harness(2000)){
            Peer a=h.peer(),b=h.peer(),c=h.peer(),d=h.peer();
            begin(a,b);begin(c,d);String old=a.room,other=c.room;finish(a,b);
            a.close();leave(b);assertTrue(h.retained(old));
            h.awaitReleased(old);assertTrue(h.retained(other));
            finish(c,d);leave(c);leave(d);h.awaitReleased(other);
        }
    }
    @Test void threeConsecutiveMatchesOnOneServer()throws Exception{
        try(Harness h=new Harness(60000)){
            Set<String> codes=new HashSet<>();
            for(int i=0;i<3;i++){
                Peer a=h.peer(),b=h.peer();begin(a,b);String old=a.room;
                assertTrue(codes.add(old));finish(a,b);leave(a);leave(b);h.awaitReleased(old);
                a.close();b.close();
            }
        }
    }
}
