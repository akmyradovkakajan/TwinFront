package com.twinfront.server.tools;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import com.twinfront.server.net.HeartbeatState;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Scanner;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** 独立控制台测试端；正式 JavaFX 客户端、持久 UUID 和重连由集成阶段处理。 */
public class TestClient {
    private static final String PLAYER_ID = UUID.randomUUID().toString();
    private static final AtomicInteger IDS = new AtomicInteger();
    private static final ConcurrentHashMap<String,Pending> pending = new ConcurrentHashMap<>();
    private static final java.util.Set<String> events = ConcurrentHashMap.newKeySet();
    private static DataOutputStream out;
    private static volatile HeartbeatState heartbeat;
    private static volatile Socket connection;
    private static volatile String roomId;
    private static volatile boolean welcomed;
    private static volatile ObjectNode loading;
    private static SnapshotAssembler snapshots;
    // 仅记录控制台本方驻守关系，完整快照组装后才输出变化。
    private static final java.util.Map<String,String> garrisonStatus = new java.util.HashMap<>();
    private record Pending(ObjectNode message,long sentAt,boolean warned) {}

    public static void main(String[] args) throws IOException {
        String host=args.length>0?args[0]:System.getenv().getOrDefault("SERVER_HOST","127.0.0.1");
        int port=args.length>1?Integer.parseInt(args[1]):Integer.parseInt(System.getenv().getOrDefault("SERVER_PORT","7777"));
        try(Socket socket=new Socket()){
            socket.connect(new InetSocketAddress(host,port),5000);
            socket.setTcpNoDelay(true);
            connection=socket;
            heartbeat=new HeartbeatState(System.nanoTime());
            out=new DataOutputStream(socket.getOutputStream());
            DataInputStream in=new DataInputStream(socket.getInputStream());
            Thread.ofVirtual().start(()->receive(in));
            ObjectNode hello=Frames.message("HELLO");
            hello.withObject("/payload").put("clientVersion",Frames.APP_VERSION);
            request(hello);
            Thread.ofVirtual().start(TestClient::heartbeatAndTimeout);
            System.out.println("Commands: create | join CODE | faction OTTOMAN|BYZANTINE | ready | unready | start | load-test | load-fail | enter-keep COMMANDER-ID KEEP-ID | exit-keep COMMANDER-ID KEEP-ID | attack UNIT-ID[,UNIT-ID...] TARGET-ID | stop UNIT-ID | move UNIT-ID X Y | train BUILDING-ID WORKER | surrender | leave | retry REQ-ID | quit");
            Scanner input=new Scanner(System.in);
            while(input.hasNextLine()){
                String[] words=input.nextLine().trim().split("\\s+");
                if(words[0].equals("quit"))break;
                if(words[0].equals("retry")){
                    Pending saved=words.length==2?pending.get(words[1]):null;
                    if(saved==null)System.out.println("No pending request");
                    else{
                        pending.put(words[1],new Pending(saved.message(),System.nanoTime(),false));
                        transmit(saved.message());
                    }
                }else if(!welcomed) System.out.println("Wait for WELCOME");
                else command(words);
            }
        } catch(IOException e){System.err.println("Connection failed or closed: "+e.getMessage());throw e;}
    }
    private static void command(String[] w)throws IOException {
        String a=w.length>1?w[1].toUpperCase(java.util.Locale.ROOT):"";
        ObjectNode m;
        switch(w[0]){
            case "create"->m=Frames.message("CREATE_ROOM");
            case "join"->{m=Frames.message("JOIN_ROOM");m.put("roomId",a);}
            case "faction"->{m=Frames.message("SELECT_FACTION");m.withObject("/payload").put("factionId",a);}
            case "ready","unready"->{m=Frames.message("SET_READY");m.withObject("/payload").put("ready",w[0].equals("ready"));}
            case "start"->m=Frames.message("START_GAME");
            case "load-test","load-fail"->{
                ObjectNode state=loading;
                if(state==null){System.out.println("Wait for GAME_LOADING");return;}
                m=Frames.message("LOAD_READY");
                ObjectNode p=state.deepCopy();
                boolean success=false;
                if(w[0].equals("load-test")){
                    var local=OfficialMatchMetadata.loadDefault();
                    String expected=System.getenv().getOrDefault("SERVER_ASSET_MANIFEST_VERSION","TEST_ONLY");
                    success=(expected.equals("TEST_ONLY") || expected.matches("LOK-ASSET-[0-9a-f]{64}")) &&
                            local.mapId().equals(p.path("mapId").asText()) &&
                            local.mapVersion().equals(p.path("mapVersion").asText()) &&
                            local.mapHash().equals(p.path("mapHash").asText()) &&
                            local.balanceVersion().equals(p.path("balanceVersion").asText()) &&
                            expected.equals(p.path("assetManifestVersion").asText());
                    System.out.println("NETWORK TEST ONLY: local map/balance and manifest version checked; no JavaFX asset acceptance.");
                }
                m.set("payload",p.put("success",success));
            }
            case "enter-keep","exit-keep"->{
                if(w.length!=3){System.out.println("Usage: "+w[0]+" COMMANDER-ID KEEP-ID");return;}
                m=Frames.message(w[0].equals("enter-keep")?"ENTER_KEEP":"EXIT_KEEP");
                m.withObject("/payload").put("commanderId",w[1]).put("keepId",w[2]);
            }
            case "attack"->{
                if(w.length!=3){System.out.println("Usage: attack UNIT-ID[,UNIT-ID...] TARGET-ID");return;}
                m=Frames.message("ATTACK");
                var p=m.withObject("/payload").put("targetId",w[2]);
                if(w[1].contains(",")){
                    var ids=p.putArray("unitIds");
                    for(String id:w[1].split(",",-1))ids.add(id);
                }else p.put("unitId",w[1]);
            }
            case "stop"->{if(w.length!=2){System.out.println("Usage: stop UNIT-ID");return;}
                m=Frames.message("STOP");m.withObject("/payload").put("unitId",w[1]);}
            case "move"->{
                if(w.length!=4){System.out.println("Usage: move UNIT-ID X Y");return;}
                try{m=Frames.message("MOVE_UNIT");m.withObject("/payload").put("unitId",w[1]).put("targetX",Integer.parseInt(w[2])).put("targetY",Integer.parseInt(w[3]));}
                catch(NumberFormatException e){System.out.println("Expected integer coordinates");return;}
            }
            case "train"->{if(w.length!=3){System.out.println("Usage: train BUILDING-ID UNIT-TYPE");return;}
                m=Frames.message("TRAIN");m.withObject("/payload").put("buildingId",w[1]).put("unitType",w[2]);}
            case "surrender"->m=Frames.message("SURRENDER");
            case "leave"->m=Frames.message("LEAVE_ROOM");
            default->{System.out.println("Unknown command");return;}
        }
        if(!w[0].equals("create")&&!w[0].equals("join")){
            if(roomId==null){System.out.println("Join a room first");return;}m.put("roomId",roomId);
        }
        request(m);
    }
    private static void request(ObjectNode m)throws IOException{
        String req="req-"+IDS.incrementAndGet();m.put("requestId",req);m.put("playerId",PLAYER_ID);
        pending.put(req,new Pending(m.deepCopy(),System.nanoTime(),false));transmit(m);
    }
    private static synchronized void transmit(ObjectNode m)throws IOException{Frames.write(out,m);}
    private static void receive(DataInputStream in){
        try{
            while(true){
                ObjectNode m=Frames.read(in);
                String type=m.path("type").asText();
                if(m.path("protocolVersion").asInt()!=Frames.VERSION)continue;
                if(type.equals("PING") || type.equals("PONG")){
                    String id=m.path("requestId").isTextual()?m.path("requestId").textValue():null;
                    if(welcomed && PLAYER_ID.equals(m.path("playerId").asText()) &&
                            !m.has("roomId") && m.path("payload").isObject() && m.path("payload").isEmpty() &&
                            id!=null && !id.isBlank() && id.length()<=64) {
                        long now=System.nanoTime();
                        if(type.equals("PING") && heartbeat.receivePing(id,now)){
                            ObjectNode pong=Frames.message("PONG");
                            pong.put("requestId",id).put("playerId",PLAYER_ID);
                            transmit(pong);
                        } else if(type.equals("PONG")) heartbeat.receivePong(id,now);
                    }
                    continue;
                }
                if(m.has("requestId")){
                    String req=m.path("requestId").asText();
                    if(!PLAYER_ID.equals(m.path("playerId").asText())||pending.remove(req)==null)continue;
                    switch(type){
                        case "WELCOME"->{heartbeat=new HeartbeatState(System.nanoTime());welcomed=true;}
                        case "ROOM_CREATED"->roomId=m.path("roomId").asText();
                        case "JOIN_RESULT"->{if(m.path("payload").path("accepted").asBoolean())roomId=m.path("roomId").asText();}
                        case "ROOM_ACTION_RESULT"->{if(m.path("payload").path("accepted").asBoolean()&&
                                m.path("payload").path("action").asText().equals("LEAVE_ROOM"))roomId=null;}
                        default->{}
                    }
                }else if(m.has("eventId")){
                    if(roomId==null||!roomId.equals(m.path("roomId").asText())||(!type.equals("STATE_SNAPSHOT")&&!events.add(m.path("eventId").asText())))continue;
                    if(type.equals("ROOM_UPDATE")&&m.path("payload").path("state").asText().equals("CLOSED"))roomId=null;
                }
                if(type.equals("GAME_LOADING"))loading=(ObjectNode)m.path("payload").deepCopy();
                if(type.equals("GAME_STARTED")){
                    snapshots=new SnapshotAssembler(roomId);
                    garrisonStatus.clear();
                }
                if(type.equals("GAME_STARTED")||type.equals("ERROR")&&m.path("payload").has("loadingId"))loading=null;
                if(type.equals("STATE_SNAPSHOT")){
                    var p=snapshots==null?null:snapshots.accept(m);
                    if(p==null)continue;
                    long tick=p.path("matchTick").asLong();
                    printGarrisonChanges(p,tick);
                    if(tick==0 || tick%20==0 || p.path("status").asText().equals("FINISHED"))
                        System.out.println("<- STATE_SNAPSHOT tick="+tick+" players="+p.path("players").size()+
                                " units="+p.path("units").size()+" part="+p.path("partIndex").asInt(0)+"/"+p.path("partCount").asInt(1));
                    if(tick==0)for(var unit:p.path("units"))if(PLAYER_ID.equals(unit.path("ownerPlayerId").asText()))
                        System.out.println("Own unit "+unit.path("unitId").asText()+" "+unit.path("type").asText()+" position="+unit.path("position"));
                    if(tick==0)for(var building:p.path("buildings"))if(PLAYER_ID.equals(building.path("ownerPlayerId").asText()))
                        System.out.println("Own building "+building.path("buildingId").asText()+" "+building.path("type").asText());
                    continue;
                }
                if(type.equals("GAME_STARTED")||type.equals("RECONNECT_RESULT"))m.withObject("/payload").remove("reconnectToken");
                if(!type.equals("PONG"))System.out.println("<- "+m);
            }
        }catch(IOException e){System.out.println("Connection closed");System.exit(0);}
    }
    private static void printGarrisonChanges(ObjectNode snapshot,long tick){
        var seen=new java.util.HashSet<String>();
        for(var u:snapshot.path("units")){
            String type=u.path("type").asText();
            if(!PLAYER_ID.equals(u.path("ownerPlayerId").asText())||
                    !("sultan".equals(type)||"emperor".equals(type)))continue;
            String id=u.path("unitId").asText();seen.add(id);
            String keep=u.path("garrisonedInBuildingId").asText("");
            String previous=garrisonStatus.put(id,keep);
            if(!keep.equals(previous)&&(!keep.isEmpty()||previous!=null))
                System.out.println("<- GARRISON tick="+tick+" commander="+id+
                        (keep.isEmpty()?" outside keep; position="+u.path("position"):" inside keep="+keep));
        }
        for(var it=garrisonStatus.entrySet().iterator();it.hasNext();){
            var old=it.next();
            if(!seen.contains(old.getKey())){
                System.out.println("<- COMMANDER_REMOVED tick="+tick+" commander="+old.getKey());
                it.remove();
            }
        }
    }
    private static void heartbeatAndTimeout(){
        try{
            while(true){
                Thread.sleep(250);long now=System.nanoTime();
                if(heartbeat.expired(now)) {
                    System.out.println("Heartbeat timeout: connection closed");
                    connection.close();
                    return;
                }
                if(welcomed){
                    String id=heartbeat.nextPing(now);
                    if(id!=null){
                        ObjectNode ping=Frames.message("PING");
                        ping.put("requestId",id).put("playerId",PLAYER_ID);
                        transmit(ping);
                    }
                }
                pending.forEach((id,p)->{
                    if(now-p.sentAt()>=5_000_000_000L&&!p.warned()){
                        if(pending.replace(id,p,new Pending(p.message(),p.sentAt(),true)))
                            System.out.println("Request timed out: "+id+"; use retry "+id);
                    }
                });
            }
        }catch(IOException|InterruptedException ignored){}
    }
}
