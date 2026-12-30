package com.twinfront.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.twinfront.server.net.HeartbeatState;
import com.twinfront.server.net.ReconnectRegistry;
import com.twinfront.server.lifecycle.RoomRetention;
import com.twinfront.server.game.GameEngine;
import com.twinfront.shared.game.GameCommand;
import com.twinfront.shared.game.CommandResult;
import com.twinfront.shared.game.GameEvent;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import com.twinfront.shared.protocol.GameWireAdapter;
import java.io.IOException;
import java.util.List;
import java.util.ArrayList;
import java.util.concurrent.TimeUnit;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.model.FactionType;
import com.twinfront.shared.protocol.Frames;
import java.security.SecureRandom;
import java.util.BitSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Task 3–7：V2握手、双人大厅、加载、现有引擎路由与重连。状态变化在同一锁内完成。 */
class RoomService {
    private static final Logger LOG = LoggerFactory.getLogger(RoomService.class);
    private static final int CODE_SPACE = 900000;
    private static final int REQUESTS_PER_SECOND = 30;
    private static final int MAX_CACHED_REQUESTS = 65536; // 30/s × 30min + 握手/心跳余量
    private static final Set<String> TOP_FIELDS = Set.of("protocolVersion","type","requestId","playerId","roomId","payload");
    // UUID 仅用于连接绑定及房间隔离，不是身份认证凭证。
    private final Map<String, ClientSession> activePlayers = new HashMap<>();
    private final Map<String, Room> rooms = new HashMap<>();
    private final BitSet usedCodes = new BitSet(CODE_SPACE);
    private final SecureRandom random = new SecureRandom();
    private long eventSequence;
    private final OfficialMatchMetadata metadata;
    private final GameWireAdapter adapter;
    private final String assetVersion;
    private final long loadingNanos;
    private final ReconnectRegistry reconnect = new ReconnectRegistry();
    private final RoomRetention retention;
    @FunctionalInterface
    interface EngineFactory {
        GameEngine create(String roomId, GameEngine.PlayerSpec first, GameEngine.PlayerSpec second) throws IOException;
    }
    private final EngineFactory engineFactory;
    private static final long TICK_NANOS = 50_000_000L;
    private static final Set<String> COMMANDS = Set.of("MOVE_UNIT","GATHER","BUILD","RESUME_BUILD",
            "TRAIN","ATTACK","STOP","SURRENDER","SET_GATE","ENTER_KEEP","EXIT_KEEP");

    RoomService() { this(defaultMetadata(), "TEST_ONLY", TimeUnit.SECONDS.toNanos(30)); }
    RoomService(OfficialMatchMetadata metadata, String assetVersion, long loadingNanos) {
        this(metadata,assetVersion,loadingNanos,RoomRetention.DEFAULT_RETENTION_NANOS);
    }
    // Package-private timing seam for real TCP lifecycle regression; production remains 60 seconds.
    RoomService(OfficialMatchMetadata metadata, String assetVersion, long loadingNanos,long retentionNanos) {
        this(metadata,assetVersion,loadingNanos,retentionNanos,GameEngine::createDefault);
    }
    // 仅包内测试注入确定性场景，正式启动路径始终加载官方地图。
    RoomService(OfficialMatchMetadata metadata, String assetVersion, long loadingNanos,long retentionNanos,
                EngineFactory engineFactory) {
        this.engineFactory = java.util.Objects.requireNonNull(engineFactory);
        this.retention = new RoomRetention(retentionNanos);
        this.metadata = metadata;
        this.adapter = new GameWireAdapter(metadata);
        if (assetVersion == null || assetVersion.isBlank() || assetVersion.length() > 128 || loadingNanos <= 0)
            throw new IllegalArgumentException("Invalid loading configuration");
        this.assetVersion = assetVersion;
        this.loadingNanos = loadingNanos;
    }
    private static OfficialMatchMetadata defaultMetadata() {
        try { return OfficialMatchMetadata.loadDefault(); }
        catch (IOException e) { throw new IllegalStateException("Official configuration unavailable", e); }
    }

    /** 独立于Socket读取，恶意半包或持续无效流量不能延长连接。 */
    synchronized void checkHeartbeat(ClientSession s) {
        if (s.isClosed()) return;
        long now = System.nanoTime();
        if (s.heartbeat.expired(now)) {
            LOG.info("Heartbeat timeout: roomId={} event=DISCONNECTED tick=0", s.room == null ? "-" : s.room.id);
            s.close();
            disconnected(s);
            return;
        }
        if (s.playerId != null) {
            String request = s.heartbeat.nextPing(now);
            if (request != null) {
                ObjectNode ping = Frames.message("PING");
                ping.put("requestId", request).put("playerId", s.playerId);
                s.send(ping);
            }
        }
    }

