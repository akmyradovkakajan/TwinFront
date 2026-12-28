package com.twinfront.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.server.net.HeartbeatState;
import com.twinfront.server.net.ReconnectRegistry;
import com.twinfront.server.net.ReconnectRegistry.PlayerKey;
import com.twinfront.server.net.ReconnectRegistry.Status;
import com.twinfront.shared.protocol.Frames;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Predicate;

/** 新增的独立检查；同一断言也由JUnit入口执行。真实TCP使用正式5/15秒。 */
public final class Student3RecoveryChecks {
    private Student3RecoveryChecks() {}
    private static final long S = 1_000_000_000L;
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
    private static PlayerKey key(String room) { return new PlayerKey(room, UUID.randomUUID().toString()); }

    public static void heartbeatBoundaries() {
        HeartbeatState h = new HeartbeatState(0);
        check(h.nextPing(5*S-1)==null,"5s minus one");
        String first=h.nextPing(5*S);
        check(first!=null && h.nextPing(5*S)==null,"5s cadence");
        check(!h.receivePong("wrong",6*S),"forged PONG");
        check(!h.expired(15*S-1) && h.expired(15*S),"15s precise");
        check(!h.receivePong(first,15*S),"cannot revive expired connection");
        HeartbeatState b = new HeartbeatState(Long.MAX_VALUE-3*S);
        check(b.nextPing(Long.MAX_VALUE-3*S+5*S)!=null,"monotonic wrap");
    }
    public static void heartbeatReplay() {
        HeartbeatState h = new HeartbeatState(0);
        check(h.receivePing("p1",4*S),"fresh PING");
        check(h.receivePing("p1",10*S),"reply replay");
        check(!h.expired(19*S-1)&&h.expired(19*S),"replay cannot refresh");
        HeartbeatState h2 = new HeartbeatState(0);
        String id=h2.nextPing(5*S);
        check(h2.receivePong(id,6*S),"valid matching PONG");
        check(!h2.receivePong(id,14*S),"duplicate PONG");
        check(!h2.expired(21*S-1)&&h2.expired(21*S),"only matching PONG refreshes");
    }
    public static void tokenBindingAndRotation() {
        var r=new ReconnectRegistry(); var a=key("123456"); var b=key("123456"); var c=key("123457");
        var initial=r.issue(a,1); var second=r.issue(b,2); var other=r.issue(c,1);
        check(initial.token().length()==43&&!initial.token().equals(second.token()),"256 bit distinct");
        check(!initial.toString().contains(initial.token()),"grant log redaction");
        check(r.redeem(a,initial.token(),0).status()==Status.INVALID_STATE,"online hijack");
        check(r.markDisconnected(a,0),"disconnect");
        check(!r.markDisconnected(a,20*S),"cannot extend deadline");
        check(r.redeem(b,initial.token(),29*S).status()==Status.TOKEN_INVALID,"wrong player");
        check(r.redeem(c,initial.token(),29*S).status()==Status.TOKEN_INVALID,"wrong room");
        check(r.redeem(a,"invalid",29*S).status()==Status.TOKEN_INVALID,"invalid token");
        var result=r.redeem(a,initial.token(),29*S);
        check(result.status()==Status.OK&&result.grant().slot()==1,"29s restore");
        check(!result.grant().token().equals(initial.token()),"rotate");
        check(r.markDisconnected(a,31*S),"second disconnect");
        check(r.redeem(a,initial.token(),32*S).status()==Status.TOKEN_INVALID,"old token rejected");
        check(r.redeem(a,result.grant().token(),32*S).status()==Status.OK,"new token works");
        r.invalidateRoom(a.roomId());
        check(r.redeem(a,result.grant().token(),33*S).status()==Status.TOKEN_INVALID,"end invalidates");
        check(r.markDisconnected(c,33*S)&&r.redeem(c,other.token(),34*S).status()==Status.OK,"unrelated room preserved");
    }
    public static void tokenExpiryAndIsolation() {
        var r=new ReconnectRegistry();var a=key("123456");var b=key("123456");var c=key("123457");
        var g=r.issue(a,1);r.issue(b,2);r.issue(c,1);
        r.markDisconnected(a,2*S);r.markDisconnected(b,2*S);r.markDisconnected(c,2*S);
        check(r.collectExpired("123456",32*S-1).isEmpty(),"30s minus one");
        check(r.redeem(a,g.token(),32*S).status()==Status.INVALID_STATE,"exact 30s rejected");
        check(new HashSet<>(r.collectExpired("123456",32*S)).equals(Set.of(a,b)),"both expired collected together");
        check(r.collectExpired("123456",33*S).isEmpty(),"once only");
        check(r.collectExpired("123457",33*S).equals(List.of(c)),"room isolation");
        try {r.issue(a,1);throw new AssertionError("expired slot reissued");}
        catch(IllegalStateException expected){}
    }
    public static void concurrentTokenRedeem() throws Exception {
        var r=new ReconnectRegistry();var a=key("123456");var token=r.issue(a,1).token();r.markDisconnected(a,0);
        try(var pool=Executors.newFixedThreadPool(2)){
            var one=pool.submit(()->r.redeem(a,token,S).status());
            var two=pool.submit(()->r.redeem(a,token,S).status());
            check(Set.of(one.get(),two.get()).equals(Set.of(Status.OK,Status.TOKEN_INVALID)),"one atomic redeem");
        }
    }

