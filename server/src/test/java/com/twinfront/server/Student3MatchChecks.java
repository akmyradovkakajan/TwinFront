package com.twinfront.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

/** 真实本地TCP：独立控制台集成测试，不依赖正式JavaFX素材。 */
public final class Student3MatchChecks {
    private static void require(boolean condition,String msg){if(!condition)throw new AssertionError(msg);}
    private static ObjectNode payload(ObjectNode m){return m.withObject("/payload");}
    private static String code(ObjectNode m){return m.path("payload").path("code").asText();}
    private static void ok(ObjectNode m){require(m.path("payload").path("accepted").asBoolean(),"Expected accepted: "+m.path("type").asText()+" "+code(m));}
    private static void code(ObjectNode m,String expected){require(expected.equals(code(m)),"Expected "+expected+" got "+code(m));}
    static final class Harness implements AutoCloseable {
        final RoomService rooms;
        final ServerSocket listener=new ServerSocket(0,50,InetAddress.getLoopbackAddress());
        final List<Peer> peers=new ArrayList<>();
        Harness(long millis)throws Exception{
            this(millis, TimeUnit.NANOSECONDS.toMillis(com.twinfront.server.lifecycle.RoomRetention.DEFAULT_RETENTION_NANOS));
        }
        Harness(long millis,long retentionMillis)throws Exception{
            this(millis,retentionMillis,OfficialMatchMetadata.loadDefault(),
                    com.twinfront.server.game.GameEngine::createDefault);
        }
        Harness(long millis,long retentionMillis,OfficialMatchMetadata metadata,RoomService.EngineFactory engineFactory)throws Exception{
            rooms=new RoomService(metadata,"TEST_ONLY",TimeUnit.MILLISECONDS.toNanos(millis),
                    TimeUnit.MILLISECONDS.toNanos(retentionMillis),engineFactory);
            Thread.ofVirtual().start(()->{try{while(!listener.isClosed()){
                Socket s=listener.accept();Thread.ofVirtual().start(()->ServerMain.serve(s,rooms));
            }}catch(IOException e){if(!listener.isClosed())throw new UncheckedIOException(e);}});
        }
        Peer peer()throws Exception{return peer(UUID.randomUUID().toString());}
        Peer peer(String id)throws Exception{Peer p=new Peer(listener.getLocalPort(),id);peers.add(p);return p;}
        public void close()throws IOException{for(Peer p:peers)p.close();listener.close();}
    }
    static final class Peer implements AutoCloseable {
        final String id; final Socket socket;
        final DataInputStream in;final DataOutputStream out;
        final List<ObjectNode> events=new ArrayList<>();
        String room;
        Peer(int port,String id)throws Exception{
            this.id=id;socket=new Socket(InetAddress.getLoopbackAddress(),port);
            socket.setSoTimeout(4000);socket.setTcpNoDelay(true);
            in=new DataInputStream(socket.getInputStream());out=new DataOutputStream(socket.getOutputStream());
            ObjectNode m=msg("HELLO");payload(m).put("clientVersion",Frames.APP_VERSION);
            require(call(m).path("type").asText().equals("WELCOME"),"WELCOME");
        }
        ObjectNode msg(String type){ObjectNode m=Frames.message(type).put("requestId",UUID.randomUUID().toString()).put("playerId",id);
            if(room!=null)m.put("roomId",room);return m;}
        ObjectNode read()throws IOException{
            while(true){ObjectNode m=Frames.read(in);
                if(!m.path("type").asText().equals("PING"))return m;
                Frames.write(out,Frames.message("PONG").put("playerId",id).put("requestId",m.path("requestId").asText()));
            }
        }
        ObjectNode call(ObjectNode m)throws Exception{
            Frames.write(out,m);while(true){ObjectNode r=read();
                if(m.path("requestId").asText().equals(r.path("requestId").asText()))return r;
                events.add(r);}
        }
        ObjectNode waitFor(String type,Predicate<ObjectNode> predicate)throws Exception{
            for(var it=events.iterator();it.hasNext();){var m=it.next();if(type.equals(m.path("type").asText())&&predicate.test(m)){it.remove();return m;}}
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(40);
            while(System.nanoTime()<deadline){ObjectNode m=read();
                if(type.equals(m.path("type").asText())&&predicate.test(m))return m;
                // 长时间测试不要积压无关周期快照
                if(!m.path("type").asText().equals("STATE_SNAPSHOT"))events.add(m);
            }throw new AssertionError("Missing "+type);
        }
        ObjectNode event(String type)throws Exception{return waitFor(type,m->true);}
        void create()throws Exception{room=call(msg("CREATE_ROOM")).path("roomId").asText();require(room.matches("[1-9][0-9]{5}"),"room");}
        void join(String id)throws Exception{room=id;ok(call(msg("JOIN_ROOM")));}
        void faction()throws Exception{var m=msg("SELECT_FACTION");payload(m).put("factionId","OTTOMAN");ok(call(m));}
        void ready()throws Exception{var m=msg("SET_READY");payload(m).put("ready",true);ok(call(m));}
        ObjectNode load(ObjectNode loading,boolean success){var m=msg("LOAD_READY");m.set("payload",loading.path("payload").deepCopy());payload(m).put("success",success);return m;}
        public void close()throws IOException{socket.close();}
    }
    private static void prepare(Peer a,Peer b)throws Exception{a.create();b.join(a.room);a.faction();b.faction();a.ready();b.ready();}
    private static void begin(Peer a,Peer b)throws Exception{
        ok(a.call(a.msg("START_GAME")));
        ok(a.call(a.load(a.event("GAME_LOADING"),true)));
        ok(b.call(b.load(b.event("GAME_LOADING"),true)));
    }
    private static ObjectNode snapshot(Peer p,long min)throws Exception {
        return p.waitFor("STATE_SNAPSHOT",m->m.path("payload").path("matchTick").asLong()>=min);
    }
    public static void loadingAndCommands()throws Exception{
        try(Harness h=new Harness(30000)){
            Peer a=h.peer(),b=h.peer(); prepare(a,b);
            code(b.call(b.msg("START_GAME")),"NOT_HOST");
            var start=a.msg("START_GAME");var ack=a.call(start);ok(ack);
            require(ack.equals(a.call(start)),"duplicate START_GAME");
            code(a.call(a.msg("START_GAME")),"INVALID_STATE");
            code(a.call(a.msg("SURRENDER")),"INVALID_STATE");
            var la=a.event("GAME_LOADING");var lb=b.event("GAME_LOADING");
            require(la.path("payload").equals(lb.path("payload")),"loading mismatch");
            code(b.call(b.msg("SET_READY")),"INVALID_STATE");
            ok(a.call(a.load(la,true)));
            code(a.call(a.msg("SURRENDER")),"INVALID_STATE");
            ok(b.call(b.load(lb,true)));
            var sa=a.event("GAME_STARTED");var sb=b.event("GAME_STARTED");
            String ta=sa.path("payload").path("reconnectToken").asText(),tb=sb.path("payload").path("reconnectToken").asText();
            require(ta.length()==43&&tb.length()==43&&!ta.equals(tb),"private token");
            require(!sa.toString().contains(tb)&&!sb.toString().contains(ta),"token leakage");
            ObjectNode initial=snapshot(a,0);
            require(initial.path("payload").path("matchTick").asLong()==0,"initial tick");
            require(initial.path("payload").path("units").size()==6,"initial units");
            require(initial.path("payload").path("buildings").size()==2,"initial keeps");
            String own="",enemy="";
            for(var u:initial.path("payload").path("units")) {
                if(a.id.equals(u.path("ownerPlayerId").asText()))own=u.path("unitId").asText();
                else enemy=u.path("unitId").asText();
            }
            var stop=a.msg("STOP");payload(stop).put("unitId",own);
            Frames.write(a.out,stop);Frames.write(a.out,stop);
            // 两个相同在途请求仅执行一次，最终响应允许重试回放。
            ObjectNode result;
            do{result=a.read();}while(!stop.path("requestId").asText().equals(result.path("requestId").asText()));
            ok(result);require(result.equals(a.call(stop)),"command retry result");
            var bad=a.msg("STOP");payload(bad).put("unitId",enemy);code(a.call(bad),"NOT_OWNER");
            var malformed=a.msg("STOP");payload(malformed).put("unitId",1);code(a.call(malformed),"BAD_REQUEST");
            String keep="";
            for(var building:initial.path("payload").path("buildings"))
                if(a.id.equals(building.path("ownerPlayerId").asText()))keep=building.path("buildingId").asText();
            var train=a.msg("TRAIN");payload(train).put("buildingId",keep).put("unitType","worker");
            var trained=a.call(train);ok(trained);require(trained.equals(a.call(train)),"TRAIN retry");
            final String keepId=keep;
            var queue=a.waitFor("STATE_SNAPSHOT",m->{
                for(var building:m.path("payload").path("buildings"))
                    if(keepId.equals(building.path("buildingId").asText())&&building.path("trainingQueue").size()==1)return true;
                return false;
            });
            require(queue.path("payload").path("players").get(0).path("reservedPopulation").asInt()==1,"duplicate training changed population");
            var group=a.msg("STOP");payload(group).putArray("unitIds").add(own).add(enemy);
            var groupResult=a.call(group);
            require(groupResult.path("payload").path("results").size()==2&&!groupResult.path("payload").path("accepted").asBoolean(),"group per-unit result");
            var later=snapshot(a,10);long t=later.path("serverTick").asLong();
            require(t>=10&&t%2==0,"10Hz snapshot tick pattern");
            System.out.println("Observed snapshot tick="+t+"; initial units=6, keeps=2");
            ok(a.call(a.msg("SURRENDER")));
            var over=b.event("GAME_OVER");
            require(over.path("payload").path("winnerPlayerId").asText().equals(b.id),"winner");
            require(over.path("payload").path("resultReason").asText().equals("SURRENDER"),"result reason");
            code(a.call(a.msg("STOP")),"MATCH_ENDED");
        }
    }
    public static void loadingFailureAndStaleAttempt()throws Exception{
        try(Harness h=new Harness(30000)){
            Peer a=h.peer(),b=h.peer();prepare(a,b);
            ok(a.call(a.msg("START_GAME")));var la=a.event("GAME_LOADING");var lb=b.event("GAME_LOADING");
            var bad=b.load(lb,true);payload(bad).put("mapHash","wrong");code(b.call(bad),"VERSION_MISMATCH");
            var waiting=a.waitFor("ROOM_UPDATE",x->!x.path("payload").path("loading").asBoolean()&&
                    x.path("payload").path("state").asText().equals("WAITING")&&x.path("payload").path("players").size()==2&&
                    !x.path("payload").path("players").get(0).path("ready").asBoolean());
            require(!waiting.path("payload").path("players").get(1).path("ready").asBoolean(),"ready reset");
            a.ready();b.ready();ok(a.call(a.msg("START_GAME")));
            var next=a.event("GAME_LOADING");b.event("GAME_LOADING");
            require(!next.path("payload").path("loadingId").equals(la.path("payload").path("loadingId")),"load ID");
            code(a.call(a.load(la,true)),"INVALID_STATE");
            ok(a.call(a.load(next,false)));
            code(a.call(a.msg("SURRENDER")),"INVALID_STATE");
        }
    }
    public static void timeoutAndDisconnectDuringLoading()throws Exception{
        try(Harness h=new Harness(350)){
            Peer a=h.peer(),b=h.peer();prepare(a,b);ok(a.call(a.msg("START_GAME")));
            var loading=a.event("GAME_LOADING");ok(a.call(a.load(loading,true)));
            var failure=b.waitFor("ERROR",x->code(x).equals("LOAD_TIMEOUT"));
            require(failure.path("payload").has("loadingId"),"timeout attempt");code(a.call(a.msg("SURRENDER")),"INVALID_STATE");
            a.ready();b.ready();ok(a.call(a.msg("START_GAME")));a.event("GAME_LOADING");
            b.close();a.waitFor("ROOM_UPDATE",x->x.path("payload").path("players").size()==1&&
                    !x.path("payload").path("loading").asBoolean());
        }
    }
    public static void reconnectAndReplay()throws Exception{
        try(Harness h=new Harness(30000)){
            Peer a=h.peer(),b=h.peer();prepare(a,b);begin(a,b);
            String token=a.event("GAME_STARTED").path("payload").path("reconnectToken").asText();
            b.event("GAME_STARTED");var initial=snapshot(a,0);
            String own="";
            for(var u:initial.path("payload").path("units"))if(a.id.equals(u.path("ownerPlayerId").asText()))own=u.path("unitId").asText();
            var stop=a.msg("STOP");payload(stop).put("unitId",own);var original=a.call(stop);ok(original);
            String id=a.id,room=a.room;a.close();Thread.sleep(200);
            Peer restored=h.peer(id);restored.room=room;
            var invalid=restored.msg("RECONNECT");payload(invalid).put("reconnectToken","x".repeat(43));code(restored.call(invalid),"TOKEN_INVALID");
            var re=restored.msg("RECONNECT");payload(re).put("reconnectToken",token);
            var result=restored.call(re);ok(result);
            String replacement=result.path("payload").path("reconnectToken").asText();
            require(replacement.length()==43&&!replacement.equals(token),"token rotated");
            snapshot(restored,1);
            require(original.equals(restored.call(stop)),"dedupe carried across reconnect");
            restored.close();Thread.sleep(200);
            Peer again=h.peer(id);again.room=room;
            var stale=again.msg("RECONNECT");payload(stale).put("reconnectToken",token);code(again.call(stale),"TOKEN_INVALID");
            var valid=again.msg("RECONNECT");payload(valid).put("reconnectToken",replacement);ok(again.call(valid));
            ok(again.call(again.msg("SURRENDER")));b.event("GAME_OVER");
        }
    }
    public static void splitLargeSnapshot()throws Exception{
        ObjectNode full=Frames.message("STATE_SNAPSHOT").put("roomId","123456").put("serverTick",20).put("eventId","test");
        var p=payload(full).put("mapVersion","2.2").put("matchTick",20);
        for(String name:List.of("players","units","buildings","resourceNodes"))p.putArray(name);
        for(int i=0;i<400;i++)p.withArray("units").addObject().put("unitId",""+(i+1)).put("detail","测"+"x".repeat(270));
        require(Frames.JSON.writeValueAsBytes(full).length>65536,"fixture too short");
        var pieces=SnapshotFrames.split(full);require(pieces.size()>1,"not split");
        var rebuilt=Frames.JSON.createArrayNode();String id=pieces.getFirst().path("payload").path("snapshotId").asText();
        for(int i=0;i<pieces.size();i++){
            var part=pieces.get(i);var pp=part.path("payload");
            require(pp.path("partIndex").asInt()==i&&pp.path("partCount").asInt()==pieces.size(),"part numbering");
            require(id.equals(pp.path("snapshotId").asText())&&part.path("serverTick").asInt()==20,"part identity");
            Frames.write(new DataOutputStream(OutputStream.nullOutputStream()),part);
            pp.path("units").forEach(rebuilt::add);
        }
        require(rebuilt.equals(p.path("units")),"lossless reassembly");
        var assembler=new com.twinfront.server.tools.SnapshotAssembler("123456");
        var last=pieces.getLast();
        require(assembler.accept(last)==null && assembler.accept(last)==null,"incomplete/duplicate applied");
        ObjectNode assembled=null;
        for(int i=0;i<pieces.size()-1;i++)assembled=assembler.accept(pieces.get(i));
        require(assembled!=null&&assembled.equals(p),"atomic out-of-order reassembly");
        require(assembler.accept(pieces.getFirst())==null,"old snapshot applied");
        var mismatch=new com.twinfront.server.tools.SnapshotAssembler("123456");
        require(mismatch.accept(pieces.getFirst())==null,"partial applied");
        var wrong=last.deepCopy();payload(wrong).put("mapVersion","bad");
        require(mismatch.accept(wrong)==null,"version mismatch applied");
        require(mismatch.accept(last)!=null,"valid final fragment rejected");
        var wrongRoom=full.deepCopy().put("roomId","999999");
        require(new com.twinfront.server.tools.SnapshotAssembler("123456").accept(wrongRoom)==null,"wrong room accepted");
        System.out.println("Oversized fixture bytes="+Frames.JSON.writeValueAsBytes(full).length+" parts="+pieces.size());
    }
    public static void twoRoomsIsolation()throws Exception{
        try(Harness h=new Harness(30000)){
            Peer a=h.peer(),b=h.peer(),c=h.peer(),d=h.peer();prepare(a,b);prepare(c,d);
            begin(a,b);begin(c,d);a.event("GAME_STARTED");b.event("GAME_STARTED");c.event("GAME_STARTED");d.event("GAME_STARTED");
            var x=snapshot(a,0);var y=snapshot(c,0);
            require(!x.path("roomId").equals(y.path("roomId")),"isolated rooms");
            ok(a.call(a.msg("SURRENDER")));b.event("GAME_OVER");
            var further=snapshot(c,10);
            require(further.path("payload").path("status").asText().equals("IN_GAME"),"other room stopped");
            ok(c.call(c.msg("SURRENDER")));d.event("GAME_OVER");
        }
    }
    public static void disconnectTimeout()throws Exception{
        try(Harness h=new Harness(30000)){
            Peer a=h.peer(),b=h.peer();prepare(a,b);begin(a,b);a.event("GAME_STARTED");b.event("GAME_STARTED");
            long start=System.nanoTime();a.close();
            b.socket.setSoTimeout(5000);
            var over=b.event("GAME_OVER");
            long ms=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
            require(ms>=29500&&ms<=36000,"30 second window: "+ms);
            require(over.path("payload").path("resultReason").asText().equals("DISCONNECT_TIMEOUT"),"timeout result");
            require(over.path("payload").path("winnerPlayerId").asText().equals(b.id),"timeout winner");
            System.out.println("Actual disconnect-to-game-over ms="+ms);
        }
    }
    public static void main(String[] args)throws Exception{
        Map<String,NetworkChecks.Check> cases=new LinkedHashMap<>();
        cases.put("loadingAndCommands",Student3MatchChecks::loadingAndCommands);
        cases.put("loadingFailureAndStaleAttempt",Student3MatchChecks::loadingFailureAndStaleAttempt);
        cases.put("timeoutAndDisconnectDuringLoading",Student3MatchChecks::timeoutAndDisconnectDuringLoading);
        cases.put("reconnectAndReplay",Student3MatchChecks::reconnectAndReplay);
        cases.put("splitLargeSnapshot",Student3MatchChecks::splitLargeSnapshot);
        cases.put("twoRoomsIsolation",Student3MatchChecks::twoRoomsIsolation);
        cases.put("disconnectTimeout",Student3MatchChecks::disconnectTimeout);
        int n=0;for(var e:cases.entrySet()){e.getValue().run();n++;System.out.println("PASS "+e.getKey());}
        System.out.println("RESULT "+n+"/"+cases.size()+" PASS (standalone Java runner; real loopback TCP except split fixture)");
    }
}
