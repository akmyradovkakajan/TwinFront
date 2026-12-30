package com.twinfront.frontend.ui;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;

/** Read the final authoritative counters, not deltas from client snapshots or network events. */
record MatchStatisticsPresentation(List<Player> players) {
    static final List<String> RESOURCES=List.of("wood","stone","food","gold","iron");
    static final List<String> COUNTERS=List.of("unitsTrained","unitsLost","unitsRemaining","buildingsCompleted",
            "buildingsLost","buildingsRemaining","damageDealt","peakPopulation","finalPopulation");
    record Player(int slot,String faction,boolean own,Map<String,Long> counts,Map<String,Long> gathered,Map<String,Long> stock){
        Player {counts=Map.copyOf(counts);gathered=Map.copyOf(gathered);stock=Map.copyOf(stock);}
        long count(String name){return counts.get(name);}
        long totalGathered(){return gathered.values().stream().mapToLong(Long::longValue).sum();}
    }
    MatchStatisticsPresentation {players=List.copyOf(players);}
    boolean available(){return players.size()==2;}
    static MatchStatisticsPresentation unavailable(){return new MatchStatisticsPresentation(List.of());}
    static MatchStatisticsPresentation from(JsonNode rows,String ownPlayerId){
        if(!rows.isArray()||rows.size()!=2||ownPlayerId==null||ownPlayerId.isBlank())return unavailable();
        try{
            List<Player> result=new ArrayList<>();Set<Integer> slots=new HashSet<>();Set<String> ids=new HashSet<>();
            for(JsonNode row:rows){
                if(!row.isObject())return unavailable();
                var slotNode=row.path("slot");String id=row.path("playerId").asText(""),faction=row.path("factionId").asText("");
                if(!slotNode.isIntegralNumber()||!slotNode.canConvertToInt()||!row.path("playerId").isTextual()||
                        id.isBlank()||!ids.add(id)||!row.path("factionId").isTextual()||
                        !Set.of("OTTOMAN","BYZANTINE").contains(faction))return unavailable();
                int slot=slotNode.asInt();
                if((slot!=1&&slot!=2)||!slots.add(slot))return unavailable();
                Map<String,Long> counts=read(row,COUNTERS),gathered=read(row.path("gathered"),RESOURCES),stock=read(row.path("finalResources"),RESOURCES);
                if(counts.get("peakPopulation")<counts.get("finalPopulation"))return unavailable();
                // Prevent overflow in the presentation of totals, even for a malformed server payload.
                long total=0;for(long v:gathered.values())total=Math.addExact(total,v);
                result.add(new Player(slot,faction,id.equals(ownPlayerId),counts,gathered,stock));
            }
            if(!ids.contains(ownPlayerId))return unavailable();
            return new MatchStatisticsPresentation(result.stream().sorted(Comparator.comparingInt(Player::slot)).toList());
        }catch(IllegalArgumentException|ArithmeticException invalid){return unavailable();}
    }
    private static Map<String,Long> read(JsonNode row,List<String> keys){
        if(!row.isObject())throw new IllegalArgumentException("Expected statistics object");
        Map<String,Long> values=new LinkedHashMap<>();
        for(String key:keys){
            var n=row.path(key);
            if(!n.isIntegralNumber()||!n.canConvertToLong()||n.asLong()<0)throw new IllegalArgumentException("Invalid statistic "+key);
            values.put(key,n.asLong());
        }
        return values;
    }
}
