package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.client.settings.SessionTokenHolder;
import com.twinfront.frontend.assets.AssetManifest;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.shared.protocol.OfficialMatchMetadata;

import java.io.*;
import java.net.*;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Stable logical client session. Each TCP attempt has its own queues, pending
 * requests and heartbeat; reconnect never replaces the JavaFX match screen.
 * The server alone authorizes recovery and supplies the restored snapshot.
 */
public final class NetworkClient implements AutoCloseable {
    public enum State { NEW, CONNECTING, READY, RECONNECTING, RESYNCING, CLOSED }
    private static final long RETRY_DELAY_MS=750;
    private final String playerId;
    private final Consumer<ObjectNode> onFrame;
    private final Consumer<String> onStatus;
    private final RoomEventLedger events=new RoomEventLedger();
    private final SessionTokenHolder token=new SessionTokenHolder();
    private final ReconnectWindow reconnect=new ReconnectWindow();
    private final AtomicBoolean closed=new AtomicBoolean(), started=new AtomicBoolean();
    private volatile State state=State.NEW;
    private volatile Link link;
    private volatile Thread supervisor;
    private volatile String roomId;
    // Written only by the supervisor, except for explicit termination.
    private volatile boolean matchActive;
    private volatile int matchSlot;
    private long lastSnapshotTick=-1;
    private SnapshotAssembler assembler;
    private volatile OfficialMatchMetadata metadata;
    private final AssetManifest assets;
    private final boolean allowDevelopmentAssets;
    private volatile ObjectNode confirmedLoading;
    private volatile Thread loadingTask;
    private volatile AssetManifest.Result assetResult;
    private static final java.util.List<String> LOADING_KEYS=java.util.List.of(
            "loadingId","mapId","mapVersion","mapHash","balanceVersion","assetManifestVersion");

    public NetworkClient(String playerId,Consumer<ObjectNode> onFrame,Consumer<String> onStatus){
        this(playerId,onFrame,onStatus,new AssetManifest(),AssetManifest.developmentEnabled());
    }
    // Test seam: fixture-based validation without changing the production opt-in policy.
    NetworkClient(String playerId,Consumer<ObjectNode> onFrame,Consumer<String> onStatus,
                  AssetManifest assets,boolean allowDevelopmentAssets){
        this.playerId=UUID.fromString(playerId).toString();
        this.onFrame=onFrame;this.onStatus=onStatus;
        this.assets=assets;this.allowDevelopmentAssets=allowDevelopmentAssets;
    }
    public boolean developmentAssets(){var result=assetResult;return result!=null&&result.development();}
    public String assetNotice(){var result=assetResult;return result==null?"":result.status();}

    public String playerId(){return playerId;}
    public String roomId(){return roomId;}
    public State state(){return state;}
    public boolean isClosed(){return closed.get();}
    public boolean isReady(){
        Link c=link;
        return !closed.get()&&state==State.READY&&c!=null&&!c.stopped.get();
    }
    public boolean isRecovering(){return !closed.get()&&(state==State.RECONNECTING||state==State.RESYNCING);}
    public int reconnectSecondsRemaining(){return reconnect.remainingSeconds(System.nanoTime());}

    public synchronized void connect(String host,int port){
        if(closed.get()||!started.compareAndSet(false,true))throw new IllegalStateException("Already started or closed");
        state=State.CONNECTING;
        supervisor=Thread.ofVirtual().start(()->supervise(host,port));
    }

    private synchronized boolean transition(State next){
        if(closed.get())return false;
        state=next;return true;
    }
    private void status(String message){if(!closed.get())onStatus.accept(message);}

