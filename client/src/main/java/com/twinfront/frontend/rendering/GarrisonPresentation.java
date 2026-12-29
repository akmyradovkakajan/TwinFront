package com.twinfront.frontend.rendering;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.shared.protocol.GameWireAdapter;
import java.util.*;

/** Reads the Student 4 contract; neither commands nor notification events mutate world state. */
public final class GarrisonPresentation {
    private GarrisonPresentation(){}
    public record Occupant(String commanderId,String keepId,String type,int hp,int maxHp){}
    public record Projection(Map<String,Occupant> ownKeeps,Set<String> hiddenIds){
        public Projection{ownKeeps=Map.copyOf(ownKeeps);hiddenIds=Set.copyOf(hiddenIds);}
    }
    private static String id(JsonNode n){return GameWireAdapter.entityId(GameWireAdapter.parseEntityId(n));}
    private static boolean commander(String type){return "sultan".equals(type)||"emperor".equals(type);}
    private static boolean absent(JsonNode node,String field){return !node.hasNonNull(field);}

    public static Projection read(JsonNode payload,String ownPlayer){
        Map<String,JsonNode> hidden=new HashMap<>();
        Set<String> hiddenIds=new HashSet<>();
        for(var unit:payload.path("units")){
            if("GARRISONED".equals(unit.path("state").asText())){
                String uid=id(unit.get("unitId"));
                hiddenIds.add(uid);
                if(!commander(unit.path("type").asText())||unit.path("hp").asInt()<=0||
                        !unit.has("position")||!unit.get("position").isNull()||
                        !unit.has("targetId")||!unit.get("targetId").isNull()||
                        !unit.has("destination")||!unit.get("destination").isNull())
                    throw new IllegalArgumentException("Invalid garrisoned unit");
                id(unit.get("garrisonedInBuildingId"));
                if(hidden.put(uid,unit)!=null)throw new IllegalArgumentException("Duplicate commander");
            }else if(unit.hasNonNull("garrisonedInBuildingId")){
                throw new IllegalArgumentException("Visible unit has garrison reference");
            }
        }
        Map<String,Occupant> own=new HashMap<>();
        for(var keep:payload.path("buildings")){
            if(absent(keep,"garrisonedCommanderId"))continue;
            String kid=id(keep.get("buildingId")),uid=id(keep.get("garrisonedCommanderId"));
            JsonNode unit=hidden.remove(uid);
            if(unit==null||!kid.equals(id(unit.get("garrisonedInBuildingId")))||
                    !keep.path("ownerPlayerId").asText().equals(unit.path("ownerPlayerId").asText())||
                    !"keep".equals(keep.path("type").asText())||!keep.path("complete").asBoolean(false)||keep.path("hp").asInt()<=0)
                throw new IllegalArgumentException("Inconsistent garrison reference");
            if(ownPlayer.equals(keep.path("ownerPlayerId").asText())){
                own.put(kid,new Occupant(uid,kid,unit.path("type").asText(),unit.path("hp").asInt(),unit.path("maxHp").asInt()));
            }
        }
        if(!hidden.isEmpty())throw new IllegalArgumentException("Garrisoned commander without keep");
        return new Projection(own,hiddenIds);
    }
    public static boolean isCommander(LiveSnapshot.Entity e){return e!=null&&e.unit()&&e.alive()&&commander(e.sprite().type());}
    public static boolean ownKeep(LiveSnapshot.Entity e,String own){return e!=null&&e.building()&&e.alive()&&own.equals(e.owner())&&"keep".equals(e.sprite().type());}
    public static String enterBlock(LiveSnapshot snapshot,String own,LiveSnapshot.Entity actor,LiveSnapshot.Entity keep){
        if(!isCommander(actor)||!own.equals(actor.owner()))return "Select one of your commanders.";
        if(!ownKeep(keep,own)||!keep.complete())return "Choose your completed main keep.";
        if(snapshot==null||snapshot.garrisons().containsKey(keep.id()))return "Keep already occupied or unavailable.";
        return "";
    }
    /** Validated decimal strings, exactly the two fields defined by Shared. */
    public static ObjectNode payload(String commanderId,String keepId){
        var result=Frames.JSON.createObjectNode().put("commanderId",commanderId).put("keepId",keepId);
        id(result.get("commanderId"));id(result.get("keepId"));return result;
    }
    public static Optional<String> notice(JsonNode event,String own){
        if(!"COMMANDER_EXITED".equals(event.path("eventType").asText())||!own.equals(event.path("playerId").asText()))return Optional.empty();
        try{
            var data=event.path("data");
            String commanderId=id(data.get("commanderId"));
            id(data.get("keepId"));
            if(!commanderId.equals(id(event.get("entityId"))))return Optional.empty();
            return switch(data.path("reason").asText()){
                case "MANUAL" -> data.has("targetId")&&data.get("targetId").isNull()?Optional.of("Commander left the keep."):Optional.empty();
                case "AUTO_DEFEND" -> Optional.of("Commander left the keep to defend against enemy #"+id(data.get("targetId"))+".");
                default -> Optional.empty();
            };
        }catch(IllegalArgumentException ex){return Optional.empty();}
    }
}
