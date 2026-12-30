package com.twinfront.frontend.ui;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MatchStatisticsPresentationTest {
    private ObjectNode outcome(){
        var r=Frames.JSON.createObjectNode().put("winnerPlayerId","a").put("resultReason","SURRENDER").put("endTick",1234);
        var rows=r.putArray("statistics");
        for(int slot:new int[]{2,1}){
            var row=rows.addObject().put("playerId",slot==1?"a":"b").put("slot",slot).put("factionId","OTTOMAN");
            for(String c:MatchStatisticsPresentation.COUNTERS)row.put(c,slot);
            var gathered=row.putObject("gathered");var stock=row.putObject("finalResources");
            for(String resource:MatchStatisticsPresentation.RESOURCES){gathered.put(resource,slot*10);stock.put(resource,200);}
        }
        return r;
    }
    @Test void sortsBySlotAndMarksOwnSideEvenWhenSameFaction(){
        var r=outcome();var left=OutcomePresentation.from(r,"a",20);var right=OutcomePresentation.from(r,"b",20);
        assertTrue(left.statistics().available());assertTrue(right.statistics().available());
        var rows=left.statistics().players();assertEquals(1,rows.getFirst().slot());assertTrue(rows.getFirst().own());
        assertFalse(rows.getLast().own());assertTrue(right.statistics().players().getLast().own());
        assertEquals(50,rows.getFirst().totalGathered());assertEquals(100,rows.getLast().totalGathered());
        assertEquals(OutcomePresentation.Kind.VICTORY,left.kind());assertEquals(OutcomePresentation.Kind.DEFEAT,right.kind());
    }
    @Test void oldServerOrMalformedStatisticsNeverFabricatesZeroes(){
        var r=outcome();r.remove("statistics");
        assertFalse(OutcomePresentation.from(r,"a",20).statistics().available());
        r=outcome();((ObjectNode)r.path("statistics").get(0)).remove("unitsLost");
        assertFalse(OutcomePresentation.from(r,"a",20).statistics().available());
        r=outcome();((ObjectNode)r.path("statistics").get(0)).put("unitsLost",-1);
        assertFalse(OutcomePresentation.from(r,"a",20).statistics().available());
    }
    @Test void rejectsDuplicateSlotsAndUnknownIdentity(){
        var r=outcome();((ObjectNode)r.path("statistics").get(0)).put("slot",1);
        assertFalse(OutcomePresentation.from(r,"a",20).statistics().available());
        assertFalse(OutcomePresentation.from(outcome(),"other",20).statistics().available());
    }
    @Test void drawWithValidRowsShowsStats(){
        var r=outcome();r.putNull("winnerPlayerId").put("resultReason","DRAW_TIME_LIMIT");
        var p=OutcomePresentation.from(r,"a",20);
        assertEquals(OutcomePresentation.Kind.DRAW,p.kind());assertTrue(p.statistics().available());
    }
}