    private void supervise(String host,int port){
        String failure="Connection closed";
        try{
            metadata=OfficialMatchMetadata.loadDefault();
            boolean recovery=false;
            while(!closed.get()){
                if(recovery&&reconnect.expired(System.nanoTime())){
                    failure="Reconnect window elapsed. Match result is unavailable; the server decides the outcome.";
                    break;
                }
                Link c=new Link(recovery);
                synchronized(this){
                    if(closed.get()){c.stop();return;}
                    link=c;
                }
                try{runLink(c,host,port);}
                catch(IOException|RuntimeException e){
                    // Never expose frame contents, tokens, or exception messages to the UI/log.
                    if(c.failure==null)c.failure="Connection lost ("+e.getClass().getSimpleName()+")";
                }finally{
                    c.stop();
                    synchronized(this){if(link==c)link=null;}
                }
                if(closed.get())return;
                failure=c.failure==null?"Connection closed":c.failure;
                if(c.terminal||!matchActive||!token.hasToken()||roomId==null)break;

                reconnect.start(System.nanoTime());
                recovery=true;
                if(!transition(State.RECONNECTING))return;
                status(failure+" — reconnecting. Unconfirmed commands are not replayed.");
                long remaining=reconnect.remainingNanos(System.nanoTime());
                if(remaining>0)Thread.sleep(Math.min(RETRY_DELAY_MS,Math.max(1,TimeUnit.NANOSECONDS.toMillis(remaining))));
            }
        }catch(InterruptedException e){
            Thread.currentThread().interrupt();
        }catch(IOException|RuntimeException e){
            failure="Connection initialization failed ("+e.getClass().getSimpleName()+")";
        }finally{
            if(!closed.get()){
                terminate();
                onStatus.accept(failure);
            }
        }
    }

    private void runLink(Link c,String host,int port)throws IOException{
        if(closed.get()||c.stopped.get())return;
        int timeout=5000;
        if(c.recovery)timeout=(int)Math.max(1,Math.min(timeout,TimeUnit.NANOSECONDS.toMillis(reconnect.remainingNanos(System.nanoTime()))));
        c.socket.connect(new InetSocketAddress(host,port),timeout);
        c.socket.setTcpNoDelay(true);
        if(closed.get()||c.stopped.get())return;
        c.heartbeat=new HeartbeatState(System.nanoTime());
        var in=new DataInputStream(c.socket.getInputStream());
        var out=new DataOutputStream(c.socket.getOutputStream());
        c.sender=Thread.ofVirtual().start(()->{
            try{while(!c.stopped.get()&&!closed.get())Frames.write(out,c.outgoing.take());}
            catch(IOException|InterruptedException ex){c.fail("Connection lost");}
        });
        c.watchdog=Thread.ofVirtual().start(()->watch(c));
        ObjectNode hello=Frames.message("HELLO");
        hello.withObject("/payload").put("clientVersion",Frames.APP_VERSION);
        c.helloId=enqueue(c,hello);
        if(c.helloId==null)throw new IOException("Could not queue HELLO");
        while(!closed.get()&&!c.stopped.get())receive(c,Frames.read(in));
    }

    public boolean request(String type,ObjectNode payload){return requestTracked(type,payload)!=null;}

    /** Returns the queued request ID; null means nothing was queued. */
    public String requestTracked(String type,ObjectNode payload){
        Link c=link;
        if(!isReady()||c==null||c!=link||"RECONNECT".equals(type)||"HELLO".equals(type)||payload.has("reconnectToken"))return null;
        ObjectNode message=Frames.message(type);
        message.set("payload",payload.deepCopy());
        if("JOIN_ROOM".equals(type)){
            String id=payload.path("roomId").asText();
            if(!validRoom(id))return null;
            message.put("roomId",id);message.withObject("/payload").remove("roomId");
        }else if(!"CREATE_ROOM".equals(type)){
            String id=roomId;
            if(id==null)return null;
            message.put("roomId",id);
        }
        return enqueue(c,message);
    }
    public boolean request(String type){return request(type,Frames.JSON.createObjectNode());}

