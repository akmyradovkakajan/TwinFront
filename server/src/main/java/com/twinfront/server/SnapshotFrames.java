package com.twinfront.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** IR-04：按实体集合切分，不切断单实体；各片独立合法JSON，同一Tick及snapshotId。 */
final class SnapshotFrames {
    private static final List<String> ARRAYS=List.of("players","units","buildings","resourceNodes");
    private SnapshotFrames(){}
    static List<ObjectNode> split(ObjectNode full) {
        if(size(full)<=Frames.MAX_LENGTH-128) return List.of(full);
        ObjectNode base=full.deepCopy();
        ObjectNode bp=base.withObject("/payload");
        bp.put("snapshotId",UUID.randomUUID().toString()).put("partIndex",Integer.MAX_VALUE).put("partCount",Integer.MAX_VALUE);
        for(String name:ARRAYS)bp.putArray(name);
        int overhead=size(base);
        List<ObjectNode> parts=new ArrayList<>();
        ObjectNode current=base.deepCopy(); int used=overhead;
        for(String name:ARRAYS) {
            for(JsonNode entity:full.path("payload").path(name)) {
                int length=size(entity)+1;
                if(used+length>Frames.MAX_LENGTH-128) {
                    if(used==overhead)throw new IllegalArgumentException("Single snapshot entity too large");
                    parts.add(current);current=base.deepCopy();used=overhead;
                }
                if(used+length>Frames.MAX_LENGTH-128)throw new IllegalArgumentException("Single snapshot entity too large");
                current.withObject("/payload").withArray(name).add(entity);
                used+=length;
            }
        }
        parts.add(current);
        for(int i=0;i<parts.size();i++){
            var part=parts.get(i);
            part.withObject("/payload").put("partIndex",i).put("partCount",parts.size());
            if(size(part)>Frames.MAX_LENGTH-128)throw new IllegalStateException("Snapshot frame exceeds limit");
        }
        return List.copyOf(parts);
    }
    private static int size(JsonNode node) {
        try{return Frames.JSON.writeValueAsBytes(node).length;}
        catch(java.io.IOException e){throw new IllegalArgumentException("Cannot serialize snapshot",e);}
    }
}