    synchronized void handle(ClientSession s, ObjectNode m) {
        if (s.isClosed()) return;
        if (s.heartbeat.expired(System.nanoTime())) { checkHeartbeat(s); return; }
        String requestId = text(m.get("requestId"), 64);
        String type = text(m.get("type"), 128);
        if (requestId == null || type == null || !m.path("payload").isObject() ||
                !m.path("protocolVersion").isIntegralNumber() || !fieldsAllowed(m, TOP_FIELDS)) {
            send(s, error(s,m,"BAD_REQUEST","Invalid message envelope")); return;
        }
        if (!m.path("protocolVersion").canConvertToInt() || m.path("protocolVersion").intValue() != Frames.VERSION) {
            send(s, error(s,m,"VERSION_MISMATCH","Use protocol V2")); return;
        }
        String id = text(m.get("playerId"), 64);
        if (!validUuid(id)) { send(s,error(s,m,"BAD_REQUEST","Invalid playerId")); return; }
        if (s.playerId != null && !s.playerId.equals(id)) {
            send(s,error(s,m,"BAD_REQUEST","Player identity does not match connection")); return;
        }
        if (s.playerId == null && !"HELLO".equals(type)) {
            send(s,error(s,m,"INVALID_STATE","Send HELLO first")); return;
        }
        ObjectNode payload = (ObjectNode)m.get("payload");
        boolean heartbeat = "PING".equals(type) || "PONG".equals(type);
        // 心跳不占30条/秒普通命令额度；独立防洪上限为内部防护。
        if (heartbeat && !withinRate(s.heartbeatTimes, 16)) { s.close(); return; }
        if ("PONG".equals(type)) {
            if (!payload.isEmpty() || m.has("roomId") ||
                    !s.heartbeat.receivePong(requestId, System.nanoTime())) {
                send(s,error(s,m,"BAD_REQUEST","Invalid or unmatched heartbeat response"));
            }
            return; // 响应不产生再次响应或普通请求缓存
        }
        ObjectNode pending = s.pendingCommands.get(requestId);
        if (pending != null) {
            if (!pending.equals(m)) send(s,error(s,m,"BAD_REQUEST","requestId already pending with different content"));
            return;
        }
        ClientSession.Cached cached = s.responses.get(requestId);
        // 重试只回放原最终响应，不重新执行或广播。
        if (cached != null) {
            if (cached.request().equals(m)) send(s,cached.response());
            else send(s,error(s,m,"BAD_REQUEST","requestId already used with different content"));
            return;
        }
        // 缓存上限为本地实现防护（非新的游戏要求）；不逐出旧ID，避免重复执行。
        if (s.responses.size() >= MAX_CACHED_REQUESTS) { s.close(); return; }
        if ("PING".equals(type)) {
            if (!payload.isEmpty() || (m.has("roomId") && !matchesRoom(s,m))) {
                complete(s,m,error(s,m,"BAD_REQUEST","Invalid heartbeat")); return;
            }
            if (!s.heartbeat.receivePing(requestId, System.nanoTime())) { s.close(); return; }
            complete(s,m,response(s,m,"PONG")); return;
        }
        if (!withinRate(s.requestTimes, REQUESTS_PER_SECOND)) {
            complete(s,m,error(s,m,"RATE_LIMIT","Maximum 30 new requests per second")); return;
        }

        switch (type) {
            case "HELLO" -> hello(s,m,payload);
            case "CREATE_ROOM" -> create(s,m,payload);
            case "JOIN_ROOM" -> join(s,m,payload);
            case "RECONNECT" -> reconnect(s,m,payload);
            case "LEAVE_ROOM", "SELECT_FACTION", "SET_READY", "START_GAME", "LOAD_READY" -> {
                if (!matchesRoom(s,m)) { complete(s,m,error(s,m,"INVALID_STATE","Not a member of this room")); return; }
                if ((s.room.loadingId != null || s.room.engine != null) &&
                        (type.equals("SELECT_FACTION") || type.equals("SET_READY"))) {
                    complete(s,m,error(s,m,"INVALID_STATE","Faction and readiness are locked")); return;
                }
                switch (type) {
                    case "LEAVE_ROOM" -> {
                        if (!payload.isEmpty()) { complete(s,m,error(s,m,"BAD_REQUEST","Expected empty payload")); return; }
                        if (s.room.engine != null && !s.room.finished) {
                            complete(s,m,error(s,m,"INVALID_STATE","Use SURRENDER during a match")); return;
                        }
                        complete(s,m,action(s,m)); leave(s);
                    }
                    case "SELECT_FACTION" -> selectFaction(s,m,payload);
                    case "SET_READY" -> setReady(s,m,payload);
                    case "START_GAME" -> start(s,m,payload);
                    case "LOAD_READY" -> loadReady(s,m,payload);
                }
            }
            default -> {
                if (COMMANDS.contains(type)) queueCommand(s,m,payload,type);
                else complete(s,m,error(s,m,"BAD_REQUEST","Unsupported or unknown message type"));
            }
        }
    }