    private String enqueue(Link c,ObjectNode message){
        if(closed.get()||c.stopped.get()||c!=link)return null;
        String id=UUID.randomUUID().toString();
        message.put("requestId",id).put("playerId",playerId);
        return c.pending.send(message,System.nanoTime(),c::queue)?id:null;
    }
    private void heartbeatSend(Link c,String type,String id){
        if(!c.queue(Frames.message(type).put("requestId",id).put("playerId",playerId)))c.fail("Network queue full");
    }
    private void watch(Link c){
        try{
            while(!closed.get()&&!c.stopped.get()){
                Thread.sleep(250);
                long now=System.nanoTime();
                if(c.recovery&&c.reconnectId==null&&!c.reconnectAccepted&&reconnect.expired(now)){c.fail("Reconnect budget elapsed");return;}
                if(c.reconnectId!=null&&!c.reconnectAccepted&&now-c.reconnectSent>=RequestTracker.TIMEOUT_NS){
                    // RECONNECT rotates a single-use token and is deliberately not cached server-side.
                    // Never retry it blindly on the same transport like an ordinary command.
                    c.fail("Reconnect response timed out");return;
                }
                if(c.reconnectAccepted&&!c.restored&&now-c.acceptedAt>=RequestTracker.TIMEOUT_NS){
                    c.fail("Waiting for full snapshot timed out");return;
                }
                if(c.heartbeat.expired(now)){c.fail("Heartbeat timeout");return;}
                if(c.welcomed){
                    String id=c.heartbeat.nextPing(now);
                    if(id!=null)heartbeatSend(c,"PING",id);
                }
                for(var notice:c.pending.retryDue(now,c::queue)){
                    if(closed.get()||c.stopped.get())return;
                    if(notice.exhausted()){
                        if("HELLO".equals(notice.type())&&!c.welcomed){c.fail("Handshake timed out");return;}
                        status("Request timed out: "+notice.type()+"; outcome unknown. Check server state.");
                        // Local callback only; this envelope is never put on the wire.
                        var local=Frames.message("CLIENT_REQUEST_TIMEOUT").put("requestId",notice.requestId());
                        local.withObject("/payload").put("command",notice.type());
                        if(c==link&&!closed.get()&&!c.stopped.get())onFrame.accept(local);
                    }else status("Waiting for server: "+notice.type()+
                            (notice.queued()?" — retry ":" — retry queue full ")+notice.attempt()+"/"+RequestTracker.MAX_RETRIES);
                }
            }
        }catch(InterruptedException ignored){Thread.currentThread().interrupt();}
    }

    private void sendReconnect(Link c)throws IOException{
        if(reconnect.expired(System.nanoTime()))throw new IOException("Reconnect budget elapsed");
        String secret=token.get(),room=roomId;
        if(!validToken(secret)||!validRoom(room))throw new IOException("No reconnect grant");
        String id=UUID.randomUUID().toString();
        ObjectNode m=Frames.message("RECONNECT").put("requestId",id).put("playerId",playerId).put("roomId",room);
        m.withObject("/payload").put("reconnectToken",secret);
        c.reconnectSent=System.nanoTime();
        c.reconnectId=id;
        if(!c.queue(m))throw new IOException("Could not queue reconnect");
    }

