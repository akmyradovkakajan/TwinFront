package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.frontend.rendering.LiveSnapshot;
import com.twinfront.shared.protocol.Frames;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;

/**
 * Two real peers and a local TCP relay. Closing the relay's sockets simulates a
 * lost transport without closing the logical client or its in-memory token.
 * Run against the actual Student 3 server; no changes to the server are required.
 */
public final class ReconnectSmokeCheck {
    private static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
        System.out.println("PASS "+label);
    }
    private static final class Peer implements AutoCloseable{
        final BlockingQueue<ObjectNode> inbox=new LinkedBlockingQueue<>();
        final NetworkClient net=new NetworkClient(UUID.randomUUID().toString(),inbox::add,s->{});
        ObjectNode next(String type,Predicate<ObjectNode> p,int seconds)throws Exception{
            long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(seconds);
            while(System.nanoTime()<until){
                var f=inbox.poll(100,TimeUnit.MILLISECONDS);
                if(f!=null&&type.equals(f.path("type").asText())&&p.test(f))return f;
            }
            throw new AssertionError("Timed out: "+type);
        }
        ObjectNode next(String type)throws Exception{return next(type,f->true,12);}
        void send(String type,ObjectNode p){check(net.request(type,p),"sent "+type);}
        void send(String type){send(type,Frames.JSON.createObjectNode());}
        LiveSnapshot full(ObjectNode f){return LiveSnapshot.from(f.path("payload"),net.playerId());}
        public void close(){net.close();}
    }
    private static void waitFor(BooleanSupplier p,int seconds)throws Exception{
        long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(seconds);
        while(!p.getAsBoolean()&&System.nanoTime()<end)Thread.sleep(20);
        if(!p.getAsBoolean())throw new AssertionError("State transition timed out");
    }
    private static void start(Peer a,Peer b,int aPort,int serverPort)throws Exception{
        a.net.connect("127.0.0.1",aPort);b.net.connect("127.0.0.1",serverPort);
        a.next("WELCOME");b.next("WELCOME");
        a.send("CREATE_ROOM");String room=a.next("ROOM_CREATED").path("roomId").asText();
        b.send("JOIN_ROOM",Frames.JSON.createObjectNode().put("roomId",room));b.next("JOIN_RESULT");
        a.send("SELECT_FACTION",Frames.JSON.createObjectNode().put("factionId","OTTOMAN"));a.next("ROOM_ACTION_RESULT");
        b.send("SELECT_FACTION",Frames.JSON.createObjectNode().put("factionId","BYZANTINE"));b.next("ROOM_ACTION_RESULT");
        a.send("SET_READY",Frames.JSON.createObjectNode().put("ready",true));a.next("ROOM_ACTION_RESULT");
        b.send("SET_READY",Frames.JSON.createObjectNode().put("ready",true));
        a.next("ROOM_UPDATE",f->"READY".equals(f.path("payload").path("state").asText()),12);
        a.send("START_GAME");a.next("GAME_STARTED");b.next("GAME_STARTED");
        check(a.full(a.next("STATE_SNAPSHOT")).ownSlot()==1,"match started in original slot");
        b.next("STATE_SNAPSHOT");
    }
    public static void main(String[] args)throws Exception{
        int port=args.length==0?7777:Integer.parseInt(args[0]);
        try(var relay=new ReconnectTestRelay(port);var a=new Peer();var b=new Peer()){
            start(a,b,relay.port(),port);
            String room=a.net.roomId(),id=a.net.playerId();
            var before=a.full(a.next("STATE_SNAPSHOT"));
            for(int i=0;i<2;i++){
                var current=before;
                relay.cut();
                waitFor(a.net::isRecovering,5);
                check(!a.net.request("TRAIN"),"commands blocked while disconnected");
                // The opponent stays in the same match and its authoritative tick advances.
                var advancing=b.next("STATE_SNAPSHOT",f->f.path("payload").path("matchTick").asLong()>current.tick()+10,8);
                check(advancing.path("payload").path("matchTick").asLong()>current.tick(),"server match continues");
                relay.restore();
                var resumed=a.full(a.next("STATE_SNAPSHOT",f->f.path("clientRecovered").asBoolean(),10));
                check(a.net.isReady()&&a.net.playerId().equals(id)&&a.net.roomId().equals(room)
                        &&resumed.ownSlot()==before.ownSlot()&&resumed.ownFaction().equals(before.ownFaction())
                        &&resumed.tick()>before.tick(),"restored same room, ID, faction, slot and newer authoritative tick");
                check(resumed.resources().equals(before.resources())&&resumed.activePopulation()==before.activePopulation()
                        &&resumed.entities().stream().filter(LiveSnapshot.Entity::unit).count()==before.entities().stream().filter(LiveSnapshot.Entity::unit).count(),
                        "same resources and population; no duplicate units on recovery");
                before=resumed;
            }
            a.send("SURRENDER");
            var result=b.next("GAME_OVER").path("payload");
            check(b.net.playerId().equals(result.path("winnerPlayerId").asText()),"normal gameplay command after two recoveries");
        }
        System.out.println("RECONNECT SMOKE PASS");
        if(Arrays.asList(args).contains("--near-deadline")){
            try(var relay=new ReconnectTestRelay(port);var a=new Peer();var b=new Peer()){
                start(a,b,relay.port(),port);long cutAt=System.nanoTime();relay.cut();
                waitFor(a.net::isRecovering,5);
                // Restore the route near the end of the server's 30-second window.
                while(System.nanoTime()-cutAt<28_700_000_000L)Thread.sleep(20);
                relay.restore();
                var restored=a.next("STATE_SNAPSHOT",f->f.path("clientRecovered").asBoolean(),8);
                double sec=(System.nanoTime()-cutAt)/1_000_000_000.0;
                check(a.net.isReady()&&restored.path("payload").path("matchTick").asLong()>0,
                        "near-deadline server recovery (elapsed "+String.format(Locale.ROOT,"%.2f",sec)+" s)");
                a.send("SURRENDER");b.next("GAME_OVER");
            }
            System.out.println("NEAR-DEADLINE SMOKE PASS");
        }
        if(Arrays.asList(args).contains("--timeout")){
            try(var relay=new ReconnectTestRelay(port);var a=new Peer();var b=new Peer()){
                start(a,b,relay.port(),port);long cutAt=System.nanoTime();relay.cut();
                waitFor(a.net::isRecovering,5);
                var result=b.next("GAME_OVER",f->true,38);
                double sec=(System.nanoTime()-cutAt)/1_000_000_000.0;
                check(sec>=29.9&&sec<35&&b.net.playerId().equals(result.path("payload").path("winnerPlayerId").asText()),
                        "server authoritative disconnect timeout (elapsed "+String.format(Locale.ROOT,"%.2f",sec)+" s)");
                waitFor(a.net::isClosed,5);
                check(!a.net.isReady()&&!a.net.isRecovering(),"client retry budget expires without fabricated result");
            }
            System.out.println("TIMEOUT SMOKE PASS");
        }
    }
}