    /** 加载期间保持 READY，加载轮次ID防止旧确认误开新局。 */
    private void start(ClientSession s,ObjectNode m,ObjectNode p) {
        Room r=s.room;
        if (!p.isEmpty()) { complete(s,m,error(s,m,"BAD_REQUEST","Expected empty payload")); return; }
        if (r.players.getFirst()!=s) { complete(s,m,error(s,m,"NOT_HOST","Only host can start")); return; }
        if (!r.state().equals("READY") || r.loadingId!=null) {
            complete(s,m,error(s,m,"INVALID_STATE","Room must be ready and not loading")); return;
        }
        r.loadingId=UUID.randomUUID().toString();
        r.loadDeadline=System.nanoTime()+loadingNanos;
        r.loaded.clear();
        complete(s,m,action(s,m));
        ObjectNode e=event(r,"GAME_LOADING");
        e.set("payload",loadMetadata(r));
        r.broadcast(e); broadcastUpdate(r,r.state());
        String attempt=r.loadingId; r.workerId=attempt;
        Thread.ofVirtual().start(()->runRoom(r,attempt));
    }

    private ObjectNode loadMetadata(Room r) {
        return Frames.JSON.createObjectNode().put("loadingId",r.loadingId).put("mapId",metadata.mapId())
                .put("mapVersion",metadata.mapVersion()).put("mapHash",metadata.mapHash())
                .put("balanceVersion",metadata.balanceVersion()).put("assetManifestVersion",assetVersion);
    }

    private void loadReady(ClientSession s,ObjectNode m,ObjectNode p) {
        Room r=s.room;
        if (r.loadingId==null || !r.loadingId.equals(p.path("loadingId").asText())) {
            complete(s,m,error(s,m,"INVALID_STATE","No matching loading attempt")); return;
        }
        if (System.nanoTime()-r.loadDeadline>=0) {
            complete(s,m,error(s,m,"INVALID_STATE","Loading expired")); cancelLoading(r,"LOAD_TIMEOUT",true); return;
        }
        if (!fieldsAllowed(p,Set.of("loadingId","mapId","mapVersion","mapHash","balanceVersion","assetManifestVersion","success"))
                || !p.path("success").isBoolean()) {
            complete(s,m,error(s,m,"BAD_REQUEST","Invalid load confirmation")); return;
        }
        if (!p.path("success").booleanValue()) {
            complete(s,m,action(s,m)); cancelLoading(r,"LOAD_FAILED",true); return;
        }
        ObjectNode expected=loadMetadata(r);
        for (var it=expected.fieldNames();it.hasNext();) {
            String key=it.next();
            if (!expected.get(key).equals(p.get(key))) {
                complete(s,m,error(s,m,"VERSION_MISMATCH","Loading metadata mismatch"));
                cancelLoading(r,"VERSION_MISMATCH",true); return;
            }
        }
        if (!r.loaded.add(s.playerId)) { complete(s,m,action(s,m)); return; }
        if (r.loaded.size()!=2) { complete(s,m,action(s,m)); return; }
        try {
            var a=r.players.get(0); var b=r.players.get(1);
            GameEngine engine=engineFactory.create(r.id,new GameEngine.PlayerSpec(a.playerId,1,FactionType.valueOf(a.faction)),
                    new GameEngine.PlayerSpec(b.playerId,2,FactionType.valueOf(b.faction)));
            // 初始化可能耗时；不得在截止后开始。
            if (System.nanoTime()-r.loadDeadline>=0) {
                complete(s,m,error(s,m,"INVALID_STATE","Loading expired")); cancelLoading(r,"LOAD_TIMEOUT",true); return;
            }
            adapter.snapshotData(engine.snapshot());
            r.engine=engine;
        } catch (IOException | RuntimeException ex) {
            LOG.warn("Match initialization failed: roomId={}",r.id,ex);
            complete(s,m,error(s,m,"INVALID_STATE","Match initialization failed")); cancelLoading(r,"LOAD_FAILED",true); return;
        }
        ObjectNode common=loadMetadata(r);
        r.loadingId=null; r.loaded.clear(); r.tick=r.engine.snapshot().tick();
        complete(s,m,action(s,m));
        for (int i=0;i<r.players.size();i++) {
            ClientSession player=r.players.get(i);
            var grant=reconnect.issue(key(r,player.playerId),i+1);
            ObjectNode started=event(r,"GAME_STARTED");
            started.set("payload", common.deepCopy().put("slot",i+1).put("reconnectToken",grant.token()));
            player.send(started);
        }
        broadcastUpdate(r,r.state());
        sendSnapshot(r,r.engine.snapshot(),null);
        r.nextTick=System.nanoTime()+TICK_NANOS;
    }

