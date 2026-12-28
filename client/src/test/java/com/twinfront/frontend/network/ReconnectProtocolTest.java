package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.frontend.assets.AssetManifest;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;
import static org.junit.jupiter.api.Assertions.*;

class ReconnectProtocolTest {
    static String token(int b){byte[] bytes=new byte[32];Arrays.fill(bytes,(byte)b);return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);}
    static final String ROOM="123456", FIRST=token(1), SECOND=token(2);
    @Test void localBudgetUsesMonotonicTimeAndNeverExtendsBeforeRecovery(){
        var w=new ReconnectWindow();long now=1_000_000;
        w.start(now);
        assertEquals(30,w.remainingSeconds(now));
        w.start(now+10_000_000_000L);
        assertEquals(1,w.remainingSeconds(now+29_500_000_000L));
        assertFalse(w.expired(now+29_999_999_999L));
        assertTrue(w.expired(now+30_000_000_000L));
        w.clear();assertFalse(w.active());w.start(now+45_000_000_000L);
        assertEquals(30,w.remainingSeconds(now+45_000_000_000L));
    }
    @Test void opponentStatusOnlyUsesAuthoritativeBoolean(){
        var o=new OpponentConnection();
        var players=Frames.JSON.createArrayNode();
        players.addObject().put("playerId","self").put("connected",true);
        players.addObject().put("playerId","enemy");
        assertFalse(o.update(players,"self"));assertEquals(OpponentConnection.Status.UNKNOWN,o.status());
        ((ObjectNode)players.get(1)).put("connected",false);
        assertTrue(o.update(players,"self"));assertEquals(OpponentConnection.Status.DISCONNECTED,o.status());
        ((ObjectNode)players.get(1)).put("connected",true);
        assertTrue(o.update(players,"self"));assertEquals(OpponentConnection.Status.CONNECTED,o.status());
        assertFalse(o.update(players,"unrelated"));
        o.clear();assertEquals(OpponentConnection.Status.UNKNOWN,o.status());
    }
    @Test void rotatesTokenWaitsForFullSnapshotAndStopsOnInvalidToken()throws Exception{
        String id=UUID.randomUUID().toString(),other=UUID.randomUUID().toString();
        var frames=new LinkedBlockingQueue<ObjectNode>();
        var statuses=new CopyOnWriteArrayList<String>();
        try(var listener=new ServerSocket(0,1,InetAddress.getLoopbackAddress());
            var network=new NetworkClient(id,frames::add,statuses::add,new AssetManifest(),true)){
            listener.setSoTimeout(7000);
            network.connect(listener.getInetAddress().getHostAddress(),listener.getLocalPort());
            try(var peer=new Peer(listener.accept())){
                var hello=peer.hello(id);peer.send(response(hello,"WELCOME"));
                expect(frames,"WELCOME");
                assertTrue(network.request("CREATE_ROOM"));
                peer.send(response(peer.read(),"ROOM_CREATED").put("roomId",ROOM));
                expect(frames,"ROOM_CREATED");
                var loading=event("GAME_LOADING","loading");
                var meta=OfficialMatchMetadata.loadDefault();
                loading.withObject("/payload").put("loadingId",UUID.randomUUID().toString())
                        .put("mapId",meta.mapId()).put("mapVersion",meta.mapVersion()).put("mapHash",meta.mapHash())
                        .put("balanceVersion",meta.balanceVersion()).put("assetManifestVersion",new AssetManifest().localVersion());
                peer.send(loading);
                var loaded=peer.read();
                assertEquals("LOAD_READY",loaded.path("type").asText());
                assertTrue(loaded.path("payload").path("success").asBoolean());
                assertTrue(expect(frames,"GAME_LOADING").path("clientLoadingAccepted").asBoolean());
                peer.send(response(loaded,"ROOM_ACTION_RESULT").put("roomId",ROOM));
                expect(frames,"ROOM_ACTION_RESULT");
                var start=event("GAME_STARTED","s");
                start.set("payload",loading.path("payload").deepCopy());
                start.withObject("/payload").put("slot",1).put("reconnectToken",FIRST);
                peer.send(start);
                var started=expect(frames,"GAME_STARTED");
                assertFalse(started.path("payload").has("reconnectToken"));
                peer.send(snapshot(id,other,10,"a"));
                assertEquals(10,expect(frames,"STATE_SNAPSHOT").path("payload").path("matchTick").asInt());
                // A command without an acknowledgement must not be replayed after reconnect.
                assertTrue(network.request("TRAIN",Frames.JSON.createObjectNode().put("buildingId","1")));
                assertEquals("TRAIN",peer.read().path("type").asText());
            }
            waitUntil(()->network.isRecovering());
            assertFalse(network.request("MOVE_UNIT"));
            try(var peer=new Peer(listener.accept())){
                peer.send(response(peer.hello(id),"WELCOME"));
                var req=peer.read();
                assertEquals("RECONNECT",req.path("type").asText());assertEquals(id,req.path("playerId").asText());
                assertEquals(ROOM,req.path("roomId").asText());assertEquals(FIRST,req.path("payload").path("reconnectToken").asText());
                ObjectNode reply=response(req,"RECONNECT_RESULT").put("roomId",ROOM);
                reply.withObject("/payload").put("accepted",true).put("slot",1).put("code","OK").put("reconnectToken",SECOND);
                peer.send(reply);
                waitUntil(()->network.state()==NetworkClient.State.RESYNCING);
                assertFalse(network.isReady());assertFalse(network.request("TRAIN"));
                peer.send(snapshot(id,other,9,"stale"));
                assertNull(frames.poll(200,TimeUnit.MILLISECONDS));
                var p0=snapshot(id,other,10,"part-0");var p1=snapshot(id,other,10,"part-1");
                p0.withObject("/payload").put("snapshotId","same-snap").put("partCount",2).put("partIndex",0);
                p1.withObject("/payload").put("snapshotId","same-snap").put("partCount",2).put("partIndex",1);
                p1.withObject("/payload").putArray("players");
                peer.send(p0);assertNull(frames.poll(200,TimeUnit.MILLISECONDS));assertFalse(network.isReady());
                peer.send(p1);
                var restored=expect(frames,"STATE_SNAPSHOT");
                assertTrue(restored.path("clientRecovered").asBoolean());
                assertEquals(10,restored.path("payload").path("matchTick").asInt());assertTrue(network.isReady());
                assertEquals(ROOM,network.roomId());
                assertTrue(network.request("STOP"));
                var stop=peer.read();assertEquals("STOP",stop.path("type").asText());
                peer.send(response(stop,"COMMAND_RESULT").put("roomId",ROOM));
                expect(frames,"COMMAND_RESULT");
            }
            waitUntil(()->network.isRecovering());
            try(var peer=new Peer(listener.accept())){
                peer.send(response(peer.hello(id),"WELCOME"));
                var req=peer.read();
                assertEquals("RECONNECT",req.path("type").asText());
                assertEquals(SECOND,req.path("payload").path("reconnectToken").asText());
                var deny=response(req,"RECONNECT_RESULT").put("roomId",ROOM);
                deny.withObject("/payload").put("accepted",false).put("code","TOKEN_INVALID");
                peer.send(deny);
                waitUntil(network::isClosed);
                waitUntil(()->statuses.stream().anyMatch(s->s.contains("TOKEN_INVALID")));
                assertFalse(network.isReady());assertFalse(network.request("SURRENDER"));
                assertTrue(statuses.stream().noneMatch(s->s.contains(FIRST)||s.contains(SECOND)));
                assertTrue(frames.stream().noneMatch(f->f.toString().contains(FIRST)||f.toString().contains(SECOND)));
            }
        }
    }
    @Test void lobbyDisconnectDoesNotEnterReconnectWindow()throws Exception{
        String id=UUID.randomUUID().toString();
        var frames=new LinkedBlockingQueue<ObjectNode>();
        try(var l=new ServerSocket(0,1,InetAddress.getLoopbackAddress());
            var net=new NetworkClient(id,frames::add,s->{})){
            l.setSoTimeout(4000);net.connect(l.getInetAddress().getHostAddress(),l.getLocalPort());
            try(var p=new Peer(l.accept())){
                p.send(response(p.hello(id),"WELCOME"));expect(frames,"WELCOME");
            }
            waitUntil(net::isClosed);assertFalse(net.isRecovering());
            l.setSoTimeout(1100);assertThrows(SocketTimeoutException.class,l::accept);
        }
    }
    static void waitUntil(BooleanSupplier condition)throws Exception{
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(7);
        while(!condition.getAsBoolean()&&System.nanoTime()<end)Thread.sleep(10);
        assertTrue(condition.getAsBoolean());
    }
    static ObjectNode expect(BlockingQueue<ObjectNode> q,String type)throws Exception{
        var f=q.poll(28,TimeUnit.SECONDS);assertNotNull(f,"Expected "+type);
        assertEquals(type,f.path("type").asText());return f;
    }
    static ObjectNode response(ObjectNode req,String type){return Frames.message(type).put("requestId",req.path("requestId").asText()).put("playerId",req.path("playerId").asText());}
    static ObjectNode event(String type,String eventId){return Frames.message(type).put("roomId",ROOM).put("eventId",eventId);}
    static ObjectNode snapshot(String id,String other,long tick,String eid)throws Exception{
        var meta=OfficialMatchMetadata.loadDefault();
        ObjectNode f=event("STATE_SNAPSHOT",eid).put("serverTick",tick);
        var p=f.withObject("/payload");
        p.put("matchTick",tick).put("mapId",meta.mapId()).put("mapVersion",meta.mapVersion())
                .put("mapHash",meta.mapHash()).put("balanceVersion",meta.balanceVersion()).put("width",meta.width()).put("height",meta.height());
        var players=p.putArray("players");
        players.addObject().put("playerId",id).put("slot",1);
        players.addObject().put("playerId",other).put("slot",2);
        p.putArray("units");p.putArray("buildings");p.putArray("resourceNodes");
        return f;
    }
    static final class Peer implements AutoCloseable{
        final Socket s;final DataInputStream in;final DataOutputStream out;
        Peer(Socket s)throws IOException{this.s=s;s.setSoTimeout(28000);in=new DataInputStream(s.getInputStream());out=new DataOutputStream(s.getOutputStream());}
        ObjectNode read()throws IOException{
            while(true){
                var f=Frames.read(in);
                if("PING".equals(f.path("type").asText())){
                    send(response(f,"PONG"));continue;
                }
                return f;
            }
        }
        void send(ObjectNode f)throws IOException{Frames.write(out,f);}
        ObjectNode hello(String id)throws IOException{var f=read();assertEquals("HELLO",f.path("type").asText());assertEquals(id,f.path("playerId").asText());return f;}
        public void close()throws IOException{s.close();}
    }
}
