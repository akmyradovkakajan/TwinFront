package com.twinfront.frontend.network;

import com.twinfront.shared.protocol.Frames;
import org.junit.jupiter.api.Test;
import java.net.*;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import static org.junit.jupiter.api.Assertions.*;

class TrackedTimeoutTest {
    @Test void trackedSurrenderReturnsMatchingWireIdentity() throws Exception {
        var frames=new LinkedBlockingQueue<ObjectNode>();
        String player=UUID.randomUUID().toString();
        try(var listener=new ServerSocket(0,1,InetAddress.getLoopbackAddress());
                var client=new NetworkClient(player,frames::add,message->{})){
            assertNull(client.requestTracked("SURRENDER",Frames.JSON.createObjectNode()));
            listener.setSoTimeout(5000);
            client.connect(listener.getInetAddress().getHostAddress(),listener.getLocalPort());
            try(var peer=listener.accept()){
                peer.setSoTimeout(5000);
                var in=new DataInputStream(peer.getInputStream());var out=new DataOutputStream(peer.getOutputStream());
                var hello=Frames.read(in);
                Frames.write(out,reply(hello,"WELCOME"));
                assertEquals("WELCOME",frames.poll(3,TimeUnit.SECONDS).path("type").asText());
                assertTrue(client.request("CREATE_ROOM"));
                var create=Frames.read(in);
                Frames.write(out,reply(create,"ROOM_CREATED").put("roomId","123456"));
                assertEquals("ROOM_CREATED",frames.poll(3,TimeUnit.SECONDS).path("type").asText());
                String request=client.requestTracked("SURRENDER",Frames.JSON.createObjectNode());
                assertNotNull(request);
                var wire=Frames.read(in);
                assertEquals(request,wire.path("requestId").asText());
                assertEquals("SURRENDER",wire.path("type").asText());
                assertEquals("123456",wire.path("roomId").asText());
                assertTrue(wire.path("payload").isEmpty());
                var response=reply(wire,"COMMAND_RESULT").put("roomId","123456");
                response.withObject("/payload").put("accepted",true);
                Frames.write(out,response);Frames.write(out,response);
                assertEquals(request,frames.poll(3,TimeUnit.SECONDS).path("requestId").asText());
                assertNull(frames.poll(250,TimeUnit.MILLISECONDS));
            }
        }
    }
    private static ObjectNode reply(ObjectNode request,String type){
        return Frames.message(type).put("playerId",request.path("playerId").asText())
                .put("requestId",request.path("requestId").asText());
    }
    @Test void timeoutIdentifiesExactRequestNotJustCommandType(){
        var tracker=new RequestTracker();
        tracker.send(Frames.message("SURRENDER").put("requestId","first"),0,x->true);
        tracker.send(Frames.message("SURRENDER").put("requestId","second"),1,x->true);
        tracker.acknowledge("first");
        var a=tracker.retryDue(RequestTracker.TIMEOUT_NS+1,x->true).getFirst();
        assertEquals("second",a.requestId());assertFalse(a.exhausted());
        tracker.retryDue(2*RequestTracker.TIMEOUT_NS+1,x->true);
        var last=tracker.retryDue(3*RequestTracker.TIMEOUT_NS+1,x->true).getFirst();
        assertEquals("second",last.requestId());assertEquals("SURRENDER",last.type());assertTrue(last.exhausted());
    }
}