    private void cancelLoading(Room r,String reason,boolean update) {
        if (r.loadingId==null) return;
        String id=r.loadingId;
        r.loadingId=null; r.loaded.clear(); r.players.forEach(p->p.ready=false);
        ObjectNode failure=event(r,"ERROR");
        failure.withObject("/payload").put("code",reason).put("message","Match loading cancelled").put("loadingId",id);
        r.broadcast(failure);
        if (update) broadcastUpdate(r,"WAITING");
    }

    private void runRoom(Room r,String attempt) {
        try {
            while (true) {
                boolean finished;
                synchronized(this) {
                    if (rooms.get(r.id)!=r || !attempt.equals(r.workerId)) return;
                    if (r.finished) {
                        // The existing room worker remains alive until the finished room is released.
                        // All retention checks and closeRoom calls use the RoomService lock.
                        for (String id:retention.collectDue(System.nanoTime())) {
                            Room due=rooms.get(id);
                            if(due!=null&&due.finished)closeRoom(due);
                        }
                        if(rooms.get(r.id)!=r)return;
                    } else if (r.engine==null) {
                        if (!attempt.equals(r.loadingId)) return;
                        if (System.nanoTime()-r.loadDeadline>=0) { cancelLoading(r,"LOAD_TIMEOUT",true); return; }
                    } else if (System.nanoTime()-r.nextTick>=0) {
                        // 每帧统一处理指令及到期断线，再交给已有权威引擎结算。
                        tickRoom(r);
                        r.nextTick+=TICK_NANOS;
                        // 过载时限制追赶，不伪造逻辑Tick；正式并发性能待实测。
                        if (System.nanoTime()-r.nextTick>4*TICK_NANOS) r.nextTick=System.nanoTime()+TICK_NANOS;
                    }
                    finished=r.finished;
                }
                Thread.sleep(finished?50:5);
            }
        } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
        catch (RuntimeException ex) {
            LOG.error("Room tick failed: roomId={}",r.id,ex);
            synchronized(this) { if (rooms.get(r.id)==r) closeRoom(r); }
        }
    }

    private void queueCommand(ClientSession s,ObjectNode m,ObjectNode p,String type) {
        if (!matchesRoom(s,m) || s.room.engine==null) {
            complete(s,m,commandResult(s,m,CommandResult.reject(CommandResult.Code.INVALID_STATE,"Match not started"))); return;
        }
        Room r=s.room;
        if (r.finished) { complete(s,m,commandResult(s,m,CommandResult.reject(CommandResult.Code.MATCH_ENDED,"Match finished"))); return; }
        GameWireAdapter.Decoded decoded;
        try { decoded=adapter.decode(type,p); }
        catch (IllegalArgumentException ex) {
            complete(s,m,commandResult(s,m,CommandResult.reject(CommandResult.Code.BAD_REQUEST,ex.getMessage()))); return;
        }
        if (r.commands.size()>=256) {
            complete(s,m,commandResult(s,m,CommandResult.reject(CommandResult.Code.QUEUE_FULL,"Room command queue full"))); return;
        }
        s.pendingCommands.put(m.path("requestId").asText(),m.deepCopy());
        r.commands.add(new Room.PendingCommand(s.playerId,m.deepCopy(),decoded));
    }

    private ObjectNode commandResult(ClientSession s,ObjectNode m,CommandResult result) {
        ObjectNode response=response(s,m,"COMMAND_RESULT");
        response.set("payload",adapter.resultData(result)); return response;
    }