    private void receive(Link c,ObjectNode m)throws IOException{
        if(closed.get()||c.stopped.get()||link!=c)return;
        if(m.path("protocolVersion").asInt()!=Frames.VERSION){c.terminal=true;throw new IOException("Protocol mismatch");}
        String type=m.path("type").asText(),req=m.path("requestId").asText();
        if("PING".equals(type)||"PONG".equals(type)){
            if(c.welcomed&&playerId.equals(m.path("playerId").asText())&&!m.has("roomId")
                    &&m.path("payload").isObject()&&m.path("payload").isEmpty()&&!req.isBlank()){
                long now=System.nanoTime();
                if("PING".equals(type)&&c.heartbeat.receivePing(req,now))heartbeatSend(c,"PONG",req);
                if("PONG".equals(type))c.heartbeat.receivePong(req,now);
            }
            return;
        }
        if(!req.isEmpty()){
            if(!playerId.equals(m.path("playerId").asText()))return;
            if(req.equals(c.reconnectId)&&!c.reconnectAccepted){
                handleReconnectResult(c,m,type);return;
            }
            if(!c.pending.acknowledge(req))return;
            if(req.equals(c.helloId)){
                if(!"WELCOME".equals(type)){
                    String code=m.path("payload").path("code").asText("");
                    // A heartbeat-detected old session may still own this ID temporarily.
                    c.terminal=!c.recovery||!"INVALID_STATE".equals(code);
                    c.fail("Handshake rejected: "+safeCode(code));return;
                }
                c.welcomed=true;c.heartbeat=new HeartbeatState(System.nanoTime());
                if(c.recovery){sendReconnect(c);return;}
                if(!transition(State.READY))return;
                status("Connected");
            }else if(c.recovery&&!c.restored)return;
            else if("ROOM_CREATED".equals(type)||("JOIN_RESULT".equals(type)&&m.path("payload").path("accepted").asBoolean())){
                String id=m.path("roomId").asText();
                if(!validRoom(id))throw new IOException("Invalid room");
                roomId=id;events.enter(id);
            }else if("ROOM_ACTION_RESULT".equals(type)&&m.path("payload").path("accepted").asBoolean()
                    &&"LEAVE_ROOM".equals(m.path("payload").path("action").asText()))clearRoom();
        }else{
            // No gameplay events are accepted until the recovery handshake is successful.
            if((c.recovery&&!c.reconnectAccepted)||!events.accept(m))return;
        }
        if("GAME_LOADING".equals(type)){
            if(!(m.get("payload") instanceof ObjectNode p))throw new IOException("Bad loading metadata");
            beginLoading(c,m,p);
            return; // Validator worker reports the local result; TCP heartbeat reader stays free.
        }else if("GAME_STARTED".equals(type)){
            // Grant is a secret; reject malformed or repeated starts, never deliver it to UI.
            String grant=m.path("payload").path("reconnectToken").asText();
            int slot=m.path("payload").path("slot").asInt();
            boolean compatible=confirmedLoading!=null&&assetResult!=null;
            for(String key:LOADING_KEYS)if(compatible&&!confirmedLoading.path(key).equals(m.path("payload").path(key)))compatible=false;
            if(!compatible||matchActive||!validToken(grant)||slot<1||slot>2){
                c.terminal=true;c.fail("Match start rejected: unverified or incompatible loading grant.");return;
            }
            confirmedLoading=null;
            synchronized(this){
                if(closed.get())return;
                token.set(grant);matchSlot=slot;matchActive=true;
            }
            m.withObject("/payload").remove("reconnectToken");
            assembler=new SnapshotAssembler(roomId);lastSnapshotTick=-1;
        }else if("STATE_SNAPSHOT".equals(type)){
            ObjectNode p=assembler==null?null:assembler.accept(m);
            if(p==null)return;
            if(!metadata.mapId().equals(p.path("mapId").asText())
                    ||!metadata.mapVersion().equals(p.path("mapVersion").asText())
                    ||!metadata.mapHash().equals(p.path("mapHash").asText())
                    ||!metadata.balanceVersion().equals(p.path("balanceVersion").asText())
                    ||p.path("width").asInt()!=metadata.width()||p.path("height").asInt()!=metadata.height()
                    ||!ownSlotMatches(p)){
                c.terminal=true;throw new IOException("Snapshot metadata or identity mismatch");
            }
            long tick=p.path("matchTick").asLong();
            if(tick<lastSnapshotTick)return;
            lastSnapshotTick=tick;
            m.set("payload",p);
            if(p.path("outcome").isObject()&&p.path("outcome").path("resultReason").isTextual()){
                matchActive=false;token.clear();reconnect.clear();
            }
            if(c.recovery&&!c.restored){
                c.restored=true;
                reconnect.clear();
                // Mark the resync envelope explicitly so the view can replace even an equal tick.
                // This is local metadata, never sent over TCP.
                m.put("clientRecovered",true);
                if(!transition(State.READY))return;
                onFrame.accept(m);
                status("Reconnected. Full server state restored.");
                return;
            }
        }else if("GAME_OVER".equals(type)){
            matchActive=false;token.clear();reconnect.clear();
            if(c.recovery&&!c.restored){c.restored=true;transition(State.READY);}
        }else if("ERROR".equals(type)&&m.path("payload").has("loadingId")){
            cancelLocalLoading();
        }else if("ROOM_UPDATE".equals(type)&&"CLOSED".equals(m.path("payload").path("state").asText()))clearRoom();
        if(!closed.get())onFrame.accept(m);
    }

