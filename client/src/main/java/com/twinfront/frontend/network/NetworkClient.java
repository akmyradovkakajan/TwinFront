package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.client.settings.SessionTokenHolder;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.shared.protocol.OfficialMatchMetadata;

import java.io.*;
import java.net.*;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** One connection/session. No JavaFX dependencies; callbacks run off the FX thread. */
public final class NetworkClient implements AutoCloseable {
    private final String playerId;
    private final Consumer<ObjectNode> onFrame;
    private final Consumer<String> onStatus;
    private final BlockingQueue<ObjectNode> outgoing = new ArrayBlockingQueue<>(128);
    private final ConcurrentMap<String, Long> pending = new ConcurrentHashMap<>();
    private final AtomicBoolean closed = new AtomicBoolean(), started = new AtomicBoolean();
    private final SessionTokenHolder token = new SessionTokenHolder();
    private volatile Socket socket;
    private volatile boolean welcomed;
    private volatile String roomId;
    private volatile HeartbeatState heartbeat = new HeartbeatState(System.nanoTime());
    private volatile SnapshotAssembler assembler;
    private OfficialMatchMetadata metadata;
    private volatile Thread sender, watchdog;

    public NetworkClient(String playerId, Consumer<ObjectNode> onFrame, Consumer<String> onStatus) {
        this.playerId = UUID.fromString(playerId).toString();
        this.onFrame = onFrame;
        this.onStatus = onStatus;
    }
    public String playerId() { return playerId; }
    public String roomId() { return roomId; }
    public boolean isReady() { return welcomed && !closed.get(); }

    public void connect(String host, int port) {
        if (!started.compareAndSet(false, true)) throw new IllegalStateException("Already started");
        Thread.ofVirtual().start(() -> run(host, port));
    }

    private void run(String host, int port) {
        try {
            metadata = OfficialMatchMetadata.loadDefault();
            Socket s = new Socket();
            socket = s;
            if (closed.get()) { s.close(); return; }
            s.connect(new InetSocketAddress(host, port), 5000);
            s.setTcpNoDelay(true);
            if (closed.get()) { s.close(); return; }
            heartbeat = new HeartbeatState(System.nanoTime());
            DataInputStream in = new DataInputStream(s.getInputStream());
            DataOutputStream out = new DataOutputStream(s.getOutputStream());
            sender = Thread.ofVirtual().start(() -> {
                try { while (!closed.get()) Frames.write(out, outgoing.take()); }
                catch (IOException | InterruptedException ex) { fail("Connection closed"); }
            });
            watchdog = Thread.ofVirtual().start(this::watch);
            ObjectNode hello = Frames.message("HELLO");
            hello.withObject("/payload").put("clientVersion", Frames.APP_VERSION);
            if (!enqueueRequest(hello)) throw new IOException("Could not send HELLO");
            while (!closed.get()) receive(Frames.read(in));
        } catch (IOException | RuntimeException ex) {
            fail("Connection failed or closed: " + ex.getClass().getSimpleName());
        } finally { close(); }
    }

    public boolean request(String type, ObjectNode payload) {
        if (!isReady()) return false;
        ObjectNode message = Frames.message(type);
        message.set("payload", payload.deepCopy());
        if (type.equals("JOIN_ROOM")) {
            String id = payload.path("roomId").asText();
            if (!id.matches("[1-9][0-9]{5}")) return false;
            message.put("roomId", id);
            message.withObject("/payload").remove("roomId");
        } else if (!type.equals("CREATE_ROOM")) {
            String id = roomId;
            if (id == null) return false;
            message.put("roomId", id);
        }
        return enqueueRequest(message);
    }

    public boolean request(String type) { return request(type, Frames.JSON.createObjectNode()); }

    private boolean enqueueRequest(ObjectNode m) {
        if (closed.get() || pending.size() >= 128) return false;
        String id = UUID.randomUUID().toString();
        m.put("requestId", id).put("playerId", playerId);
        pending.put(id, System.nanoTime());
        if (outgoing.offer(m)) return true;
        pending.remove(id);
        return false;
    }

    private void heartbeatSend(String type, String id) {
        ObjectNode m = Frames.message(type).put("requestId", id).put("playerId", playerId);
        if (!outgoing.offer(m)) fail("Network queue full");
    }