    private void tickRoom(Room r) {
        for (var due:reconnect.collectExpired(r.id,System.nanoTime())) r.engine.disconnectTimeout(due.playerId());
        while (!r.commands.isEmpty()) {
            var pending=r.commands.removeFirst();
            ClientSession player=r.players.stream().filter(x->x.playerId.equals(pending.playerId())).findFirst().orElseThrow();
            var decoded=pending.decoded();
            ObjectNode reply;
            if (decoded.grouped()) {
                Map<Long,CommandResult> results=new java.util.LinkedHashMap<>();
                if (decoded.type()==GameCommand.Type.MOVE_UNIT) {
                    results=r.engine.moveGroup(player.playerId,decoded.commands().stream().map(GameCommand::actorId).toList(),
                            decoded.commands().getFirst().position());
                } else for (var c:decoded.commands()) results.put(c.actorId(),r.engine.execute(player.playerId,c));
                boolean all=results.values().stream().allMatch(CommandResult::accepted);
                reply=commandResult(player,pending.request(),all?CommandResult.ok():results.values().stream()
                        .filter(x->!x.accepted()).findFirst().orElseThrow());
                var list=reply.withObject("/payload").putArray("results");
                results.forEach((id,v)->list.add(adapter.resultData(v).put("unitId",GameWireAdapter.entityId(id))));
            } else reply=commandResult(player,pending.request(),r.engine.execute(player.playerId,decoded.commands().getFirst()));
            player.pendingCommands.remove(pending.request().path("requestId").asText());
            complete(player,pending.request(),reply);
        }
        var update=r.engine.advanceTick(); r.tick=update.tick();
        for (var item:update.events()) {
            if (item.type()==GameEvent.Type.GAME_OVER) continue; // 终局只发统一GAME_OVER
            r.broadcast(gameEventFrame(r,item));
        }
        if (update.snapshot()!=null) {
            sendSnapshot(r,update.snapshot(),null);
            if (update.snapshot().outcome()!=null) {
                r.finished=true; reconnect.invalidateRoom(r.id);
                retention.markFinished(r.id,Set.of(r.players.get(0).playerId,r.players.get(1).playerId),System.nanoTime());
                ObjectNode over=event(r,"GAME_OVER");
                over.set("payload",adapter.outcomeData(update.snapshot().outcome())); r.broadcast(over);
                broadcastUpdate(r,r.state());
                // 终局释放游戏请求缓存；后续新指令仍返回MATCH_ENDED。
                r.players.forEach(p->{p.responses.entrySet().removeIf(x->COMMANDS.contains(x.getValue().request().path("type").asText()));p.pendingCommands.clear();});
                // Disconnect is not a confirmed LEAVE_ROOM. Keep the finished room until
                // both explicit confirmations or the original 60-second deadline.
                for (ClientSession p:r.players) if(p.isClosed() && p.room==r) reset(p);
            }
        }
    }

    // 统一事件投影，保留Shared类型化驻守数据，不重定义Student 2规则。
    synchronized ObjectNode gameEventFrame(Room room, GameEvent item) {
        return event(room,"GAME_EVENT").set("payload",adapter.eventData(item));
    }

    private void sendSnapshot(Room r,com.twinfront.shared.game.GameSnapshot snap,ClientSession target) {
        ObjectNode frame=event(r,"STATE_SNAPSHOT");
        frame.set("payload",adapter.snapshotData(snap));
        for (ObjectNode part:SnapshotFrames.split(frame)) {
            part.put("eventId","event-"+(++eventSequence));
            if (target==null) r.broadcast(part); else target.send(part);
        }
    }

    private static ReconnectRegistry.PlayerKey key(Room room,String player) {
        return new ReconnectRegistry.PlayerKey(room.id,player);
    }

