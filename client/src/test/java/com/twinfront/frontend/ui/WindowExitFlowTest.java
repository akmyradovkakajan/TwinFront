package com.twinfront.frontend.ui;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import org.junit.jupiter.api.Test;
import static com.twinfront.frontend.ui.WindowExitFlow.Decision.*;
import static org.junit.jupiter.api.Assertions.*;

class WindowExitFlowTest {
    private static ObjectNode response(String type,String id,boolean accepted){
        var f=Frames.message(type).put("requestId",id);
        f.withObject("/payload").put("accepted",accepted);return f;
    }
    @Test void onlyMatchingAcknowledgementCloses(){
        var flow=new WindowExitFlow();assertEquals(NONE,flow.begin("close"));
        assertTrue(flow.busy());assertEquals(NONE,flow.response(response("COMMAND_RESULT","other",true)));
        assertTrue(flow.waiting());assertEquals(CLOSE,flow.response(response("COMMAND_RESULT","close",true)));
        assertFalse(flow.busy());assertEquals(NONE,flow.response(response("COMMAND_RESULT","close",true)));
    }
    @Test void unrelatedResponseCannotCloseEvenWithMatchingId(){
        var flow=new WindowExitFlow();flow.begin("close");
        assertEquals(NONE,flow.response(response("ROOM_ACTION_RESULT","close",true)));assertTrue(flow.waiting());
        assertEquals(NONE,flow.response(Frames.message("COMMAND_RESULT").put("requestId","close")));assertTrue(flow.waiting());
    }
    @Test void rejectionAllowsAnotherAttempt(){
        var flow=new WindowExitFlow();flow.begin("close");
        assertEquals(REJECTED,flow.response(response("COMMAND_RESULT","close",false)));assertFalse(flow.busy());
        flow.begin("new");assertEquals(REJECTED,flow.response(response("ERROR","new",false)));
        assertFalse(flow.busy());
    }
    @Test void terminalServerOutcomeCanCloseBeforeAcknowledgement(){
        var flow=new WindowExitFlow();flow.begin("close");
        assertEquals(CLOSE,flow.authoritativeEnd());assertFalse(flow.busy());
        assertEquals(NONE,flow.authoritativeEnd());
    }
    @Test void connectionLossDoesNotCloseUntilExplicitChoice(){
        var flow=new WindowExitFlow();flow.begin("close");
        assertEquals(ASK_DISCONNECT,flow.lost());assertTrue(flow.uncertain());
        assertEquals(NONE,flow.lost());
        assertEquals(NONE,flow.chooseDisconnect(false));assertFalse(flow.busy());
        assertEquals(ASK_DISCONNECT,flow.begin(null));
        assertEquals(CLOSE,flow.chooseDisconnect(true));
    }
    @Test void requestTimeoutIsScopedAndLateAcknowledgementsDoNotClose(){
        var flow=new WindowExitFlow();flow.begin("close");
        assertEquals(NONE,flow.response(response("CLIENT_REQUEST_TIMEOUT","other",false)));
        assertEquals(ASK_DISCONNECT,flow.response(response("CLIENT_REQUEST_TIMEOUT","close",false)));
        assertEquals(NONE,flow.response(response("COMMAND_RESULT","close",true)));
        assertEquals(NONE,flow.chooseDisconnect(false));assertFalse(flow.busy());
    }
    @Test void repeatedCloseCannotReplacePendingRequest(){
        var flow=new WindowExitFlow();flow.begin("first");
        assertEquals(NONE,flow.begin("second"));
        assertEquals(NONE,flow.response(response("COMMAND_RESULT","second",true)));
        assertEquals(CLOSE,flow.response(response("COMMAND_RESULT","first",true)));
    }
}