    private static final class Harness implements AutoCloseable {
        final RoomService service=new RoomService();
        final ServerSocket server=new ServerSocket();
        final List<Peer> peers=new ArrayList<>();
        Harness() throws IOException {
            server.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(),0));
            Thread.ofVirtual().start(()->{
                try{while(!server.isClosed()){Socket socket=server.accept();Thread.ofVirtual().start(()->ServerMain.serve(socket,service));}}
                catch(IOException e){if(!server.isClosed())throw new UncheckedIOException(e);}
            });
        }
        Peer peer() throws IOException { var p=new Peer(server.getLocalPort());peers.add(p);return p; }
        public void close() throws IOException {for(var p:peers)p.close();server.close();}
    }
    private static final class Peer implements AutoCloseable {
        final Socket socket=new Socket();
        final DataInputStream in;
        final DataOutputStream out;
        final String id=UUID.randomUUID().toString();
        int count;
        long welcomedAt;
        Peer(int port) throws IOException {
            socket.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(),port),5000);
            socket.setSoTimeout(3000);
            in=new DataInputStream(socket.getInputStream());out=new DataOutputStream(socket.getOutputStream());
            var hello=msg("HELLO");hello.withObject("/payload").put("clientVersion",Frames.APP_VERSION);
            send(hello);var response=Frames.read(in);
            check("WELCOME".equals(response.path("type").asText()),"hello");
            welcomedAt=System.nanoTime();
        }
        ObjectNode msg(String type){var m=Frames.message(type);m.put("requestId","r-"+(++count)).put("playerId",id);return m;}
        void send(ObjectNode m)throws IOException {Frames.write(out,m);}
        void pong(ObjectNode ping)throws IOException{
            var pong=Frames.message("PONG");pong.put("requestId",ping.path("requestId").asText()).put("playerId",id);send(pong);
        }
        ObjectNode waitFor(Predicate<ObjectNode> match)throws IOException{
            while(true){var m=Frames.read(in);if(match.test(m))return m;}
        }
        ObjectNode call(ObjectNode m)throws IOException{send(m);return waitFor(r->m.path("requestId").asText().equals(r.path("requestId").asText()));}
        public void close()throws IOException{socket.close();}
    }
    public static void realHeartbeatAndTimeout() throws Exception {
        try(var h=new Harness();var pool=Executors.newFixedThreadPool(4)){
            var good=h.peer();var silent=h.peer();var chatter=h.peer();var replay=h.peer();
            String room=good.call(good.msg("CREATE_ROOM")).path("roomId").asText();
            var join=silent.msg("JOIN_ROOM");join.put("roomId",room);
            check(silent.call(join).path("payload").path("accepted").asBoolean(),"guest joined");
            // 真实经过15秒；四条连接并行，成功端验证大厅正常且Guest超时离开。
            var goodJob=pool.submit(()->{
                boolean guestSeen=false, guestLeft=false;int pings=0,pongs=0;
                long next=System.nanoTime();long until=good.welcomedAt+18*S;
                good.socket.setSoTimeout(200);
                while(System.nanoTime()<until){
                    long now=System.nanoTime();
                    if(now>=next){good.send(good.msg("PING"));next=now+5*S;}
                    try{
                        var m=Frames.read(good.in);String type=m.path("type").asText();
                        if(type.equals("PING")){
                            check(good.id.equals(m.path("playerId").asText()),"server PING identity");
                            good.pong(m);pings++;
                        }
                        if(type.equals("PONG"))pongs++;
                        if(type.equals("ROOM_UPDATE")){
                            int n=m.path("payload").path("players").size();
                            if(n==2)guestSeen=true;
                            if(guestSeen&&n==1)guestLeft=true;
                        }
                    }catch(SocketTimeoutException expected){}
                }
                check(pings>=3&&pongs>=3&&guestLeft,"bidirectional ping/pong and room cleanup");
                return "valid peer kept alive through 18s";
            });
            var quietJob=pool.submit(()->awaitExpiry(silent,null));
            var chatterJob=pool.submit(()->awaitExpiry(chatter,"invalid"));
            var replayJob=pool.submit(()->awaitExpiry(replay,"replay"));
            String quiet=quietJob.get(23,TimeUnit.SECONDS);
            String invalid=chatterJob.get(23,TimeUnit.SECONDS);
            String repeated=replayJob.get(23,TimeUnit.SECONDS);
            System.out.println(quiet+"; "+invalid+"; "+repeated+"; "+goodJob.get(23,TimeUnit.SECONDS));
        }
    }
    private static String awaitExpiry(Peer p,String mode)throws Exception{
        p.socket.setSoTimeout(200);
        long limit=p.welcomedAt+20*S;long next=p.welcomedAt;
        ObjectNode replay=mode!=null&&mode.equals("replay")?p.msg("PING"):null;
        try{
            while(System.nanoTime()<limit){
                long now=System.nanoTime();
                if(now>=next&&mode!=null){
                    if(replay!=null)p.send(replay);
                    else {var bad=p.msg("PONG");p.send(bad);}
                    next=now+S;
                }
                try{Frames.read(p.in);}catch(SocketTimeoutException expected){}
            }
            throw new AssertionError("connection survived without fresh heartbeat");
        }catch(EOFException | SocketException e){
            double elapsed=(System.nanoTime()-p.welcomedAt)/(double)S;
            check(elapsed>=14.5&&elapsed<19.5,"timeout boundary "+elapsed);
            return String.format(Locale.ROOT,"%s disconnected %.2fs",mode==null?"silent":mode,elapsed);
        }
    }
    public static void heartbeatFloodCloses() throws Exception {
        try(var h=new Harness()){
            var p=h.peer();
            for(int i=0;i<17;i++){
                try{p.send(p.msg("PING"));}
                catch(SocketException closed){break;}
            }
            // 之前已入队的合法PONG可能先到；连接必须关闭。
            try{while(true)Frames.read(p.in);}
            catch(EOFException | SocketException expected){}
            catch(SocketTimeoutException e){throw new AssertionError("heartbeat flood not closed",e);}
            h.peer();
        }
    }
    @FunctionalInterface interface Check {void run() throws Exception;}
    public static void main(String[] args)throws Exception{
        Map<String,Check> tests=new LinkedHashMap<>();
        tests.put("heartbeatBoundaries",Student3RecoveryChecks::heartbeatBoundaries);
        tests.put("heartbeatReplay",Student3RecoveryChecks::heartbeatReplay);
        tests.put("tokenBindingAndRotation",Student3RecoveryChecks::tokenBindingAndRotation);
        tests.put("tokenExpiryAndIsolation",Student3RecoveryChecks::tokenExpiryAndIsolation);
        tests.put("concurrentTokenRedeem",Student3RecoveryChecks::concurrentTokenRedeem);
        tests.put("realHeartbeatAndTimeout",Student3RecoveryChecks::realHeartbeatAndTimeout);
        tests.put("heartbeatFloodCloses",Student3RecoveryChecks::heartbeatFloodCloses);
        for(var t:tests.entrySet()){t.getValue().run();System.out.println("PASS "+t.getKey());}
        System.out.println("RESULT "+tests.size()+"/"+tests.size()+" PASS (standalone Java runner; TCP + component checks)");
    }
}
