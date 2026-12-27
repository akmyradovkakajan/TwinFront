package com.twinfront.frontend.rendering;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;

/** Immutable client projection of the authoritative complete snapshot. */
public record LiveSnapshot(long tick,int ownSlot,int activePopulation,int reservedPopulation,
                           Map<String,Integer> resources,List<Entity> entities,String status,String ownFaction) {
    public record Training(String type,int remainingTicks,int reservedPopulation){}
    public record Entity(String id,String owner,PreviewMap.MapObject sprite,int maxHp,
                         String state,String facing,int buildTicks,int requiredBuildTicks,
                         boolean complete,List<Training> queue,String targetId,int range,int cooldownTicks,int cooldownRemaining) {
        public Entity(String id,String owner,PreviewMap.MapObject sprite,int maxHp,
                      String state,String facing,int buildTicks,int requiredBuildTicks,
                      boolean complete,List<Training> queue,String targetId){
            this(id,owner,sprite,maxHp,state,facing,buildTicks,requiredBuildTicks,complete,queue,targetId,0,0,0);
        }
        public Entity(String id,String owner,PreviewMap.MapObject sprite,int maxHp){
            this(id,owner,sprite,maxHp,"IDLE","SOUTH",0,0,true,List.of(),"");
        }
        public Entity {queue=List.copyOf(queue);}
        public boolean unit(){return "units".equals(sprite.category());}
        public boolean building(){return "buildings".equals(sprite.category());}
        public boolean alive(){return sprite.hp()>0;}
    }
    public LiveSnapshot(long tick,int ownSlot,int activePopulation,int reservedPopulation,
                        Map<String,Integer> resources,List<Entity> entities,String status){
        this(tick,ownSlot,activePopulation,reservedPopulation,resources,entities,status,"");
    }
    public LiveSnapshot {resources=Map.copyOf(resources);entities=List.copyOf(entities);}

    public static LiveSnapshot from(JsonNode p,String playerId){
        Map<String,Integer> slots=new HashMap<>();
        JsonNode own=null;
        for(JsonNode row:p.path("players")){
            String id=row.path("playerId").asText();
            slots.put(id,row.path("slot").asInt());if(id.equals(playerId))own=row;
        }
        if(own==null)throw new IllegalArgumentException("Own player missing in snapshot");
        Map<String,Integer> resources=new HashMap<>();
        for(String n:List.of("wood","stone","food","gold","iron"))resources.put(n,own.path("resources").path(n).asInt());
        List<Entity> result=new ArrayList<>();
        for(JsonNode u:p.path("units")){
            // Current baseline has no garrison implementation. Future authoritative hidden units are not pickable.
            if("GARRISONED".equals(u.path("state").asText())||u.path("garrisoned").asBoolean()||
                    !u.path("position").isObject()||u.path("hp").asInt()<=0)continue;
            result.add(entity(u,"unitId","position","units",1,1,slots));
        }
        for(JsonNode b:p.path("buildings")){
            if(b.path("hp").asInt()<=0)continue;
            result.add(entity(b,"buildingId","footprintTopLeft","buildings",
                    b.path("footprintW").asInt(),b.path("footprintH").asInt(),slots));
        }
        for(JsonNode r:p.path("resourceNodes")){
            int remaining=r.path("remaining").asInt();if(remaining<=0)continue;
            var pos=r.path("position");
            result.add(new Entity(r.path("nodeId").asText(),"",new PreviewMap.MapObject(r.path("type").asText(),
                    pos.path("x").asInt(),pos.path("y").asInt(),0,1,1,remaining,"resources","",0),0));
        }
        return new LiveSnapshot(p.path("matchTick").asLong(),own.path("slot").asInt(),own.path("activePopulation").asInt(),
                own.path("reservedPopulation").asInt(),resources,result,p.path("status").asText(),own.path("factionId").asText());
    }
    private static Entity entity(JsonNode n,String id,String pos,String category,int w,int h,Map<String,Integer> slots){
        var xy=n.path(pos);String owner=n.path("ownerPlayerId").asText();
        Integer slot=slots.get(owner);
        if(slot==null)throw new IllegalArgumentException("Unknown entity owner");
        String faction=n.path("factionId").asText().toLowerCase(Locale.ROOT);
        List<Training> queue=new ArrayList<>();
        for(JsonNode t:n.path("trainingQueue"))queue.add(new Training(t.path("unitType").asText(),t.path("remainingTicks").asInt(),t.path("reservedPopulation").asInt()));
        return new Entity(n.path(id).asText(),owner,new PreviewMap.MapObject(n.path("type").asText(),
                xy.path("x").asInt(),xy.path("y").asInt(),slot,w,h,0,category,faction,n.path("hp").asInt()),
                n.path("maxHp").asInt(),n.path("state").asText("IDLE"),n.path("facing").asText("SOUTH"),
                n.path("buildTicks").asInt(),n.path("requiredBuildTicks").asInt(),
                n.path("complete").asBoolean(true),queue,n.path("targetId").asText(""),n.path("range").asInt(),
                n.path("attackCooldownTicks").asInt(),n.path("cooldownRemainingTicks").asInt());
    }
    public List<PreviewMap.MapObject> sprites(){return entities.stream().map(Entity::sprite).toList();}
    public Entity entity(String id){if(id==null)return null;return entities.stream().filter(e->id.equals(e.id())).findFirst().orElse(null);}
}
