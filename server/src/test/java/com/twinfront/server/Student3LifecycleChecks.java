package com.twinfront.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;
import java.util.LinkedHashMap;
import static com.twinfront.server.Student3MatchChecks.*;

/** FR-059/066：真实TCP、终局回收、重连通知与房间隔离。 */
public final class Student3LifecycleChecks {
    private static void check(boolean b,String m) { if(!b)throw new AssertionError(m); }
    private static void accepted(ObjectNode m){check(m.path("payload").path("accepted").asBoolean(),m.toString());}
    private static ObjectNode event(Peer p,String type,String player)throws Exception {
        return p.waitFor("GAME_EVENT",m->type.equals(m.path("payload").path("eventType").asText())
                && player.equals(m.path("payload").path("playerId").asText()));
    }
    private static void connection(Peer peer,String id,boolean expected,long after)throws Exception{
        var update=peer.waitFor("ROOM_UPDATE",m->{
            var data=m.path("payload");
            if(!"IN_GAME".equals(data.path("state").asText()) || m.path("serverTick").asLong()<after)return false;
            for(var player:data.path("players"))
                if(id.equals(player.path("playerId").asText()) && player.path("connected").isBoolean())
                    return player.path("connected").booleanValue()==expected;
            return false;
        });
        check(!update.toString().contains("reconnectToken"),"public token");
        check(update.path("payload").path("players").size()==2,"reserved slots");
    }
    private static void begin(Peer a,Peer b)throws Exception{
        a.create();b.join(a.room);a.faction();b.faction();a.ready();b.ready();
        accepted(a.call(a.msg("START_GAME")));
        accepted(a.call(a.load(a.event("GAME_LOADING"),true)));
        accepted(b.call(b.load(b.event("GAME_LOADING"),true)));
    }
    private static void finish(Peer a,Peer b)throws Exception{
        accepted(a.call(a.msg("SURRENDER")));a.event("GAME_OVER");b.event("GAME_OVER");
    }
    private static void leave(Peer p)throws Exception {accepted(p.call(p.msg("LEAVE_ROOM")));p.room=null;}
    private static void rejectedJoin(Peer p,String id)throws Exception{
        var m=p.msg("JOIN_ROOM").put("roomId",id);
        var r=p.call(m);
        check("ROOM_NOT_FOUND".equals(r.path("payload").path("code").asText()),"old room still joinable: "+r);
    }
    public static void disconnectAndReconnectNotice()throws Exception {
        try(var h=new Harness(30000)){
            var a=h.peer();var b=h.peer();var c=h.peer();var d=h.peer();
            begin(a,b);String token=a.event("GAME_STARTED").path("payload").path("reconnectToken").asText();
            b.event("GAME_STARTED");begin(c,d);c.event("GAME_STARTED");d.event("GAME_STARTED");
            String room=a.room; connection(b,a.id,true,0); a.close();
            var notice=event(b,"PLAYER_DISCONNECTED",a.id);
            check(notice.path("roomId").asText().equals(room)&&notice.has("eventId"),"room/event envelope");
            check(notice.path("payload").path("reconnectWindowSeconds").asInt()==30,"30s window");
            connection(b,a.id,false,notice.path("serverTick").asLong());
            check(!notice.toString().contains(token),"token leak");
            b.waitFor("STATE_SNAPSHOT",m->m.path("serverTick").asLong()>notice.path("serverTick").asLong());
            var restored=h.peer(a.id);restored.room=room;
            var req=restored.msg("RECONNECT");req.withObject("/payload").put("reconnectToken",token);
            accepted(restored.call(req));var online=event(b,"PLAYER_RECONNECTED",a.id);
            connection(b,a.id,true,online.path("serverTick").asLong());
            connection(restored,b.id,true,online.path("serverTick").asLong());
            var valid=c.waitFor("STATE_SNAPSHOT",m->m.path("serverTick").asLong()>=10);
            check(valid.path("roomId").asText().equals(c.room),"other room snapshot");
            check(c.events.stream().noneMatch(m->m.path("payload").path("eventType").asText().startsWith("PLAYER_")),"cross-room notice");
            check(b.events.stream().noneMatch(m->m.path("payload").path("eventType").asText().equals("PLAYER_DISCONNECTED")),"duplicate notice");
            finish(restored,b);finish(c,d);
        }
    }
    public static void heartbeatDisconnectNotice()throws Exception{
        try(var h=new Harness(30000)){
            var a=h.peer();var b=h.peer();begin(a,b);a.event("GAME_STARTED");b.event("GAME_STARTED");
            // 先完成一次合法心跳，排除大厅/加载消耗的时间，随后停止a的心跳。
            var pong=a.call(a.msg("PING"));
            check("PONG".equals(pong.path("type").asText()),"initial heartbeat acknowledgement");
            long start=System.nanoTime();
            var notice=event(b,"PLAYER_DISCONNECTED",a.id);
            long ms=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start);
            check(ms>=14000&&ms<=19000,"heartbeat timing "+ms);
            check(notice.path("payload").path("reconnectWindowSeconds").asInt()==30,"heartbeat notice window");
            b.waitFor("STATE_SNAPSHOT",m->m.path("serverTick").asLong()>notice.path("serverTick").asLong());
            System.out.println("Active-match heartbeat notice ms="+ms);
        }
    }
    public static void bothLeaveCleanup()throws Exception{
        try(var h=new Harness(30000)){
            var a=h.peer();var b=h.peer();var c=h.peer();
            begin(a,b);a.event("GAME_STARTED");b.event("GAME_STARTED");finish(a,b);
            String old=a.room;
            leave(a); // 房主离开已结束比赛，不应关闭另一方结算界面。
            var remaining=b.waitFor("ROOM_UPDATE",m->"FINISHED".equals(m.path("payload").path("state").asText())
                    &&m.path("payload").path("players").size()==1);
            check(remaining.path("payload").path("players").get(0).path("slot").asInt()==2,"guest slot changed");
            a.create();String newRoom=a.room;
            leave(b);
            long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);
            while(h.rooms.roomExists(old)&&System.nanoTime()<deadline)Thread.sleep(10);
            check(!h.rooms.roomExists(old),"both departures did not release room");
            rejectedJoin(c,old);
            c.join(newRoom); // 清理旧房间不能重置已进入新房间的连接。
            a.waitFor("ROOM_UPDATE",m->m.path("roomId").asText().equals(newRoom)&&m.path("payload").path("players").size()==2);
        }
    }
    public static void automaticCleanup()throws Exception{automaticCleanup(2000,false);}
    private static void automaticCleanup(long retention,boolean real)throws Exception {
        try(var h=real?new Harness(30000):new Harness(30000,retention)){
            var a=h.peer();var b=h.peer();
            begin(a,b);a.event("GAME_STARTED");b.event("GAME_STARTED");
            finish(a,b);
            long time=System.nanoTime();String old=b.room;
            // Guest先退出；Host不能立即创建新房间，必须仍处于结算。
            leave(b);
            a.waitFor("ROOM_UPDATE",m->"FINISHED".equals(m.path("payload").path("state").asText())&&m.path("payload").path("players").size()==1);
            var create=a.msg("CREATE_ROOM");create.remove("roomId");
            var result=a.call(create);
            check("INVALID_STATE".equals(result.path("payload").path("code").asText())&&h.rooms.roomExists(old),"finished room released before deadline");
            a.socket.setSoTimeout(7000);
            long deadline=time+TimeUnit.MILLISECONDS.toNanos(retention+6000);
            ObjectNode closed=null;
            while(System.nanoTime()<deadline){
                try{
                    var m=a.read();
                    if("ROOM_UPDATE".equals(m.path("type").asText()) && "CLOSED".equals(m.path("payload").path("state").asText())){closed=m;break;}
                }catch(SocketTimeoutException ignored){}
            }
            long ms=TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-time);
            check(closed!=null,"room did not auto-close");
            check(!h.rooms.roomExists(old),"expired room still in registry");
            check(ms>=retention-300 && ms<=retention+6000,"cleanup delay "+ms);
            a.room=null; var c=h.peer();rejectedJoin(c,old);a.create();c.join(a.room);
            System.out.println((real?"Production":"Short test")+" finished-to-close ms="+ms);
        }
    }
    public static void lobbyHostStillCloses()throws Exception {
        try(var h=new Harness(30000)){
            var a=h.peer();var b=h.peer();var c=h.peer();a.create();b.join(a.room);String room=a.room;
            leave(a);b.waitFor("ROOM_UPDATE",m->"CLOSED".equals(m.path("payload").path("state").asText()));
            rejectedJoin(c,room);
        }
    }
    public static void main(String[] args)throws Exception{
        if(args.length==1&&args[0].equals("--real-60s")){automaticCleanup(60000,true);System.out.println("RESULT 1/1 PASS");return;}
        var checks=new LinkedHashMap<String,NetworkChecks.Check>();
        checks.put("disconnectAndReconnectNotice",Student3LifecycleChecks::disconnectAndReconnectNotice);
        checks.put("heartbeatDisconnectNotice",Student3LifecycleChecks::heartbeatDisconnectNotice);
        checks.put("bothLeaveCleanup",Student3LifecycleChecks::bothLeaveCleanup);
        checks.put("automaticCleanup",Student3LifecycleChecks::automaticCleanup);
        checks.put("lobbyHostStillCloses",Student3LifecycleChecks::lobbyHostStillCloses);
        for(var e:checks.entrySet()){e.getValue().run();System.out.println("PASS "+e.getKey());}
        System.out.println("RESULT "+checks.size()+"/"+checks.size()+" PASS (real loopback TCP)");
    }
}
