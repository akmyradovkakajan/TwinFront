package com.twinfront.server;

import com.twinfront.shared.protocol.Frames;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import java.io.DataInputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.InetSocketAddress;
import java.net.Socket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ServerMain {
    private static final Logger log = LoggerFactory.getLogger(ServerMain.class);
    private static final int HEARTBEAT_POLL_MS = 100;

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("SERVER_PORT", "7777"));
        // 不启动含旧Shared、错误地图摘要或不符合正式基线的服务端。
        OfficialMatchMetadata metadata = OfficialMatchMetadata.loadDefault();
        log.info("Validated mapVersion={} balanceVersion={} mapHash={} size={}x{}",
                metadata.mapVersion(), metadata.balanceVersion(), metadata.mapHash(), metadata.width(), metadata.height());
        String assets=System.getenv().getOrDefault("SERVER_ASSET_MANIFEST_VERSION","TEST_ONLY");
        // 生产部署显式启用此门禁；命令行联调仍可使用 TEST_ONLY。
        if ("true".equalsIgnoreCase(System.getenv("SERVER_REQUIRE_OFFICIAL_ASSETS"))
                && !assets.matches("LOK-ASSET-[0-9a-f]{64}"))
            throw new IllegalArgumentException("Official asset manifest version is required");
        log.info("Configured assetManifestVersion={}", assets);
        if ("TEST_ONLY".equals(assets)) log.warn("TEST_ONLY asset manifest: console integration only, not P0 asset acceptance");
        RoomService rooms = new RoomService(metadata,assets,java.util.concurrent.TimeUnit.SECONDS.toNanos(30));
        try (ServerSocket server = new ServerSocket()) {
            String bind = System.getenv().getOrDefault("SERVER_BIND", "127.0.0.1");
            server.bind(new InetSocketAddress(bind, port));
            log.info("Lords Of Kings server listening on {}:{}", bind, server.getLocalPort());
            while (true) {
                Socket socket = server.accept();
                Thread.ofVirtual().start(() -> serve(socket, rooms));
            }
        }
    }

    static void serve(Socket socket, RoomService rooms) {
        log.info("Connected TCP session");
        ClientSession session = null;
        Thread watchdog = null;
        try (socket) {
            socket.setTcpNoDelay(true);
            session = new ClientSession(socket);
            ClientSession current = session;
            watchdog = Thread.ofVirtual().start(() -> {
                try {
                    while (!current.isClosed()) {
                        rooms.checkHeartbeat(current);
                        Thread.sleep(HEARTBEAT_POLL_MS);
                    }
                } catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
            });
            DataInputStream in = new DataInputStream(socket.getInputStream());
            while (true) rooms.handle(session, Frames.read(in));
        } catch (IOException e) {
            log.info("Disconnected TCP session ({})", e.getClass().getSimpleName());
        } finally {
            if (watchdog != null) watchdog.interrupt();
            if (session != null) {
                session.close();
                rooms.disconnected(session);
            }
        }
    }
}
