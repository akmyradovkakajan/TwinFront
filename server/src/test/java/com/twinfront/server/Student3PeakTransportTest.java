package com.twinfront.server;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.server.game.Student3PeakTransportScenario;
import com.twinfront.server.tools.SnapshotAssembler;
import com.twinfront.shared.game.GameCommand;
import com.twinfront.shared.game.GameSnapshot;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.shared.protocol.GameWireAdapter;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import org.junit.jupiter.api.Test;
import java.io.DataInputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Task10网络补充：真实400单位引擎快照，通过分片及两个实际TCP写队列无损传输。 */
class Student3PeakTransportTest {
    private static final String ROOM = "123456";

    private static ObjectNode frame(GameWireAdapter adapter, GameSnapshot snapshot) {
        var result = Frames.message("STATE_SNAPSHOT").put("roomId",ROOM)
                .put("serverTick",snapshot.tick()).put("eventId","peak-snapshot");
        result.set("payload",adapter.snapshotData(snapshot));
        return result;
    }

    private static ObjectNode receive(Socket socket, SnapshotAssembler assembler,
                                      List<ObjectNode> pieces) throws Exception {
        var input = new DataInputStream(socket.getInputStream());
        ObjectNode assembled = null;
        for (int i=0; i<pieces.size(); i++) {
            var actual = Frames.read(input);
            // JSON small integral numbers deserialize as IntNode even when originally LongNode.
            assertTrue(Frames.JSON.readTree(Frames.JSON.writeValueAsBytes(pieces.get(i))).equals(actual),
                    "Fragment changed over TCP at index "+i);
            assembled = assembler.accept(actual);
            if (i<pieces.size()-1) assertNull(assembled,"Partial snapshot became visible");
        }
        assertNotNull(assembled);
        return assembled;
    }

    @Test void fourHundredUnitSnapshotsAndMixedForfeitReachBothTcpPeers() throws Exception {
        var engine = Student3PeakTransportScenario.create();
        var adapter = new GameWireAdapter(OfficialMatchMetadata.loadDefault());
        var initial = frame(adapter,engine.snapshot());
        assertEquals(400,initial.path("payload").path("units").size());
        for (var p:initial.path("payload").path("players"))
            assertEquals(200,p.path("activePopulation").asInt());
        assertTrue(engine.execute(Student3PeakTransportScenario.A,GameCommand.surrender()).accepted());
        assertTrue(engine.disconnectTimeout(Student3PeakTransportScenario.B).accepted());
        var terminal = frame(adapter,engine.advanceTick().snapshot());
        assertEquals("DRAW_MIXED_FORFEIT",terminal.path("payload").path("outcome").path("resultReason").asText());
        assertTrue(terminal.path("payload").path("outcome").path("winnerPlayerId").isNull());
        assertEquals("FINISHED",terminal.path("payload").path("status").asText());
        assertEquals(400,terminal.path("payload").path("units").size());

        var address = InetAddress.getLoopbackAddress();
        try (var listener = new ServerSocket(0, 4, address);
             var a = new Socket(address,listener.getLocalPort());
             var sa = listener.accept();
             var b = new Socket(address,listener.getLocalPort());
             var sb = listener.accept()) {
            a.setSoTimeout(5000); b.setSoTimeout(5000);
            var first = new ClientSession(sa); var second = new ClientSession(sb);
            try {
                var aa = new SnapshotAssembler(ROOM); var bb = new SnapshotAssembler(ROOM);
                for (var original:List.of(initial,terminal)) {
                    int full = Frames.JSON.writeValueAsBytes(original).length;
                    assertTrue(full>Frames.MAX_LENGTH,"Fixture should require fragmentation");
                    var pieces = SnapshotFrames.split(original);
                    assertTrue(pieces.size()>1);
                    int max=0;
                    for (int i=0; i<pieces.size(); i++) {
                        var part=pieces.get(i);
                        part.put("eventId","peak-part-"+original.path("serverTick").asLong()+"-"+i);
                        int length=Frames.JSON.writeValueAsBytes(part).length;
                        assertTrue(length<=Frames.MAX_LENGTH);
                        max=Math.max(max,length);
                        first.send(part); second.send(part);
                    }
                    var expected = Frames.JSON.readTree(Frames.JSON.writeValueAsBytes(original.path("payload")));
                    assertTrue(expected.equals(receive(a,aa,pieces)),"Peer A state differs");
                    assertTrue(expected.equals(receive(b,bb,pieces)),"Peer B state differs");
                    assertNull(aa.accept(pieces.getFirst()),"Duplicate/old fragment accepted");
                    System.out.printf("PEAK TCP status=%s tick=%d units=400 peers=2 fullBytes=%d parts=%d maxFrameBytes=%d%n",
                            original.path("payload").path("status").asText(),
                            original.path("serverTick").asLong(),full,pieces.size(),max);
                }
                assertFalse(first.isClosed()); assertFalse(second.isClosed());
            } finally { first.close(); second.close(); }
        }
    }
}
