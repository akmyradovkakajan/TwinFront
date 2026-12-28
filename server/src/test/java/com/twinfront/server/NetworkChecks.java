package com.twinfront.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Task 3/4 的可执行真实 TCP 测试。独立 main 与 JUnit 包装使用同一套断言。
 * 不依赖 UI、游戏引擎或华为云，不将测试结果冒充云端验收。
 */
public final class NetworkChecks {
    private NetworkChecks(){}
    interface Check {void run() throws Exception;}
    private static void require(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    private static ObjectNode payload(ObjectNode m){return m.withObject("/payload");}
    private static String code(ObjectNode m){return m.path("payload").path("code").asText();}
    private static void type(ObjectNode m,String t){require(t.equals(m.path("type").asText()),"Expected "+t+" got "+m);}
    private static void error(ObjectNode m,String c){type(m,"ERROR");require(c.equals(code(m)),"Expected "+c+" got "+m);}
    private static boolean flag(ObjectNode m,String f){return m.path("payload").path(f).asBoolean();}
    private static byte[] encode(ObjectNode m)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();Frames.write(new DataOutputStream(b),m);return b.toByteArray();
    }
    private static void frameFailure(byte[] bytes)throws Exception{
        try{Frames.read(new DataInputStream(new ByteArrayInputStream(bytes)));throw new AssertionError("Invalid frame accepted");}
        catch(IOException expected){}
    }
    private static byte[] raw(byte[] bytes)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();DataOutputStream d=new DataOutputStream(b);d.writeInt(bytes.length);d.write(bytes);return b.toByteArray();
    }
    private static byte[] length(int n)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();new DataOutputStream(b).writeInt(n);return b.toByteArray();
    }
    public static void frameCodec()throws Exception{
        ObjectNode text=Frames.message("PING");payload(text).put("message","中文 Türkçe");
        byte[] bytes=encode(text);
        require(Frames.read(new DataInputStream(new ByteArrayInputStream(bytes))).equals(text),"UTF8 round-trip");
        ObjectNode boundary=Frames.JSON.createObjectNode();
        boundary.put("x","a".repeat(65528)); // 8 JSON 字节开销，恰好 65536
        byte[] max=encode(boundary);require(max.length==65540,"boundary length");
        require(Frames.read(new DataInputStream(new ByteArrayInputStream(max))).equals(boundary),"max length");
        boundary.put("x","a".repeat(65529));
        try{encode(boundary);throw new AssertionError("oversized write accepted");}catch(IOException expected){}
        frameFailure(length(0));frameFailure(length(65537));frameFailure(length(-1));
        frameFailure(new byte[]{0,0,0,3,'{'});frameFailure(raw("[]".getBytes(StandardCharsets.UTF_8)));
        frameFailure(raw("{} {}".getBytes(StandardCharsets.UTF_8)));frameFailure(raw("{\"a\":1,\"a\":2}".getBytes(StandardCharsets.UTF_8)));
        frameFailure(raw(new byte[]{'{','\"','x','\"',':','\"',(byte)0xC3,0x28,'\"','}'}));
    }

    private static final class Harness implements AutoCloseable{
        final RoomService rooms=new RoomService();
        final ServerSocket server=new ServerSocket();
        final Thread accept;
        final List<Peer> peers=new ArrayList<>();
        Harness()throws IOException{
            server.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(),0));
            accept=Thread.ofVirtual().start(()->{
                try{while(!server.isClosed()){Socket s=server.accept();Thread.ofVirtual().start(()->ServerMain.serve(s,rooms));}}
                catch(IOException e){if(!server.isClosed())throw new UncheckedIOException(e);}
            });
        }
        Peer peer()throws Exception{Peer p=new Peer(server.getLocalPort());peers.add(p);return p;}
        Peer hello()throws Exception{Peer p=peer();p.hello();return p;}
        public void close()throws Exception{for(Peer p:peers)p.close();server.close();accept.join(1000);}
    }
    private static final class Peer implements AutoCloseable{
        final Socket socket=new Socket();
        final DataInputStream in;
        final DataOutputStream out;
        final String id=UUID.randomUUID().toString();
        String room;
        int seq;
        final List<ObjectNode> events=new ArrayList<>();
        Peer(int port)throws IOException{
            socket.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(),port),2000);
            socket.setTcpNoDelay(true);socket.setSoTimeout(3000);in=new DataInputStream(socket.getInputStream());out=new DataOutputStream(socket.getOutputStream());
        }
        ObjectNode message(String type){
            ObjectNode m=Frames.message(type);m.put("requestId","r"+(++seq));m.put("playerId",id);
            if(room!=null&&!type.equals("CREATE_ROOM")&&!type.equals("HELLO")&&!type.equals("JOIN_ROOM")&&!type.equals("PING"))m.put("roomId",room);
            return m;
        }
        ObjectNode helloMsg(){ObjectNode m=message("HELLO");payload(m).put("clientVersion",Frames.APP_VERSION);return m;}
        void hello()throws Exception{ObjectNode r=call(helloMsg());type(r,"WELCOME");require(id.equals(r.path("playerId").asText()),"hello id");}
        ObjectNode call(ObjectNode m)throws Exception{Frames.write(out,m);return reply(m.path("requestId").asText());}
        ObjectNode reply(String req)throws Exception{
            while(true){ObjectNode r=Frames.read(in);if(req.equals(r.path("requestId").asText()))return r;
                require(r.has("eventId")&&r.has("serverTick")&&!r.has("requestId"),"bad unsolicited event "+r);events.add(r);}
        }
        ObjectNode waitEvent(String type,java.util.function.Predicate<ObjectNode> predicate)throws Exception{
            for(var it=events.iterator();it.hasNext();){ObjectNode e=it.next();if(type.equals(e.path("type").asText())&&predicate.test(e)){it.remove();return e;}}
            while(true){ObjectNode e=Frames.read(in);
                require(e.has("eventId")&&e.has("serverTick")&&!e.has("requestId"),"bad event "+e);
                if(type.equals(e.path("type").asText())&&predicate.test(e))return e;events.add(e);}
        }
        ObjectNode state(String state)throws Exception{return waitEvent("ROOM_UPDATE",e->state.equals(e.path("payload").path("state").asText()));}
        String create()throws Exception{ObjectNode r=call(message("CREATE_ROOM"));type(r,"ROOM_CREATED");room=r.path("roomId").asText();require(room.matches("[1-9][0-9]{5}"),"invalid room id "+room);return room;}
        ObjectNode join(String target)throws Exception{ObjectNode m=message("JOIN_ROOM");m.put("roomId",target);ObjectNode r=call(m);if(flag(r,"accepted"))room=target;return r;}
        ObjectNode faction(String faction)throws Exception{ObjectNode m=message("SELECT_FACTION");payload(m).put("factionId",faction);return call(m);}
        ObjectNode ready(boolean val)throws Exception{ObjectNode m=message("SET_READY");payload(m).put("ready",val);return call(m);}
        void leave()throws Exception{type(call(message("LEAVE_ROOM")),"ROOM_ACTION_RESULT");room=null;}
        void closed()throws Exception{
            try{int b=in.read();require(b==-1,"expected EOF");}
            catch(SocketTimeoutException e){throw new AssertionError("server did not close invalid frame",e);}
            catch(SocketException expected){}
        }
        public void close()throws IOException{socket.close();}
    }

    public static void fragmentedAndCoalesced()throws Exception{
        try(Harness h=new Harness()){
            Peer p=h.peer();ObjectNode hello=p.helloMsg();byte[] b=encode(hello);
            p.out.write(b,0,2);p.out.flush();Thread.sleep(20);p.out.write(b,2,5);p.out.flush();Thread.sleep(20);p.out.write(b,7,b.length-7);p.out.flush();type(p.reply(hello.path("requestId").asText()),"WELCOME");
            ObjectNode ping1=p.message("PING"),ping2=p.message("PING");
            ByteArrayOutputStream merged=new ByteArrayOutputStream();merged.write(encode(ping1));merged.write(encode(ping2));p.out.write(merged.toByteArray());p.out.flush();
            type(p.reply(ping1.path("requestId").asText()),"PONG");type(p.reply(ping2.path("requestId").asText()),"PONG");
        }
    }
    public static void invalidFramesDisconnect()throws Exception{
        try(Harness h=new Harness()){
            for(byte[] bytes:List.of(length(0),length(65537),length(-1),raw("[]".getBytes(StandardCharsets.UTF_8)),raw("{bad}".getBytes(StandardCharsets.UTF_8)),raw("{} {}".getBytes(StandardCharsets.UTF_8)))){
                Peer p=h.peer();p.out.write(bytes);p.out.flush();p.closed();
            }
            h.hello(); // 非法连接不可使服务端停止接收。
        }
    }
    public static void handshakeAndEnvelope()throws Exception{
        try(Harness h=new Harness()){
            Peer p=h.peer();error(p.call(p.message("CREATE_ROOM")),"INVALID_STATE");
            ObjectNode old=p.helloMsg();old.put("protocolVersion",1);error(p.call(old),"VERSION_MISMATCH");
            ObjectNode wrong=p.helloMsg();payload(wrong).put("clientVersion","0.9");error(p.call(wrong),"VERSION_MISMATCH");
            ObjectNode missing=p.helloMsg();missing.remove("payload");error(p.call(missing),"BAD_REQUEST");
            ObjectNode bad=p.helloMsg();bad.put("playerId","not-uuid");error(p.call(bad),"BAD_REQUEST");
            p.hello();Peer other=h.peer();ObjectNode dup=other.helloMsg();dup.put("playerId",p.id);error(other.call(dup),"INVALID_STATE");
            ObjectNode fake=p.message("CREATE_ROOM");fake.put("playerId",other.id);error(p.call(fake),"BAD_REQUEST");
            ObjectNode unknown=p.message("UNKNOWN");error(p.call(unknown),"BAD_REQUEST");
            ObjectNode extra=p.message("CREATE_ROOM");extra.put("unknown",1);error(p.call(extra),"BAD_REQUEST");
            ObjectNode noid=p.message("CREATE_ROOM");noid.remove("requestId");Frames.write(p.out,noid);error(Frames.read(p.in),"BAD_REQUEST");
            p.create();
        }
    }
    public static void roomCodeAndCapacity()throws Exception{
        try(Harness h=new Harness()){
            Peer a=h.hello(),b=h.hello(),c=h.hello();String id=a.create();
            for(String bad:List.of("ABC123","012345","12345","1234567"))error(b.join(bad),"BAD_REQUEST");
            String absent=id.equals("999999")?"999998":"999999";ObjectNode no=b.join(absent);
            type(no,"JOIN_RESULT");require(!flag(no,"accepted")&&code(no).equals("ROOM_NOT_FOUND"),"unknown room");
            require(flag(b.join(id),"accepted"),"join failed");
            ObjectNode full=c.join(id);type(full,"JOIN_RESULT");require(code(full).equals("ROOM_FULL")&&!flag(full,"accepted"),"third peer");
            ObjectNode wait=a.waitEvent("ROOM_UPDATE",e->e.path("payload").path("players").size()==2);
            require(wait.path("payload").path("players").get(0).path("slot").asInt()==1,"host slot");
            require(wait.path("payload").path("players").get(1).path("slot").asInt()==2,"guest slot");
        }
    }
    public static void sameFactionReadyAndReset()throws Exception{
        try(Harness h=new Harness()){
            Peer a=h.hello(),b=h.hello();b.join(a.create());
            error(a.ready(true),"INVALID_STATE");
            error(a.faction("UNKNOWN"),"INVALID_FACTION");
            type(a.faction("OTTOMAN"),"ROOM_ACTION_RESULT");type(b.faction("OTTOMAN"),"ROOM_ACTION_RESULT");
            ObjectNode same=a.waitEvent("ROOM_UPDATE",e->e.path("payload").path("players").size()==2 &&
                    e.path("payload").path("players").get(0).path("factionId").asText().equals("OTTOMAN") &&
                    e.path("payload").path("players").get(1).path("factionId").asText().equals("OTTOMAN"));
            require(same.path("payload").path("state").asText().equals("WAITING"),"not ready");
            type(a.ready(true),"ROOM_ACTION_RESULT");type(b.ready(true),"ROOM_ACTION_RESULT");
            a.state("READY");b.state("READY");
            type(b.faction("BYZANTINE"),"ROOM_ACTION_RESULT");
            ObjectNode reset=a.waitEvent("ROOM_UPDATE",e->e.path("payload").path("players").size()==2&&
                    "BYZANTINE".equals(e.path("payload").path("players").get(1).path("factionId").asText()));
            require("WAITING".equals(reset.path("payload").path("state").asText()),"reset waiting");
            for(var player:reset.path("payload").path("players"))require(!player.path("ready").asBoolean(),"both ready cleared");
            a.ready(true);b.ready(true);a.state("READY");a.events.clear();
            b.ready(false);a.waitEvent("ROOM_UPDATE",e->e.path("payload").path("players").size()==2&&
                    e.path("payload").path("players").get(0).path("ready").asBoolean()&&!e.path("payload").path("players").get(1).path("ready").asBoolean());
        }
    }
    public static void roomIsolationAndOwnership()throws Exception{
        try(Harness h=new Harness()){
            Peer a=h.hello(),b=h.hello(),c=h.hello(),d=h.hello();
            b.join(a.create());d.join(c.create());require(!a.room.equals(c.room),"room IDs collision");
            ObjectNode fake=a.message("SELECT_FACTION");fake.put("roomId",c.room);payload(fake).put("factionId","OTTOMAN");
            error(a.call(fake),"INVALID_STATE");
            error(b.call(b.message("START_GAME")),"NOT_HOST");
            error(a.call(a.message("START_GAME")),"INVALID_STATE");
            a.faction("OTTOMAN");
            ObjectNode e=c.waitEvent("ROOM_UPDATE",x->x.path("payload").path("players").size()==2);
            require(e.path("roomId").asText().equals(c.room),"wrong room event");
            require(e.path("payload").path("players").get(0).path("factionId").isNull(),"other room changed");
            c.socket.setSoTimeout(180);
            try{ObjectNode bad=Frames.read(c.in);throw new AssertionError("cross-room broadcast: "+bad);}
            catch(SocketTimeoutException expected){}
        }
    }
    public static void deduplicateRequests()throws Exception{
        try(Harness h=new Harness()){
            Peer a=h.hello();ObjectNode create=a.message("CREATE_ROOM");
            ObjectNode res=a.call(create);type(res,"ROOM_CREATED");a.room=res.path("roomId").asText();a.state("WAITING");
            require(res.equals(a.call(create)),"duplicate create different response");
            a.socket.setSoTimeout(150);
            try{Frames.read(a.in);throw new AssertionError("retry broadcast duplicate event");}catch(SocketTimeoutException expected){}
            a.socket.setSoTimeout(3000);
            ObjectNode different=create.deepCopy();different.put("type","JOIN_ROOM");different.put("roomId",a.room);
            error(a.call(different),"BAD_REQUEST");
            ObjectNode leave=a.message("LEAVE_ROOM");ObjectNode ack=a.call(leave);type(ack,"ROOM_ACTION_RESULT");a.state("CLOSED");a.room=null;
            require(ack.equals(a.call(leave)),"duplicate leave different response");
            require(code(a.join(res.path("roomId").asText())).equals("ROOM_NOT_FOUND"),"old room resurrected");
        }
    }
    public static void leaveAndDisconnect()throws Exception{
        try(Harness h=new Harness()){
            Peer a=h.hello(),b=h.hello(),c=h.hello();String id=a.create();b.join(id);
            a.faction("OTTOMAN");b.faction("BYZANTINE");a.ready(true);b.ready(true);a.state("READY");a.events.clear();
            b.leave();ObjectNode update=a.waitEvent("ROOM_UPDATE",e->e.path("payload").path("players").size()==1&&!e.path("payload").path("players").get(0).path("ready").asBoolean());
            require("WAITING".equals(update.path("payload").path("state").asText()),"guest leave state");
            c.join(id);c.waitEvent("ROOM_UPDATE",e->e.path("payload").path("players").size()==2);
            a.close();c.state("CLOSED");c.room=null;
            require(code(c.join(id)).equals("ROOM_NOT_FOUND"),"closed room still joinable");
            Peer x=h.hello(),y=h.hello();String newId=x.create();y.join(newId);x.waitEvent("ROOM_UPDATE",e->e.path("payload").path("players").size()==2);x.events.clear();y.close();
            x.waitEvent("ROOM_UPDATE",e->e.path("payload").path("players").size()==1);
        }
    }
    public static void roomIdNonReuse()throws Exception{
        try(Harness h=new Harness()){
            Set<String> codes=new HashSet<>();
            // 100 次创建并关闭；每个连接10次，避免触发合法30条/秒上限。
            for(int j=0;j<10;j++){
                Peer p=h.hello();
                for(int i=0;i<10;i++){String id=p.create();require(codes.add(id),"reused room ID");p.leave();}
                p.close();
            }
            require(codes.size()==100,"100 unique room codes");
            Peer a=h.hello(),b=h.hello();
            try(var pool=Executors.newFixedThreadPool(2)){
                var one=pool.submit(a::create);var two=pool.submit(b::create);
                require(codes.add(one.get(3,TimeUnit.SECONDS)),"concurrent room ID reused");
                require(codes.add(two.get(3,TimeUnit.SECONDS)),"concurrent room ID collision");
            }
        }
    }
    public static void requestRateAndValidation()throws Exception{
        try(Harness h=new Harness()){
            Peer p=h.hello();p.create();
            ObjectNode bad=p.message("SET_READY");payload(bad).put("ready","true");error(p.call(bad),"BAD_REQUEST");
            ObjectNode badFaction=p.message("SELECT_FACTION");payload(badFaction).put("factionId",5);error(p.call(badFaction),"BAD_REQUEST");
            int rate=0;
            for(int i=0;i<31;i++){
                ObjectNode r=p.call(p.message("UNKNOWN"));if(code(r).equals("RATE_LIMIT"))rate++;
            }
            require(rate>0,"rate limit not enforced");
            type(p.call(p.message("PING")),"PONG");
            Thread.sleep(1050);type(p.faction("OTTOMAN"),"ROOM_ACTION_RESULT");
        }
    }

    public static void main(String[] args)throws Exception{
        Map<String,Check> cases=new LinkedHashMap<>();
        cases.put("frameCodec",NetworkChecks::frameCodec);
        cases.put("fragmentedAndCoalesced",NetworkChecks::fragmentedAndCoalesced);
        cases.put("invalidFramesDisconnect",NetworkChecks::invalidFramesDisconnect);
        cases.put("handshakeAndEnvelope",NetworkChecks::handshakeAndEnvelope);
        cases.put("roomCodeAndCapacity",NetworkChecks::roomCodeAndCapacity);
        cases.put("sameFactionReadyAndReset",NetworkChecks::sameFactionReadyAndReset);
        cases.put("roomIsolationAndOwnership",NetworkChecks::roomIsolationAndOwnership);
        cases.put("deduplicateRequests",NetworkChecks::deduplicateRequests);
        cases.put("leaveAndDisconnect",NetworkChecks::leaveAndDisconnect);
        cases.put("roomIdNonReuse",NetworkChecks::roomIdNonReuse);
        cases.put("requestRateAndValidation",NetworkChecks::requestRateAndValidation);
        int passed=0;
        for(var e:cases.entrySet()){
            e.getValue().run();System.out.println("PASS "+e.getKey());passed++;
        }
        System.out.println("RESULT "+passed+"/"+cases.size()+" PASS (standalone Java runner; actual loopback TCP)");
    }
}