    private void reconnect(ClientSession s,ObjectNode m,ObjectNode p) {
        String id=text(m.get("roomId"),6);
        Room r=id==null?null:rooms.get(id);
        String token=text(p.get("reconnectToken"),64);
        ObjectNode reply=response(s,m,"RECONNECT_RESULT");
        var data=reply.withObject("/payload");
        if (s.room!=null || r==null || r.engine==null || r.finished || p.size()!=1 || token==null) {
            data.put("accepted",false).put("code","INVALID_STATE");
            send(s,reply); return;
        }
        int slot=-1;
        for(int i=0;i<r.players.size();i++) if(r.players.get(i).playerId.equals(s.playerId)&&r.players.get(i).isClosed()) slot=i;
        if(slot<0) { data.put("accepted",false).put("code","INVALID_STATE"); send(s,reply); return; }
        ClientSession old=r.players.get(slot);
        // 同一比赛的请求ID跨重连仍须唯一，避免新HELLO与旧指令冲突。
        boolean collision=old.pendingCommands.keySet().stream().anyMatch(s.responses::containsKey) ||
                old.responses.entrySet().stream().anyMatch(e->COMMANDS.contains(e.getValue().request().path("type").asText())&&
                        s.responses.containsKey(e.getKey()));
        if(collision || old.pendingCommands.containsKey(m.path("requestId").asText()) ||
                old.responses.containsKey(m.path("requestId").asText())) {
            data.put("accepted",false).put("code","BAD_REQUEST");send(s,reply);return;
        }
        var result=reconnect.redeem(key(r,s.playerId),token,System.nanoTime());
        if(result.status()!=ReconnectRegistry.Status.OK) {
            data.put("accepted",false).put("code",result.status().name()); send(s,reply); return;
        }
        // 仅延续本局的玩法请求；新连接HELLO等请求ID不得重用玩法ID。
        old.responses.forEach((req,c)->{if(COMMANDS.contains(c.request().path("type").asText()))s.responses.put(req,c);});
        s.pendingCommands.putAll(old.pendingCommands);
        old.responses.clear(); old.pendingCommands.clear(); old.room=null;
        s.room=r;s.faction=old.faction;s.ready=old.ready;r.players.set(slot,s);
        data.put("accepted",true).put("code","OK").put("slot",slot+1).put("reconnectToken",result.grant().token());
        // 不缓存或日志输出明文令牌；旧令牌立即失效。
        send(s,reply);
        sendSnapshot(r,r.engine.snapshot(),s);
        notifyOpponent(r,s,"PLAYER_RECONNECTED");
    }

    private void notifyOpponent(Room r,ClientSession subject,String type) {
        ObjectNode notice=event(r,"GAME_EVENT");
        var payload=notice.withObject("/payload").put("eventType",type).put("playerId",subject.playerId)
                .put("detail","PLAYER_DISCONNECTED".equals(type)?"Player disconnected":"Player reconnected");
        if ("PLAYER_DISCONNECTED".equals(type)) payload.put("reconnectWindowSeconds",30);
        for (ClientSession peer:r.players)
            if (peer!=subject && peer.room==r && !peer.isClosed()) peer.send(notice);
        broadcastUpdate(r,r.state()); // FR-059：同步双方连接状态，不公开令牌。
    }





    private void hello(ClientSession s,ObjectNode m,ObjectNode p) {
        if (s.playerId != null || m.has("roomId") || !p.has("clientVersion") || p.size()!=1 ||
                text(p.get("clientVersion"),128)==null) {
            complete(s,m,error(s,m,"BAD_REQUEST","Invalid HELLO")); return;
        }
        if (!Frames.APP_VERSION.equals(p.path("clientVersion").textValue())) {
            complete(s,m,error(s,m,"VERSION_MISMATCH","Incompatible client version")); return;
        }
        String id=m.path("playerId").textValue();
        if (activePlayers.containsKey(id)) {
            complete(s,m,error(s,m,"INVALID_STATE","Player ID already connected")); return;
        }
        s.playerId=id;
        s.heartbeat=new HeartbeatState(System.nanoTime());
        activePlayers.put(id,s);
        ObjectNode r=response(s,m,"WELCOME");
        r.withObject("/payload").put("serverVersion",Frames.APP_VERSION);
        complete(s,m,r);
    }

    private void create(ClientSession s,ObjectNode m,ObjectNode p) {
        if (m.has("roomId") || !p.isEmpty()) { complete(s,m,error(s,m,"BAD_REQUEST","Invalid CREATE_ROOM")); return; }
        if (s.room != null || reserved(s.playerId)) { complete(s,m,error(s,m,"INVALID_STATE","Already in a room or reserved match slot")); return; }
        String id=newRoomId();
        if (id==null) { complete(s,m,error(s,m,"INVALID_STATE","Room code space exhausted")); return; }
        Room room=new Room(id); rooms.put(id,room); room.players.add(s); s.room=room;
        ObjectNode r=response(s,m,"ROOM_CREATED"); r.put("roomId",id);
        complete(s,m,r); broadcastUpdate(room,room.state());
    }

