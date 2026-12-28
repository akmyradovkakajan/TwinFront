package com.twinfront.frontend.rendering;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.TreeMap;

/** Interpret Student 3's existing per-unit results. Never derive acceptance from position. */
public final class GroupCommandFeedback {
    private GroupCommandFeedback(){}
    public static String describe(JsonNode payload,String type){
        JsonNode rows=payload.path("results");
        if(!rows.isArray()||rows.isEmpty())return payload.path("code").asText(type)+" "+payload.path("message").asText("");
        int accepted=0,failed=0;
        Map<String,Integer> reasons=new TreeMap<>();
        for(var row:rows){
            if(row.path("accepted").isBoolean()&&row.path("accepted").booleanValue())accepted++;
            else{
                failed++;
                String code=row.path("code").asText("UNKNOWN");
                if(!code.matches("[A-Z0-9_]{1,64}"))code="UNKNOWN";
                reasons.merge(code,1,Integer::sum);
            }
        }
        StringBuilder summary=new StringBuilder("Group order: ").append(accepted).append("/").append(accepted+failed).append(" accepted");
        if(failed>0){
            summary.append(" | ").append(failed).append(" failed: ");
            boolean first=true;
            for(var x:reasons.entrySet()){
                if(!first)summary.append(", ");
                summary.append(x.getKey()).append(" ×").append(x.getValue());first=false;
            }
        }
        return summary.toString();
    }
}
