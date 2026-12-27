package com.twinfront.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.server.net.HeartbeatState;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.Socket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** 单连接独立写线程，服务端共享锁不执行阻塞写入。 */
class ClientSession {
    private final Socket socket;
    private final BlockingQueue<ObjectNode> outbox = new LinkedBlockingQueue<>(256);
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Thread writer;
    // 以下字段仅由 RoomService 的同步方法访问。
    String playerId;
    Room room;
    String faction;
    boolean ready;
    final Map<String, ObjectNode> pendingCommands = new HashMap<>();
    final Map<String, Cached> responses = new HashMap<>();
    final ArrayDeque<Long> requestTimes = new ArrayDeque<>();
    final ArrayDeque<Long> heartbeatTimes = new ArrayDeque<>();
    HeartbeatState heartbeat = new HeartbeatState(System.nanoTime());
    record Cached(ObjectNode request, ObjectNode response) {}

    ClientSession(Socket socket) throws IOException {
        this.socket = socket;
        DataOutputStream out = new DataOutputStream(socket.getOutputStream());
        writer = Thread.ofVirtual().unstarted(() -> {
            try {
                while (!closed.get()) Frames.write(out, outbox.take());
            } catch (IOException | InterruptedException e) {
                close();
            }
        });
        writer.start();
    }

    void send(ObjectNode message) {
        if (!closed.get() && !outbox.offer(message)) close();
    }

    boolean isClosed() { return closed.get(); }

    void close() {
        if (!closed.compareAndSet(false, true)) return;
        writer.interrupt();
        try { socket.close(); } catch (IOException ignored) { }
    }
}
