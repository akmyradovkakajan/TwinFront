package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

/** Real TCP peer: intentionally withhold result, verify exact retry, replay event/result. */
class NetworkRetrySocketTest {
    @Test void duplicateEventsAndResultsAreDeliveredOnceAndRetryUsesSameEnvelope() throws Exception {
        String player=UUID.randomUUID().toString(), room="123456";
        var received=new LinkedBlockingQueue<ObjectNode>();
        var statuses=new LinkedBlockingQueue<String>();
        try(var listener=new ServerSocket(0,1,InetAddress.getLoopbackAddress());
            var network=new NetworkClient(player,received::add,statuses::add)){
            network.connect(listener.getInetAddress().getHostAddress(),listener.getLocalPort());
            listener.setSoTimeout(5000);
            try(var peer=listener.accept()){
                peer.setSoTimeout(9000);
                var in=new DataInputStream(peer.getInputStream());
                var out=new DataOutputStream(peer.getOutputStream());
                var hello=Frames.read(in);
                assertEquals("HELLO",hello.path("type").asText());
                Frames.write(out,response(hello,"WELCOME"));
                assertEquals("WELCOME",received.poll(3,TimeUnit.SECONDS).path("type").asText());
                assertTrue(network.request("CREATE_ROOM"));
                var create=Frames.read(in);
                Frames.write(out,response(create,"ROOM_CREATED").put("roomId",room));
                assertEquals("ROOM_CREATED",received.poll(3,TimeUnit.SECONDS).path("type").asText());
                var event=Frames.message("GAME_EVENT").put("roomId",room).put("eventId","event-1");
                Frames.write(out,event);Frames.write(out,event);
                assertEquals("GAME_EVENT",received.poll(3,TimeUnit.SECONDS).path("type").asText());
                assertTrue(network.request("MOVE_UNIT",Frames.JSON.createObjectNode().put("unitId","1").put("x",7).put("y",8)));
                var command=Frames.read(in);
                assertEquals("MOVE_UNIT",command.path("type").asText());
                ObjectNode retry;
                do {
                    retry=Frames.read(in);
                    if("PING".equals(retry.path("type").asText()))Frames.write(out,response(retry,"PONG"));
                    else break;
                }while(true);
                assertEquals(command,retry);
                var result=response(command,"COMMAND_RESULT").put("roomId",room);
                result.withObject("/payload").put("code","OK");
                Frames.write(out,result);Frames.write(out,result);
                var delivered=received.poll(3,TimeUnit.SECONDS);
                assertNotNull(delivered);
                assertEquals(result,delivered);
                assertNull(received.poll(350,TimeUnit.MILLISECONDS));
                assertTrue(statuses.stream().anyMatch(s->s.contains("retry 1/2")));
            }
        }
    }
    private ObjectNode response(ObjectNode request,String type){
        return Frames.message(type).put("playerId",request.path("playerId").asText())
                .put("requestId",request.path("requestId").asText());
    }
}