    private void watch() {
        try {
            while (!closed.get()) {
                Thread.sleep(250);
                long now = System.nanoTime();
                if (heartbeat.expired(now)) { fail("Heartbeat timeout"); return; }
                if (welcomed) {
                    String id = heartbeat.nextPing(now);
                    if (id != null) heartbeatSend("PING", id);
                }
                pending.forEach((id, t) -> {
                    if (now - t >= 5_000_000_000L && pending.remove(id, t)) {
                        onStatus.accept("Request timed out; check room state before retrying.");
                    }
                });
            }
        } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
    }

    private void receive(ObjectNode m) throws IOException {
        if (closed.get()) return;
        if (m.path("protocolVersion").asInt() != Frames.VERSION) throw new IOException("Protocol mismatch");
        String type = m.path("type").asText();
        String req = m.path("requestId").asText();
        if (type.equals("PING") || type.equals("PONG")) {
            if (welcomed && playerId.equals(m.path("playerId").asText()) && !m.has("roomId")
                    && m.path("payload").isObject() && m.path("payload").isEmpty() && !req.isBlank()) {
                long now=System.nanoTime();
                if (type.equals("PING") && heartbeat.receivePing(req,now)) heartbeatSend("PONG",req);
                if (type.equals("PONG")) heartbeat.receivePong(req,now);
            }
            return;
        }
        if (!req.isEmpty()) {
            if (!playerId.equals(m.path("playerId").asText()) || pending.remove(req)==null) return;
            if (type.equals("WELCOME")) {
                welcomed=true;
                heartbeat=new HeartbeatState(System.nanoTime());
                onStatus.accept("Connected");
            } else if (type.equals("ROOM_CREATED") ||
                    (type.equals("JOIN_RESULT") && m.path("payload").path("accepted").asBoolean())) {
                roomId=m.path("roomId").asText();
            } else if (type.equals("ROOM_ACTION_RESULT") && m.path("payload").path("accepted").asBoolean()
                    && m.path("payload").path("action").asText().equals("LEAVE_ROOM")) {
                roomId=null; assembler=null; token.clear();
            }
        } else {
            if (roomId==null || !roomId.equals(m.path("roomId").asText()) || !m.has("eventId")) return;
        }
        if (type.equals("GAME_LOADING")) {
            if (!(m.get("payload") instanceof ObjectNode p)) throw new IOException("Bad loading metadata");
            boolean ok = metadata.mapId().equals(p.path("mapId").asText())
                    && metadata.mapVersion().equals(p.path("mapVersion").asText())
                    && metadata.mapHash().equals(p.path("mapHash").asText())
                    && metadata.balanceVersion().equals(p.path("balanceVersion").asText())
                    && "TEST_ONLY".equals(p.path("assetManifestVersion").asText());
            onStatus.accept(ok ? "Map verified. TEST_ONLY assets; waiting for opponent." : "Loading rejected: metadata or asset version mismatch.");
            if (!request("LOAD_READY",p.deepCopy().put("success",ok))) throw new IOException("Load confirmation failed");
        } else if (type.equals("GAME_STARTED")) {
            token.set(m.path("payload").path("reconnectToken").asText());
            m.withObject("/payload").remove("reconnectToken");
            assembler=new SnapshotAssembler(roomId);
        } else if (type.equals("STATE_SNAPSHOT")) {
            ObjectNode p=assembler==null?null:assembler.accept(m);
            if (p==null) return;
            if (!metadata.mapId().equals(p.path("mapId").asText())
                    || !metadata.mapVersion().equals(p.path("mapVersion").asText())
                    || !metadata.mapHash().equals(p.path("mapHash").asText())
                    || !metadata.balanceVersion().equals(p.path("balanceVersion").asText())
                    || p.path("width").asInt()!=metadata.width() || p.path("height").asInt()!=metadata.height()) {
                throw new IOException("Snapshot metadata mismatch");
            }
            m.set("payload",p);
        } else if (type.equals("GAME_OVER")) {
            token.clear();
        } else if (type.equals("ROOM_UPDATE") && m.path("payload").path("state").asText().equals("CLOSED")) {
            roomId=null; assembler=null; token.clear();
        }
        onFrame.accept(m);
    }

    private void fail(String message) {
        if (shutdown()) onStatus.accept(message);
    }
    private boolean shutdown() {
        if (!closed.compareAndSet(false,true)) return false;
        welcomed=false;
        token.clear();
        pending.clear(); outgoing.clear();
        var s=socket;
        if (s!=null) try {s.close();} catch (IOException ignored) {}
        if (sender!=null) sender.interrupt();
        if (watchdog!=null) watchdog.interrupt();
        return true;
    }
    @Override public void close() { shutdown(); }
}
