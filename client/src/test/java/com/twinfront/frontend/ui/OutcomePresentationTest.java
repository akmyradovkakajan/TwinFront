package com.twinfront.frontend.ui;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class OutcomePresentationTest {
    private final ObjectMapper json=new ObjectMapper();
    private ObjectNode result(String winner,String reason,long tick){
        ObjectNode r=json.createObjectNode();
        if(winner==null)r.putNull("winnerPlayerId");else r.put("winnerPlayerId",winner);
        return r.put("resultReason",reason).put("endTick",tick);
    }

    @Test void victoryAndDefeatUseSameAuthoritativeOutcome(){
        var r=result("p1","SURRENDER",1234);
        var winner=OutcomePresentation.from(r,"p1",20);
        var loser=OutcomePresentation.from(r,"p2",20);
        assertEquals(OutcomePresentation.Kind.VICTORY,winner.kind());
        assertEquals(OutcomePresentation.Kind.DEFEAT,loser.kind());
        assertEquals("01:01",winner.duration());
        assertEquals(winner.reason(),loser.reason());
    }

    @Test void mixedForfeitRemainsDrawForBothPlayers(){
        var r=result(null,"DRAW_MIXED_FORFEIT",1234);
        for(String player:new String[]{"p1","p2"})
            assertEquals(OutcomePresentation.Kind.DRAW,OutcomePresentation.from(r,player,20).kind());
    }

    @Test void timeLimitDurationIsServerTickBased(){
        var r=result(null,"DRAW_TIME_LIMIT",36000);
        var p=OutcomePresentation.from(r,"p1",20);
        assertEquals(OutcomePresentation.Kind.DRAW,p.kind());
        assertEquals("30:00",p.duration());
    }

    @Test void missingWinnerIsNotFabricatedDraw(){
        var r=result(null,"DRAW_BOTH_KEEP",10);r.remove("winnerPlayerId");
        assertEquals(OutcomePresentation.Kind.UNAVAILABLE,OutcomePresentation.from(r,"p1",20).kind());
    }

    @Test void inconsistentWinnerAndReasonAreNotFabricatedResults(){
        for(var r:new ObjectNode[]{result("p1","DRAW_TIME_LIMIT",36000),result(null,"SURRENDER",100)})
            assertEquals(OutcomePresentation.Kind.UNAVAILABLE,OutcomePresentation.from(r,"p1",20).kind());
    }

    @Test void invalidTimeOrIncompletePayloadIsNotResult(){
        assertEquals(OutcomePresentation.Kind.UNAVAILABLE,OutcomePresentation.from(result("p1","SURRENDER",-1),"p1",20).kind());
        assertEquals(OutcomePresentation.Kind.UNAVAILABLE,OutcomePresentation.from(json.createObjectNode(),"p1",20).kind());
    }

    @Test void eachKnownAuthoritativeReasonMapsToCorrectKind(){
        for(String reason:new String[]{"KEEP_DESTROYED","SURRENDER","DISCONNECT_TIMEOUT"})
            assertEquals(OutcomePresentation.Kind.VICTORY,OutcomePresentation.from(result("p1",reason,20),"p1",20).kind());
        for(String reason:new String[]{"DRAW_BOTH_KEEP","DRAW_BOTH_SURRENDER","DRAW_BOTH_TIMEOUT","DRAW_TIME_LIMIT","DRAW_MIXED_FORFEIT"})
            assertEquals(OutcomePresentation.Kind.DRAW,OutcomePresentation.from(result(null,reason,20),"p1",20).kind());
    }
}
