package com.twinfront.shared.protocol;

import com.twinfront.shared.game.GameEvent;
import com.twinfront.shared.game.GridCell;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class CombatHitContractTest {
    @Test void fullBatchFitsRealFramedProtocolAndIsImmutable() throws Exception {
        String a="a".repeat(128),b="b".repeat(128);
        List<GameEvent.CombatStrike> hits=new ArrayList<>();
        for(int i=1;i<=64;i++)hits.add(new GameEvent.CombatStrike(i,1000+i,"artillery",a,b,
                new GridCell(159,159),new GridCell(158,158),80,40));
        var event=GameEvent.combatHits(1,20,hits);hits.clear();assertEquals(64,event.hits().size());
        var adapter=new GameWireAdapter(OfficialMatchMetadata.loadDefault());
        var message=Frames.message("GAME_EVENT");
        message.put("roomId","123456").put("serverTick",20).put("eventId","event-1");
        message.set("payload",adapter.eventData(event));
        var bytes=new ByteArrayOutputStream();Frames.write(new DataOutputStream(bytes),message);
        assertTrue(bytes.size()<Frames.MAX_LENGTH+4);
        assertEquals(message,Frames.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))));
        assertEquals(64,message.path("payload").path("hits").size());
        assertEquals(event.hits(),event.withTick(21).hits());
        var old=new GameEvent(2,21,GameEvent.Type.UNIT_DIED,11,a,"sultan");
        assertFalse(adapter.eventData(old).has("hits"));
    }
}
