package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;

/** Student 3测试端参考组装器，不修改Student 1正式UI。只提交完整、较新、同房间的快照。 */
public final class SnapshotAssembler {
    private static final List<String> ARRAYS=List.of("players","units","buildings","resourceNodes");
    private final String roomId;
    private long applied=-1, pendingTick=-1;
    private String snapshotId;
    private ObjectNode metadata;
    private ObjectNode[] parts;
    private int received;
    public SnapshotAssembler(String roomId){this.roomId=roomId;}

    /** 返回完整快照payload，未完整或旧快照返回null。TCP有序，但允许分片乱序及相同重复。 */
    public ObjectNode accept(ObjectNode frame){
        if(!"STATE_SNAPSHOT".equals(frame.path("type").asText())||!roomId.equals(frame.path("roomId").asText())||
                !(frame.get("payload") instanceof ObjectNode p)||!frame.path("serverTick").isIntegralNumber()||
                !p.path("matchTick").isIntegralNumber())return null;
        long tick=frame.path("serverTick").asLong();
        if(tick<0||tick!=p.path("matchTick").asLong()||tick<=applied||tick<pendingTick)return null;
        for(String key:ARRAYS)if(!p.path(key).isArray())return null;
        boolean fragmented=p.has("snapshotId")||p.has("partIndex")||p.has("partCount");
        if(!fragmented){applied=tick;clear();return p.deepCopy();}
        if(!p.path("snapshotId").isTextual()||!p.path("partIndex").isIntegralNumber()||!p.path("partCount").isIntegralNumber()||
                !p.path("partIndex").canConvertToInt()||!p.path("partCount").canConvertToInt())return null;
        String id=p.path("snapshotId").asText();
        int index=p.path("partIndex").asInt(), count=p.path("partCount").asInt();
        if(id.isBlank()||id.length()>128||count<2||count>256||index<0||index>=count)return null;
        ObjectNode meta=p.deepCopy();meta.remove(List.of("snapshotId","partIndex","partCount"));
        for(String key:ARRAYS)meta.remove(key);
        if(tick>pendingTick||parts==null){clear();pendingTick=tick;snapshotId=id;metadata=meta;parts=new ObjectNode[count];}
        if(!id.equals(snapshotId)||count!=parts.length||!meta.equals(metadata))return null;
        if(parts[index]!=null){
            if(!parts[index].equals(p)){clear();pendingTick=tick;} // 不接受冲突重复
            return null;
        }
        parts[index]=p.deepCopy();received++;
        if(received!=parts.length)return null;
        ObjectNode assembled=metadata.deepCopy();
        for(String key:ARRAYS){var array=assembled.putArray(key);for(ObjectNode part:parts)for(JsonNode item:part.path(key))array.add(item);}
        applied=tick;clear();return assembled;
    }
    private void clear(){parts=null;metadata=null;snapshotId=null;received=0;pendingTick=-1;}
}