    private void join(ClientSession s,ObjectNode m,ObjectNode p) {
        String id=text(m.get("roomId"),6);
        if (id==null || !id.matches("[1-9][0-9]{5}") || !p.isEmpty()) {
            complete(s,m,error(s,m,"BAD_REQUEST","Room code must contain six digits, first non-zero")); return;
        }
        if (s.room != null || reserved(s.playerId)) { complete(s,m,error(s,m,"INVALID_STATE","Already in a room or reserved match slot")); return; }
        Room room=rooms.get(id);
        String code=room==null||room.finished?"ROOM_NOT_FOUND":room.players.size()>=2?"ROOM_FULL":room.engine!=null?"ROOM_NOT_FOUND":"OK";
        ObjectNode r=response(s,m,"JOIN_RESULT");
        r.withObject("/payload").put("accepted",code.equals("OK")).put("code",code)
                .put("message",switch(code){case "OK"->"Joined";case "ROOM_FULL"->"Room is full";default->"Room not found";});
        if (!code.equals("OK")) { complete(s,m,r); return; }
        room.players.add(s); s.room=room;
        complete(s,m,r); broadcastUpdate(room,room.state());
    }

    private void selectFaction(ClientSession s,ObjectNode m,ObjectNode p) {
        String faction=text(p.get("factionId"),128);
        if (p.size()!=1 || faction==null) { complete(s,m,error(s,m,"BAD_REQUEST","Expected factionId")); return; }
        try { FactionType.valueOf(faction); }
        catch (IllegalArgumentException e) { complete(s,m,error(s,m,"INVALID_FACTION","Use OTTOMAN or BYZANTINE")); return; }
        boolean changed=!faction.equals(s.faction);
        s.faction=faction;
        if (changed) s.room.players.forEach(player->player.ready=false);
        complete(s,m,action(s,m));
        ObjectNode e=event(s.room,"FACTION_CHANGED");
        e.withObject("/payload").put("playerId",s.playerId).put("factionId",s.faction);
        s.room.broadcast(e); broadcastUpdate(s.room,s.room.state());
    }

    private void setReady(ClientSession s,ObjectNode m,ObjectNode p) {
        if (p.size()!=1 || !p.path("ready").isBoolean()) { complete(s,m,error(s,m,"BAD_REQUEST","Expected boolean ready")); return; }
        if (s.faction==null) { complete(s,m,error(s,m,"INVALID_STATE","Select a faction first")); return; }
        s.ready=p.path("ready").booleanValue();
        complete(s,m,action(s,m));
        ObjectNode e=event(s.room,"READY_CHANGED");
        e.withObject("/payload").put("playerId",s.playerId).put("ready",s.ready);
        s.room.broadcast(e); broadcastUpdate(s.room,s.room.state());
    }

    synchronized void disconnected(ClientSession s) {
        if (s.playerId!=null) activePlayers.remove(s.playerId,s);
        Room r=s.room;
        if (r!=null && r.engine!=null && !r.finished) {
            // 保留槽位及玩法请求缓存；重复回调不延长30秒期限。
            if(reconnect.markDisconnected(key(r,s.playerId),System.nanoTime()))
                notifyOpponent(r,s,"PLAYER_DISCONNECTED");
            return;
        }
        if(r!=null && r.finished) reset(s); // transport loss is not explicit confirmation
        else leave(s);
        s.responses.clear(); s.pendingCommands.clear(); s.requestTimes.clear(); s.heartbeatTimes.clear();
    }

    synchronized boolean roomExists(String id) { return rooms.containsKey(id); }

    private boolean reserved(String id) {
        return rooms.values().stream().anyMatch(r->r.engine!=null && !r.finished &&
                r.players.stream().anyMatch(p->id.equals(p.playerId)));
    }

    /** 大厅房主离开立即关闭；终局双方离开或60秒后释放。 */
    private void leave(ClientSession s) {
        Room room=s.room; if(room==null)return;
        if(room.finished) {
            // Preserve the other player's result screen and allow this connection to enter a fresh room.
            // Do not remove/reindex the original finished roster or reset the other player.
            boolean both=retention.confirmLeave(room.id,s.playerId,System.nanoTime());
            reset(s);s.pendingCommands.clear();
            if(both)closeRoom(room);
            else broadcastUpdate(room,"FINISHED");
            return;
        }
        if(room.loadingId!=null) cancelLoading(room,"LOAD_FAILED",false);
        if(room.players.getFirst()==s) closeRoom(room);
        else {
            room.players.remove(s); reset(s);
            room.players.forEach(p->p.ready=false);
            broadcastUpdate(room,"WAITING");
        }
    }

