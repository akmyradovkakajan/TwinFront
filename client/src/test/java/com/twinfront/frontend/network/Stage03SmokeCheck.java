package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.frontend.rendering.LiveSnapshot;
import com.twinfront.shared.protocol.Frames;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Predicate;

/** Manual real-TCP smoke check against the running local server; no JavaFX/GUI. */
public final class Stage03SmokeCheck {
    private static class Peer implements AutoCloseable {
        final BlockingQueue<ObjectNode> inbox=new LinkedBlockingQueue<>();
        final NetworkClient net=new NetworkClient(UUID.randomUUID().toString(),inbox::offer,System.out::println);
        ObjectNode waitFor(String type,Predicate<ObjectNode> condition) throws InterruptedException {
            long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(12);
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
            a.waitFor("ROOM_ACTION_RESULT");b.request("SELECT_FACTION",Frames.JSON.createObjectNode().put("factionId","BYZANTINE"));
            b.waitFor("ROOM_ACTION_RESULT");
            a.request("SET_READY",Frames.JSON.createObjectNode().put("ready",true));a.waitFor("ROOM_ACTION_RESULT");
            b.request("SET_READY",Frames.JSON.createObjectNode().put("ready",true));a.state("READY");check(true,"different factions + both ready");
            a.request("START_GAME");a.waitFor("GAME_STARTED");b.waitFor("GAME_STARTED");
            var sa=LiveSnapshot.from(a.waitFor("STATE_SNAPSHOT").path("payload"),a.net.playerId());
            var sb=LiveSnapshot.from(b.waitFor("STATE_SNAPSHOT").path("payload"),b.net.playerId());
            check(sa.ownSlot()==1&&sb.ownSlot()==2,"authoritative snapshot preserves distinct ownership");
            check(sa.entities().stream().anyMatch(e->e.owner().equals(a.net.playerId())&&e.sprite().type().equals("keep")),"own keep exists");
            var workers=sa.entities().stream().filter(e->e.owner().equals(a.net.playerId())&&e.sprite().type().equals("worker")).toList();
            check(workers.size()==2,"two owned workers");
            var worker=workers.getFirst();
            var barracksType=new com.twinfront.frontend.rendering.InteractionRules().buildings("OTTOMAN").stream().filter(o->o.type().equals("barracks")).findFirst().orElseThrow();
            var preview=new com.twinfront.frontend.rendering.InteractionRules().placement(com.twinfront.frontend.rendering.PreviewMap.load(),sa,worker,barracksType,20,16);
            check(preview.valid(),"local construction validation");
            a.request("BUILD",Frames.JSON.createObjectNode().put("unitId",worker.id()).put("buildingType","barracks").put("x",20).put("y",16));
            check(a.waitFor("COMMAND_RESULT").path("payload").path("accepted").asBoolean(),"BUILD accepted");
            var partial=LiveSnapshot.from(a.waitFor("STATE_SNAPSHOT",f->LiveSnapshot.from(f.path("payload"),a.net.playerId()).entities().stream().anyMatch(e->e.sprite().type().equals("barracks"))).path("payload"),a.net.playerId());
            var barracks=partial.entities().stream().filter(e->e.sprite().type().equals("barracks")).findFirst().orElseThrow();
            check(!barracks.complete()&&partial.resources().get("wood")==150&&partial.resources().get("stone")==100,"authoritative build progress and cost");
            a.request("STOP",Frames.JSON.createObjectNode().put("unitId",worker.id()));
            check(a.waitFor("COMMAND_RESULT").path("payload").path("accepted").asBoolean(),"STOP pauses builder");
            a.request("RESUME_BUILD",Frames.JSON.createObjectNode().put("workerId",worker.id()).put("buildingId",barracks.id()));
            check(a.waitFor("COMMAND_RESULT").path("payload").path("accepted").asBoolean(),"RESUME_BUILD accepted");
            var completed=LiveSnapshot.from(a.waitFor("STATE_SNAPSHOT",f->{var e=LiveSnapshot.from(f.path("payload"),a.net.playerId()).entity(barracks.id());return e!=null&&e.complete();}).path("payload"),a.net.playerId());
            check(completed.resources().get("wood")==150&&completed.resources().get("stone")==100,"resumed build did not charge twice");
            a.request("TRAIN",Frames.JSON.createObjectNode().put("buildingId",barracks.id()).put("unitType","swordsman"));
            check(a.waitFor("COMMAND_RESULT").path("payload").path("accepted").asBoolean(),"TRAIN swordsman accepted");
            var training=LiveSnapshot.from(a.waitFor("STATE_SNAPSHOT",f->{var e=LiveSnapshot.from(f.path("payload"),a.net.playerId()).entity(barracks.id());return e!=null&&!e.queue().isEmpty();}).path("payload"),a.net.playerId());
            check(training.reservedPopulation()==1,"authoritative training queue and reservation");
            var group=Frames.JSON.createObjectNode().put("targetX",22).put("targetY",20);
            var ids=group.putArray("unitIds");workers.forEach(e->ids.add(e.id()));
            a.request("MOVE_UNIT",group);
            var moved=a.waitFor("COMMAND_RESULT").path("payload");
            check(moved.path("accepted").asBoolean()&&moved.path("results").size()==2,"group move accepted for both IDs");
            var stop=Frames.JSON.createObjectNode();var stopIds=stop.putArray("unitIds");workers.forEach(e->stopIds.add(e.id()));
            a.request("STOP",stop);check(a.waitFor("COMMAND_RESULT").path("payload").path("accepted").asBoolean(),"group STOP accepted");
            a.request("SURRENDER");check(b.net.playerId().equals(b.waitFor("GAME_OVER").path("payload").path("winnerPlayerId").asText()),"authoritative opponent victory");
        }
        System.out.println("STAGE03 TCP SMOKE PASS");
    }
}
