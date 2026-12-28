package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.HashSet;
import java.util.Set;

/** Match/room lifetime deduplication before any UI or loading side effect. */
final class RoomEventLedger {
    private String room;
    private final Set<String> seen=new HashSet<>();

    void enter(String roomId){
        if(!java.util.Objects.equals(room,roomId)){
            seen.clear();
            room=roomId;
        }
    }
    boolean accept(ObjectNode frame){
        if(room==null||!room.equals(frame.path("roomId").asText())
                ||!frame.path("eventId").isTextual())return false;
        String id=frame.path("eventId").textValue();
        if(id.isBlank()||id.length()>128)return false;
        // SnapshotAssembler separately deduplicates by tick/snapshotId/partIndex.
        // Do not drop distinct parts that share a logical event ID.
        if("STATE_SNAPSHOT".equals(frame.path("type").asText()))return true;
        return seen.add(id);
    }
}
