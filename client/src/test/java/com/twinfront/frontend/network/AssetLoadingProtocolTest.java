package com.twinfront.frontend.network;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.frontend.assets.AssetManifest;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import org.junit.jupiter.api.Test;
import java.net.*;
import java.util.UUID;
import java.util.concurrent.LinkedBlockingQueue;
import static org.junit.jupiter.api.Assertions.*;
import static com.twinfront.frontend.network.ReconnectProtocolTest.*;

class AssetLoadingProtocolTest {
    @Test void wrongVersionSendsFalseAndForgedStartIsNeverDelivered()throws Exception{
        var frames=new LinkedBlockingQueue<ObjectNode>();
        String id=UUID.randomUUID().toString();
        try(var l=new ServerSocket(0,1,InetAddress.getLoopbackAddress());
            var n=new NetworkClient(id,frames::add,s->{},new AssetManifest(),true)){
            l.setSoTimeout(7000);n.connect(l.getInetAddress().getHostAddress(),l.getLocalPort());
            try(var peer=new Peer(l.accept())){
                peer.send(response(peer.hello(id),"WELCOME"));expect(frames,"WELCOME");
                assertTrue(n.request("CREATE_ROOM"));peer.send(response(peer.read(),"ROOM_CREATED").put("roomId",ROOM));
                expect(frames,"ROOM_CREATED");
                var meta=OfficialMatchMetadata.loadDefault();
                var f=event("GAME_LOADING","bad");
                f.withObject("/payload").put("loadingId",UUID.randomUUID().toString())
                    .put("mapId",meta.mapId()).put("mapHash",meta.mapHash()).put("mapVersion",meta.mapVersion())
                    .put("balanceVersion",meta.balanceVersion()).put("assetManifestVersion","TEST_ONLY");
                peer.send(f);var reply=peer.read();
                assertEquals("LOAD_READY",reply.path("type").asText());
                assertFalse(reply.path("payload").path("success").asBoolean());
                assertEquals(7,reply.path("payload").size());
                var event=expect(frames,"GAME_LOADING");assertFalse(event.path("clientLoadingAccepted").asBoolean());
                peer.send(response(reply,"ROOM_ACTION_RESULT").put("roomId",ROOM));expect(frames,"ROOM_ACTION_RESULT");
                var forged=event("GAME_STARTED","forged");forged.set("payload",f.path("payload").deepCopy());
                forged.withObject("/payload").put("slot",1).put("reconnectToken",FIRST);
                peer.send(forged);waitUntil(n::isClosed);
                assertTrue(frames.isEmpty());
            }
        }
    }
}