    private void closeRoom(Room room) {
        if(!rooms.remove(room.id,room))return;
        retention.forget(room.id); reconnect.invalidateRoom(room.id); room.commands.clear();
        ObjectNode closed=event(room,"ROOM_UPDATE");
        room.putState(closed.withObject("/payload"),"CLOSED");
        // A first leaver may already own a NEW room: never broadcast or reset that session here.
        room.players.stream().filter(p->p.room==room).forEach(p->{
            p.send(closed);reset(p);p.pendingCommands.clear();
        });
        room.players.clear();room.loaded.clear();room.loadingId=null;room.workerId=null;room.engine=null;
    }

    private static void reset(ClientSession s){s.room=null;s.faction=null;s.ready=false;}

    private String newRoomId(){
        if(usedCodes.cardinality()==CODE_SPACE)return null;
        int pos=random.nextInt(CODE_SPACE);
        int free=usedCodes.nextClearBit(pos);
        if(free>=CODE_SPACE)free=usedCodes.nextClearBit(0);
        usedCodes.set(free);
        return Integer.toString(100000+free);
    }
    private static boolean matchesRoom(ClientSession s,ObjectNode m) {
        return s.room!=null && m.path("roomId").isTextual() && s.room.id.equals(m.path("roomId").textValue());
    }
    private static boolean fieldsAllowed(ObjectNode m, Set<String> allowed){
        var it=m.fieldNames();while(it.hasNext())if(!allowed.contains(it.next()))return false;return true;
    }
    private static String text(JsonNode n,int limit){
        if(n==null||!n.isTextual())return null;
        String v=n.textValue();
        return v.isBlank()||v.length()>limit||v.chars().anyMatch(Character::isISOControl)?null:v;
    }
    private static boolean validUuid(String id){
        if(id==null)return false;
        try{return UUID.fromString(id).toString().equals(id);}catch(IllegalArgumentException e){return false;}
    }
    private static boolean withinRate(java.util.ArrayDeque<Long> times,int limit){
        long now=System.nanoTime();
        while(!times.isEmpty()&&now-times.peekFirst()>=1_000_000_000L)times.removeFirst();
        if(times.size()>=limit)return false;
        times.addLast(now);return true;
    }
    private static ObjectNode response(ClientSession s,ObjectNode req,String type){
        ObjectNode r=Frames.message(type);
        String requestId=text(req.get("requestId"),64);
        if(requestId!=null)r.put("requestId",requestId);
        String id=s.playerId!=null?s.playerId:text(req.get("playerId"),64);
        if(validUuid(id))r.put("playerId",id);
        String room=text(req.get("roomId"),6);
        if(room!=null&&room.matches("[1-9][0-9]{5}"))r.put("roomId",room);
        return r;
    }
    private static ObjectNode error(ClientSession s,ObjectNode m,String code,String message){
        ObjectNode r=response(s,m,"ERROR");r.withObject("/payload").put("code",code).put("message",message);return r;
    }
    private static ObjectNode action(ClientSession s,ObjectNode m){
        ObjectNode r=response(s,m,"ROOM_ACTION_RESULT");
        r.withObject("/payload").put("action",m.path("type").textValue()).put("accepted",true).put("code","OK").put("message","Accepted");
        return r;
    }
    private static void cache(ClientSession s,ObjectNode m,ObjectNode r){
        // RECONNECT请求含明文凭据，成功、失败及限流路径均不得进入普通缓存。
        if("RECONNECT".equals(m.path("type").asText()) || m.path("payload").has("reconnectToken")) return;
        if(s.responses.size()<MAX_CACHED_REQUESTS)s.responses.put(m.path("requestId").textValue(),new ClientSession.Cached(m.deepCopy(),r.deepCopy()));
    }
    private static void complete(ClientSession s,ObjectNode m,ObjectNode r){cache(s,m,r);send(s,r);}
    private static void send(ClientSession s,ObjectNode r){
        if (!"PONG".equals(r.path("type").asText())) LOG.info("roomId={} requestId={} event={} code={} tick={}",r.path("roomId").asText("-"),
                r.path("requestId").asText("-"),r.path("type").asText("-"),r.path("payload").path("code").asText("-"),s.room==null?0:s.room.tick);
        s.send(r);
    }
    private ObjectNode event(Room room,String type){
        ObjectNode e=Frames.message(type);
        e.put("roomId",room.id);e.put("serverTick",room.tick);e.put("eventId","event-"+(++eventSequence));return e;
    }
    private void broadcastUpdate(Room room,String state){
        ObjectNode e=event(room,"ROOM_UPDATE");room.putState(e.withObject("/payload"),state);room.broadcast(e);
    }
}