    private synchronized void beginLoading(Link c,ObjectNode envelope,ObjectNode p){
        cancelLocalLoading();
        status("Verifying map, balance and asset manifest…");
        ObjectNode event=envelope.deepCopy(),payload=p.deepCopy();
        // Start after assigning the task identity so cancellation cannot race its registration.
        loadingTask=Thread.ofVirtual().unstarted(()->validateLoading(c,event,payload));
        loadingTask.start();
    }

    private void validateLoading(Link c,ObjectNode envelope,ObjectNode p){
        ObjectNode confirmation=Frames.JSON.createObjectNode();
        boolean valid=true;
        for(String key:LOADING_KEYS){
            var v=p.get(key);
            if(v==null||!v.isTextual()||v.asText().isBlank())valid=false;
            else confirmation.set(key,v);
        }
        AssetManifest.Result result=null;
        OfficialMatchMetadata local=null;
        String detail;
        try{
            if(!valid||p.size()!=LOADING_KEYS.size())throw new IOException("Invalid loading metadata.");
            try{UUID.fromString(p.path("loadingId").asText());}
            catch(IllegalArgumentException ex){throw new IOException("Invalid loading attempt ID.");}
            local=OfficialMatchMetadata.loadDefault();
            if(!local.mapId().equals(p.path("mapId").asText())
                    ||!local.mapVersion().equals(p.path("mapVersion").asText())
                    ||!local.mapHash().equals(p.path("mapHash").asText())
                    ||!local.balanceVersion().equals(p.path("balanceVersion").asText()))
                throw new IOException("Map or balance version/hash mismatch.");
            result=assets.verify(p.path("assetManifestVersion").asText(),allowDevelopmentAssets);
            detail=result.status()+" Waiting for both players.";
        }catch(IOException ex){
            String message=ex.getMessage();
            detail="Loading rejected: "+(message==null||message.length()>300?"Invalid or unreadable local map/manifest.":message);
        }catch(RuntimeException ex){
            detail="Loading rejected: invalid local map/asset metadata.";
        }
        synchronized(this){
            // A cancelled/replaced round, room change, disconnect or timeout must never get a stale success.
            if(loadingTask!=Thread.currentThread()||closed.get()||c!=link||c.stopped.get()
                    ||!java.util.Objects.equals(roomId,envelope.path("roomId").asText()))return;
            loadingTask=null;
            boolean ok=result!=null;
            if(ok){
                metadata=local;assetResult=result;confirmedLoading=confirmation.deepCopy();
            }
            status(detail);
            envelope.put("clientLoadingStatus",detail).put("clientLoadingAccepted",ok);
            onFrame.accept(envelope);
            if(!request("LOAD_READY",confirmation.put("success",ok)))c.fail("Load confirmation failed");
        }
    }

    private synchronized void cancelLocalLoading(){
        Thread task=loadingTask;loadingTask=null;
        if(task!=null)task.interrupt();
        confirmedLoading=null;assetResult=null;
    }

