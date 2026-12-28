package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class NetworkReliabilityTest {
    private ObjectNode command(){
        var m=Frames.message("MOVE_UNIT").put("requestId","original").put("roomId","123456").put("playerId","p");
        m.withObject("/payload").put("unitId","1").put("x",7).put("y",8);
        return m;
    }
    @Test void retryAtFiveSecondsWithIdenticalPayloadAndId(){
        var tracker=new RequestTracker();var sent=new ArrayList<ObjectNode>();
        var m=command();var original=m.deepCopy();
        assertTrue(tracker.send(m,0,sent::add));
        m.withObject("/payload").put("x",99);
        assertTrue(tracker.retryDue(RequestTracker.TIMEOUT_NS-1,sent::add).isEmpty());
        var retry=tracker.retryDue(RequestTracker.TIMEOUT_NS,sent::add).getFirst();
        assertEquals(1,retry.attempt());assertTrue(retry.queued());
        assertEquals(original,sent.get(1));
        assertTrue(tracker.acknowledge("original"));
        assertFalse(tracker.acknowledge("original"));
        assertTrue(tracker.retryDue(2*RequestTracker.TIMEOUT_NS,sent::add).isEmpty());
        assertEquals(2,sent.size());
    }
    @Test void retryIsBoundedAndNeitherCreatesNewIdNorLeaksPending(){
        var tracker=new RequestTracker();var sent=new ArrayList<ObjectNode>();
        var m=command();assertTrue(tracker.send(m,0,sent::add));
        assertTrue(tracker.retryDue(RequestTracker.TIMEOUT_NS,sent::add).getFirst().queued());
        assertTrue(tracker.retryDue(2*RequestTracker.TIMEOUT_NS,sent::add).getFirst().queued());
        assertTrue(tracker.retryDue(3*RequestTracker.TIMEOUT_NS,sent::add).getFirst().exhausted());
        assertEquals(List.of(m,m,m),sent);
        assertFalse(tracker.acknowledge("original"));
    }
    @Test void fullQueueAndShutdownDoNotLeaveUnboundedPending(){
        var tracker=new RequestTracker();var m=command();
        assertFalse(tracker.send(m,0,x->false));
        assertFalse(tracker.acknowledge("original"));
        assertTrue(tracker.send(m,0,x->true));
        assertFalse(tracker.retryDue(RequestTracker.TIMEOUT_NS,x->false).getFirst().queued());
        assertTrue(tracker.retryDue(2*RequestTracker.TIMEOUT_NS,x->true).getFirst().queued());
        tracker.clear();
        assertTrue(tracker.retryDue(3*RequestTracker.TIMEOUT_NS,x->true).isEmpty());
    }
    private ObjectNode event(String room,String id,String type){
        return Frames.message(type).put("roomId",room).put("eventId",id);
    }
    @Test void roomEventDedupBeforeSideEffectsAndAcrossLifecycle(){
        var ledger=new RoomEventLedger();
        var event=event("123456","same","GAME_LOADING");
        assertFalse(ledger.accept(event));
        ledger.enter("123456");assertTrue(ledger.accept(event));
        assertFalse(ledger.accept(event.deepCopy()));
        assertFalse(ledger.accept(event("654321","foreign","GAME_STARTED")));
        ledger.enter("123456");assertFalse(ledger.accept(event));
        assertTrue(ledger.accept(event("123456","start","GAME_STARTED")));
        assertFalse(ledger.accept(event("123456","start","GAME_STARTED")));
        ledger.enter(null);assertFalse(ledger.accept(event));
        ledger.enter("654321");assertTrue(ledger.accept(event("654321","same","GAME_EVENT")));
    }
    @Test void snapshotPartsAreDelegatedToAssemblerAndInvalidIdsRejected(){
        var ledger=new RoomEventLedger();ledger.enter("123456");
        assertFalse(ledger.accept(event("123456","","GAME_EVENT")));
        assertFalse(ledger.accept(event("123456"," ", "GAME_EVENT")));
        var part=event("123456","same","STATE_SNAPSHOT");
        assertTrue(ledger.accept(part));assertTrue(ledger.accept(part));
    }
}
