package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.frontend.assets.AssetManifest;
import com.twinfront.shared.protocol.Frames;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Predicate;

/** Run against a server configured with the current DEVELOPMENT manifest version. */
public final class AssetLoadingSmokeCheck {
    private static class Peer implements AutoCloseable{
        final BlockingQueue<ObjectNode> queue=new LinkedBlockingQueue<>();
        final NetworkClient client=new NetworkClient(UUID.randomUUID().toString(),queue::add,System.out::println,new AssetManifest(),false);
        ObjectNode next(String type,Predicate<ObjectNode> predicate)throws Exception{
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(30);
            while(System.nanoTime()<deadline){
                var f=queue.poll(200,TimeUnit.MILLISECONDS);
                if(f==null)continue;
                if("GAME_STARTED".equals(f.path("type").asText()))throw new AssertionError("Unverified game started");
                if(type.equals(f.path("type").asText())&&predicate.test(f))return f;
            }
            throw new AssertionError("Missing "+type);
        }
        ObjectNode next(String type)throws Exception{return next(type,f->true);}
        void send(String type,ObjectNode p){if(!client.request(type,p))throw new AssertionError(type);}
        void send(String type){send(type,Frames.JSON.createObjectNode());}
        public void close(){client.close();}
    }
    public static void main(String[] args)throws Exception{
        int port=args.length==0?7777:Integer.parseInt(args[0]);
        try(var a=new Peer();var b=new Peer()){
            a.client.connect("127.0.0.1",port);b.client.connect("127.0.0.1",port);
            a.next("WELCOME");b.next("WELCOME");
            a.send("CREATE_ROOM");String room=a.next("ROOM_CREATED").path("roomId").asText();
            b.send("JOIN_ROOM",Frames.JSON.createObjectNode().put("roomId",room));b.next("JOIN_RESULT");
            a.send("SELECT_FACTION",Frames.JSON.createObjectNode().put("factionId","OTTOMAN"));a.next("ROOM_ACTION_RESULT");
            b.send("SELECT_FACTION",Frames.JSON.createObjectNode().put("factionId","BYZANTINE"));b.next("ROOM_ACTION_RESULT");
            a.send("SET_READY",Frames.JSON.createObjectNode().put("ready",true));a.next("ROOM_ACTION_RESULT");
            b.send("SET_READY",Frames.JSON.createObjectNode().put("ready",true));a.next("ROOM_UPDATE",f->"READY".equals(f.path("payload").path("state").asText()));
            a.send("START_GAME");
            for(var peer:new Peer[]{a,b}){
                peer.next("ERROR",f->"LOAD_FAILED".equals(f.path("payload").path("code").asText()));
                var waiting=peer.next("ROOM_UPDATE",f->"WAITING".equals(f.path("payload").path("state").asText()));
                for(var player:waiting.path("payload").path("players"))if(player.path("ready").asBoolean())throw new AssertionError("Ready not cleared");
            }
            System.out.println("PASS strict clients reject development manifest; both receive LOAD_FAILED and WAITING, Ready cleared; no GAME_STARTED");
        }
    }
}