    private void handleReconnectResult(Link c,ObjectNode m,String type)throws IOException{
        var p=m.path("payload");
        if(!"RECONNECT_RESULT".equals(type)||!roomId.equals(m.path("roomId").asText())){
            c.terminal=true;throw new IOException("Invalid reconnect response");
        }
        if(!p.path("accepted").asBoolean()){
            String code=p.path("code").asText("");
            c.terminal=!"INVALID_STATE".equals(code);
            c.fail("Reconnect rejected: "+safeCode(code));return;
        }
        String replacement=p.path("reconnectToken").asText();
        if(p.path("slot").asInt()!=matchSlot||!validToken(replacement)||replacement.equals(token.get())){
            c.terminal=true;throw new IOException("Invalid replacement grant");
        }
        synchronized(this){
            if(closed.get())return;
            token.set(replacement);
        }
        c.acceptedAt=System.nanoTime();c.reconnectAccepted=true;
        assembler=new SnapshotAssembler(roomId);
        if(!transition(State.RESYNCING))return;
        status("Reconnect accepted. Waiting for complete server snapshot…");
        // No raw RECONNECT_RESULT is exposed to callbacks. A successful full snapshot is the UI signal.
    }

    private boolean ownSlotMatches(ObjectNode p){
        if(!matchActive)return true;
        int found=0;
        for(var row:p.path("players"))if(playerId.equals(row.path("playerId").asText())){
            if(row.path("slot").asInt()!=matchSlot)return false;
            found++;
        }
        return found==1;
    }
    private static boolean validRoom(String id){return id!=null&&id.matches("[1-9][0-9]{5}");}
    private static boolean validToken(String raw){
        if(raw==null||!raw.matches("[A-Za-z0-9_-]{43}"))return false;
        try{
            byte[] bytes=java.util.Base64.getUrlDecoder().decode(raw);
            return bytes.length==32&&java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).equals(raw);
        }catch(IllegalArgumentException e){return false;}
    }
    private static String safeCode(String code){return code.matches("[A-Z0-9_]{1,64}")?code:"UNKNOWN";}
    private void clearRoom(){
        roomId=null;cancelLocalLoading();events.enter(null);assembler=null;token.clear();matchActive=false;matchSlot=0;lastSnapshotTick=-1;reconnect.clear();
    }
    private synchronized void terminate(){
        if(!closed.compareAndSet(false,true))return;
        state=State.CLOSED;cancelLocalLoading();token.clear();matchActive=false;reconnect.clear();
        Link c=link;if(c!=null)c.stop();
        Thread t=supervisor;if(t!=null&&t!=Thread.currentThread())t.interrupt();
    }
    @Override public void close(){terminate();}

    /** No transport state can leak into a later connection. */
    private final class Link {
        final boolean recovery;
        final AtomicBoolean stopped=new AtomicBoolean();
        final Socket socket=new Socket();
        final BlockingQueue<ObjectNode> outgoing=new ArrayBlockingQueue<>(128);
        final RequestTracker pending=new RequestTracker();
        volatile HeartbeatState heartbeat=new HeartbeatState(System.nanoTime());
        volatile Thread sender,watchdog;
        volatile String failure,helloId,reconnectId;
        volatile long reconnectSent,acceptedAt;
        volatile boolean welcomed,reconnectAccepted,restored,terminal;
        Link(boolean recovery){this.recovery=recovery;}
        boolean queue(ObjectNode m){return !closed.get()&&!stopped.get()&&outgoing.offer(m);}
        void fail(String reason){if(failure==null)failure=reason;stop();}
        void stop(){
            if(!stopped.compareAndSet(false,true))return;
            try{socket.close();}catch(IOException ignored){}
            pending.clear();outgoing.clear();
            if(sender!=null&&sender!=Thread.currentThread())sender.interrupt();
            if(watchdog!=null&&watchdog!=Thread.currentThread())watchdog.interrupt();
        }
    }
}
