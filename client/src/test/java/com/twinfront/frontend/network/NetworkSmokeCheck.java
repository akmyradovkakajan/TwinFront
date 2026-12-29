package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.frontend.rendering.LiveSnapshot;
import com.twinfront.shared.protocol.Frames;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Predicate;

/** Manual real-TCP smoke check against the running local server; no JavaFX/GUI. */
public final class NetworkSmokeCheck {
    private static class Peer implements AutoCloseable {
        final BlockingQueue<ObjectNode> inbox=new LinkedBlockingQueue<>();
        final NetworkClient net=new NetworkClient(UUID.randomUUID().toString(),inbox::offer,System.out::println);
        ObjectNode waitFor(String type,Predicate<ObjectNode> condition) throws InterruptedException {
            long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(35);
            while(System.nanoTime()<until){
                ObjectNode n=inbox.poll(100,TimeUnit.MILLISECONDS);
                if(n==null) continue;
                if(type.equals(n.path("type").asText())&&condition.test(n))return n;
                if("ERROR".equals(n.path("type").asText()))throw new AssertionError(n);
            }
            throw new AssertionError("Missing "+type);
        }
        ObjectNode waitFor(String type) throws InterruptedException{return waitFor(type,n->true);}
        void request(String type,ObjectNode p){check(net.request(type,p),"sent "+type);}
        void request(String type){request(type,Frames.JSON.createObjectNode());}
        void state(String type)throws InterruptedException{
            waitFor("ROOM_UPDATE",f->type.equals(f.path("payload").path("state").asText()));
        }
        public void close(){net.close();}
    }
    private static void check(boolean b,String s){if(!b)throw new AssertionError(s);System.out.println("PASS "+s);}
    public static void main(String[] args)throws Exception{
        int port=args.length==0?7777:Integer.parseInt(args[0]);
        try(Peer a=new Peer();Peer b=new Peer()){
            a.net.connect("127.0.0.1",port);b.net.connect("127.0.0.1",port);
            a.waitFor("WELCOME");b.waitFor("WELCOME");check(a.net.isReady()&&b.net.isReady(),"both HELLO/WELCOME");
            a.request("CREATE_ROOM");String code=a.waitFor("ROOM_CREATED").path("roomId").asText();check(code.matches("[1-9][0-9]{5}"),"six digit room code");
            b.request("JOIN_ROOM",Frames.JSON.createObjectNode().put("roomId",code));
            b.waitFor("JOIN_RESULT",f->f.path("payload").path("accepted").asBoolean());
            b.state("WAITING");
            a.request("SELECT_FACTION",Frames.JSON.createObjectNode().put("factionId","OTTOMAN"));
            a.waitFor("ROOM_ACTION_RESULT");b.request("SELECT_FACTION",Frames.JSON.createObjectNode().put("factionId","OTTOMAN"));
            b.waitFor("ROOM_ACTION_RESULT");
            a.request("SET_READY",Frames.JSON.createObjectNode().put("ready",true));a.waitFor("ROOM_ACTION_RESULT");
            b.request("SET_READY",Frames.JSON.createObjectNode().put("ready",true));a.state("READY");check(true,"same faction + both ready");
            a.request("START_GAME");a.waitFor("GAME_STARTED");b.waitFor("GAME_STARTED");
            var sa=LiveSnapshot.from(a.waitFor("STATE_SNAPSHOT").path("payload"),a.net.playerId());
            var sb=LiveSnapshot.from(b.waitFor("STATE_SNAPSHOT").path("payload"),b.net.playerId());
            check(sa.ownSlot()==1&&sb.ownSlot()==2,"authoritative snapshot preserves distinct ownership");
            for(var s:java.util.List.of(sa,sb)){
                check(s.sprites().stream().filter(o->o.category().equals("resources")).count()==120,"all 120 live resource nodes synchronized");
                for(String type:java.util.List.of("wood","stone","food","gold","iron"))
                    check(s.sprites().stream().filter(o->o.category().equals("resources")&&o.type().equals(type)).count()==24,"24 "+type+" nodes synchronized");
            }
            check(sa.entities().stream().anyMatch(e->e.owner().equals(a.net.playerId())&&e.sprite().type().equals("keep")),"own keep exists");
            // Fixed map spawn (Student 4): (19,16) has an unobstructed NE edge.
            var worker=sa.entities().stream().filter(e->e.owner().equals(a.net.playerId())&&e.sprite().type().equals("worker")&&e.sprite().x()==19&&e.sprite().y()==16).findFirst().orElseThrow();
            a.request("MOVE_UNIT",Frames.JSON.createObjectNode().put("unitId",worker.id()).put("targetX",20).put("targetY",15));
            check(a.waitFor("COMMAND_RESULT").path("payload").path("accepted").asBoolean(),"diagonal move accepted");
            for(Peer peer:new Peer[]{a,b}) {
                var arrive=LiveSnapshot.from(peer.waitFor("STATE_SNAPSHOT",f-> {
                    var entity=LiveSnapshot.from(f.path("payload"),peer.net.playerId()).entity(worker.id());
                    return entity!=null&&entity.sprite().x()==20&&entity.sprite().y()==15;
                }).path("payload"),peer.net.playerId()).entity(worker.id());
                check("EAST".equals(arrive.facing()),"diagonal destination synchronized, wire Facing remains EAST");
            }
            var keep=sa.entities().stream().filter(e->e.owner().equals(a.net.playerId())&&e.sprite().type().equals("keep")).findFirst().orElseThrow();
            a.request("TRAIN",Frames.JSON.createObjectNode().put("buildingId",keep.id()).put("unitType","worker"));
            check(a.waitFor("COMMAND_RESULT").path("payload").path("accepted").asBoolean(),"train worker accepted");
            Thread.sleep(6000);
            check(a.net.isReady()&&b.net.isReady(),"connected after heartbeat interval");
            a.request("SURRENDER");var result=b.waitFor("GAME_OVER").path("payload");
            check(b.net.playerId().equals(result.path("winnerPlayerId").asText()),"surrender produces opponent victory");
        }
        System.out.println("NETWORK SMOKE PASS");
    }
}
