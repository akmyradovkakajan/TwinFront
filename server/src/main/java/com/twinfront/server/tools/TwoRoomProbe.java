package com.twinfront.server.tools;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;

/** 仅供测试：真实TCP四客户端、两房间；60秒采样、MOVE P95、完整快照及隔离。
 * 不代替正式JavaFX、400单位峰值、两台公网客户端验收。 */
public final class TwoRoomProbe {
    private static final long SECOND=1_000_000_000L;
    private static void check(boolean b,String message){if(!b)throw new IllegalStateException(message);}
    private record Sample(long tick,long snapshots,long time,int units,int maxFrame){}
    private static final class Peer implements AutoCloseable {
        final String id=UUID.randomUUID().toString();
        final Socket socket=new Socket();
        final DataInputStream in;
        final DataOutputStream out;
        final Map<String,CompletableFuture<ObjectNode>> replies=new ConcurrentHashMap<>();
        final BlockingQueue<ObjectNode> events=new LinkedBlockingQueue<>();
        final AtomicReference<Sample> sample=new AtomicReference<>();
        volatile String room;
        volatile SnapshotAssembler assembler;
        volatile Throwable error;
        volatile boolean closing;
        volatile int maxFrame;
        volatile String worker;
        volatile int x,y;
        long lastTick=-1,count=0;
        Peer(String host,int port)throws Exception{
            socket.connect(new InetSocketAddress(host,port),5000);socket.setTcpNoDelay(true);socket.setSoTimeout(20000);
            in=new DataInputStream(socket.getInputStream());out=new DataOutputStream(socket.getOutputStream());
            Thread.ofVirtual().start(this::read);
            var hello=Frames.JSON.createObjectNode().put("clientVersion",Frames.APP_VERSION);
            check("WELCOME".equals(call("HELLO",hello).path("type").asText()),"HELLO rejected");
        }
        synchronized void write(ObjectNode m)throws IOException{Frames.write(out,m);}
        void read(){
            try{
                while(!closing){
                    var m=Frames.read(in);
                    String type=m.path("type").asText(), req=m.path("requestId").asText();
                    if("PING".equals(type)){
                        write(Frames.message("PONG").put("playerId",id).put("requestId",req));continue;
                    }
                    if(m.has("requestId")){
                        var f=replies.get(req);if(f!=null){
                            if("ROOM_CREATED".equals(type)) enter(m.path("roomId").asText());
                            f.complete(m);
                        }continue;
                    }
                    if(m.has("roomId")&&!m.path("roomId").asText().equals(room))throw new IOException("Cross-room event");
                    if("STATE_SNAPSHOT".equals(type)){
                        maxFrame=Math.max(maxFrame,Frames.JSON.writeValueAsBytes(m).length);
                        var complete=assembler==null?null:assembler.accept(m);
                        if(complete!=null){
                            long tick=complete.path("matchTick").asLong();
                            if(lastTick>=0 && tick!=lastTick+2 && !"FINISHED".equals(complete.path("status").asText()))
                                throw new IOException("Missing or non-consecutive snapshot: "+lastTick+" -> "+tick);
                            lastTick=tick;count++;
                            if(worker==null)for(var unit:complete.path("units"))
                                if(id.equals(unit.path("ownerPlayerId").asText())&&"worker".equals(unit.path("type").asText())){
                                    x=unit.path("position").path("x").asInt();y=unit.path("position").path("y").asInt();
                                    worker=unit.path("unitId").asText();break;
                                }
                            sample.set(new Sample(tick,count,System.nanoTime(),complete.path("units").size(),maxFrame));
                        }
                    }else events.add(m);
                }
            }catch(Exception ex){if(!closing){error=ex;replies.values().forEach(f->f.completeExceptionally(ex));}}
        }
        ObjectNode call(String type,ObjectNode p)throws Exception{
            if(error!=null)throw new IOException("Peer read failed",error);
            String req=UUID.randomUUID().toString();
            var m=Frames.message(type).put("playerId",id).put("requestId",req);m.set("payload",p);
            if(room!=null && !Set.of("HELLO","CREATE_ROOM").contains(type))m.put("roomId",room);
            var f=new CompletableFuture<ObjectNode>();replies.put(req,f);
            try{write(m);return f.get(5,TimeUnit.SECONDS);}finally{replies.remove(req);}
        }
        ObjectNode await(String type)throws Exception{
            long until=System.nanoTime()+10*SECOND;
            while(System.nanoTime()<until){if(error!=null)throw new IOException("Peer read failed",error);
                var m=events.poll(200,TimeUnit.MILLISECONDS);if(m!=null&&type.equals(m.path("type").asText()))return m;}
            throw new IOException("Missing event "+type);
        }
        void enter(String room){this.room=room;this.assembler=new SnapshotAssembler(room);}
        void ok(String type,ObjectNode data)throws Exception{
            var result=call(type,data);
            check(result.path("payload").path("accepted").asBoolean(),"Rejected "+type+" "+result.path("payload").path("code").asText());
        }
        Sample current()throws IOException{
            if(error!=null)throw new IOException("Peer read failed",error);
            return sample.get();
        }
        @Override public void close()throws IOException{closing=true;socket.close();}
    }
    private static ObjectNode empty(){return Frames.JSON.createObjectNode();}
    private static void start(Peer a,Peer b,OfficialMatchMetadata local)throws Exception{
        // ROOM_CREATED can be followed immediately by ROOM_UPDATE; set room from reply in reader before it.
        var created=a.call("CREATE_ROOM",empty());check("ROOM_CREATED".equals(created.path("type").asText()),"Create failed");
        String room=created.path("roomId").asText();b.enter(room);b.ok("JOIN_ROOM",empty());
        for(Peer p:List.of(a,b)){p.ok("SELECT_FACTION",empty().put("factionId","OTTOMAN"));}
        for(Peer p:List.of(a,b)){p.ok("SET_READY",empty().put("ready",true));}
        a.ok("START_GAME",empty());
        for(Peer p:List.of(a,b)){
            var load=p.await("GAME_LOADING").withObject("/payload").deepCopy();
            check(local.mapHash().equals(load.path("mapHash").asText())&&local.mapVersion().equals(load.path("mapVersion").asText())
                    &&local.balanceVersion().equals(load.path("balanceVersion").asText()),"Version mismatch");
            String expected=System.getenv("SERVER_ASSET_MANIFEST_VERSION");
            check(expected!=null && expected.matches("LOK-ASSET-[0-9a-f]{64}") && expected.equals(load.path("assetManifestVersion").asText()) && local.mapId().equals(load.path("mapId").asText()),"Expected matching official manifest version (console network test only) and map");
            p.ok("LOAD_READY",load.put("success",true));
        }
        a.await("GAME_STARTED");b.await("GAME_STARTED");
    }
    private static void finish(Peer a,Peer b)throws Exception{
        a.ok("SURRENDER",empty());
        for(Peer p:List.of(a,b)){var m=p.await("GAME_OVER");
            check(b.id.equals(m.path("payload").path("winnerPlayerId").asText()),"Incorrect winner");}
        a.ok("LEAVE_ROOM",empty());b.ok("LEAVE_ROOM",empty());
    }
    public static void main(String[] args)throws Exception{
        if(args.length<2||args.length>3)throw new IllegalArgumentException("Usage: TwoRoomProbe HOST PORT [P95_LIMIT_MS]");
        String host=args[0];int port=Integer.parseInt(args[1]);
        double limit=args.length==3?Double.parseDouble(args[2]):200;
        check(Double.isFinite(limit)&&limit>0,"Invalid latency limit");
        var local=OfficialMatchMetadata.loadDefault();
        try(Peer a=new Peer(host,port);Peer b=new Peer(host,port);Peer c=new Peer(host,port);Peer d=new Peer(host,port)){
            start(a,b,local);start(c,d,local);
            check(!a.room.equals(c.room),"Duplicate rooms");
            try(Peer extra=new Peer(host,port)){
                extra.enter(a.room);
                var denied=extra.call("JOIN_ROOM",empty());
                check("ROOM_FULL".equals(denied.path("payload").path("code").asText()),"Third player was not rejected");
            }
            List<Peer> all=List.of(a,b,c,d);
            long readyBy=System.nanoTime()+5*SECOND;
            while(all.stream().anyMatch(p->p.worker==null)&&System.nanoTime()<readyBy)Thread.sleep(20);
            List<Sample> initial=new ArrayList<>();
            for(Peer p:all){check(p.worker!=null,"No worker in initial snapshot");initial.add(p.current());}
            var latencies=new ArrayList<Double>();
            long begin=System.nanoTime(),end=begin+60*SECOND,next=begin;
            int cycle=0;
            while(System.nanoTime()<end){
                if(System.nanoTime()>=next && cycle<30){
                    for(Peer p:all){
                        // 正式地图已知开局工人位置；朝远离Keep方向交替移动一格。
                        int dx=p.x<80?1:-1;
                        var move=empty().put("unitId",p.worker).put("targetX",p.x+(cycle%2==0?dx:0)).put("targetY",p.y);
                        long sent=System.nanoTime();p.ok("MOVE_UNIT",move);
                        latencies.add((System.nanoTime()-sent)/1_000_000.0);
                    }
                    cycle++;next=begin+cycle*2*SECOND;
                }
                Thread.sleep(10);
            }
            Collections.sort(latencies);
            check(latencies.size()>=100,"Fewer than 100 legal MOVE samples");
            double p95=latencies.get((int)Math.ceil(.95*latencies.size())-1);
            System.out.printf(Locale.ROOT,"Environment host=%s port=%d; duration=%.3fs; legal MOVE samples=%d; P95=%.2fms%n",
                    host,port,(System.nanoTime()-begin)/(double)SECOND,latencies.size(),p95);
            boolean rates=true;
            for(int i=0;i<all.size();i++){
                var first=initial.get(i);var last=all.get(i).current();
                double seconds=(last.time()-first.time())/(double)SECOND;
                double ticks=(last.tick()-first.tick())/seconds, snapshots=(last.snapshots()-first.snapshots())/seconds;
                rates &= ticks>=19 && ticks<=21 && snapshots>=9.5 && snapshots<=10.5;
                System.out.printf(Locale.ROOT,"Room %d slot %d: tick=%.3fHz snapshot=%.3fHz units=%d maxFrame=%d bytes%n",
                        i/2+1,i%2+1,ticks,snapshots,last.units(),last.maxFrame());
            }
            finish(a,b);long before=c.current().tick();Thread.sleep(450);
            check(c.current().tick()>before,"Other room stopped after first room finished");
            finish(c,d);
            System.out.println("PASS room capacity, 4 clients, 2 isolated matches, valid moves, snapshot continuity, two results");
            System.out.println("Tick/snapshot target "+(rates?"PASS":"FAIL")+"; LAN P95<=200ms "+(p95<=200?"PASS":"FAIL")+
                    "; cloud P95<=500ms numerical target "+(p95<=500?"PASS":"FAIL")+" (network environment must be recorded)");
            check(rates,"Tick/snapshot target missed");
            check(p95<=limit,"Configured P95 limit missed: "+limit+" ms");
        }
    }
}
