package com.twinfront.frontend.rendering;

import com.twinfront.shared.model.ConfigLoader;
import com.twinfront.shared.model.GameConfig;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import java.io.IOException;
import java.util.*;

/** Client-side advisory checks only: the server independently validates every command. */
public final class InteractionRules {
    public record BuildingOption(String type,int width,int height,int limit,Map<String,Integer> cost){}
    public record UnitOption(String type,int population,Map<String,Integer> cost){}
    public record Placement(int x,int y,int width,int height,boolean valid,String reason,PreviewMap.MapObject ghost){
        public Placement(int x,int y,int width,int height,boolean valid,String reason){this(x,y,width,height,valid,reason,null);}
    }
    // FR-093: keep the existing build order, followed by faction-specific auxiliary buildings.
    // The Keep is an initial building, not a player construction choice.
    private static final List<String> BUILD_MENU=List.of("barracks","wall","gate","tower","stable","siegeWorkshop",
            "mosque","church","blacksmith","marketplace","residentialHouse");
    private static final Set<String> AUXILIARY=Set.of("mosque","church","blacksmith","marketplace","residentialHouse");
    private final GameConfig config;
    public InteractionRules(){
        try{config=ConfigLoader.loadGameConfigFromResource(OfficialMatchMetadata.BALANCE_RESOURCE);}
        catch(IOException ex){throw new IllegalStateException("Cannot load official game configuration",ex);}
    }
    GameConfig config(){return config;}
    public int maxTrainingQueue(){return config.maxTrainingQueue;}
    public boolean affordable(Map<String,Integer> balance,Map<String,Integer> cost){
        return cost.entrySet().stream().allMatch(e->balance.getOrDefault(e.getKey(),0)>=e.getValue());
    }
    public static String label(String type){
        if(type==null||type.isEmpty())return "";
        String s=type.replaceAll("([a-z])([A-Z])","$1 $2");
        return s.substring(0,1).toUpperCase(Locale.ROOT)+s.substring(1);
    }
    public static String costText(Map<String,Integer> cost){
        List<String> values=new ArrayList<>();
        for(String key:List.of("wood","stone","food","gold","iron")) if(cost.getOrDefault(key,0)>0)
            values.add(label(key)+" "+cost.get(key));
        return values.isEmpty()?"Free":String.join(" · ",values);
    }
    public static boolean isAuxiliary(String type){return type!=null&&AUXILIARY.contains(type);}
    private boolean knownFaction(String faction){
        return faction!=null&&config.factions.containsKey(faction.toUpperCase(Locale.ROOT));
    }
    private boolean canConstruct(String type,String faction){
        if(type==null||!knownFaction(faction)||!BUILD_MENU.contains(type))return false;
        var b=config.buildings.get(type);
        return b!=null&&allowed(b.faction,faction);
    }
    public List<BuildingOption> buildings(String faction){
        List<BuildingOption> result=new ArrayList<>();
        for(String type:BUILD_MENU){
            var b=config.buildings.get(type);
            if(!canConstruct(type,faction))continue;
            result.add(new BuildingOption(type,b.footprintW,b.footprintH,b.maxPerPlayer,Map.copyOf(b.cost)));
        }
        return List.copyOf(result);
    }
    private static boolean allowed(String f,String own){
        return f==null||"BOTH".equalsIgnoreCase(f)||f.equalsIgnoreCase(own);
    }
    public List<UnitOption> trainable(String building,String faction){
        var b=config.buildings.get(building);
        var f=config.factions.get(faction.toUpperCase(Locale.ROOT));
        if(b==null||b.trains==null||f==null)return List.of();
        List<UnitOption> result=new ArrayList<>();
        for(String type:b.trains){
            var u=config.units.get(type);
            if(u!=null&&u.trainable&&f.units.contains(type)&&allowed(u.faction,faction)&&building.equals(u.trainingBuilding))
                result.add(new UnitOption(type,u.populationCost,Map.copyOf(u.cost)));
        }
        return List.copyOf(result);
    }
    public String trainingBlock(LiveSnapshot snap,LiveSnapshot.Entity b,UnitOption u){
        if(snap==null||b==null||u==null)return "Select a training building and unit";
        if(b.sprite().slot()!=snap.ownSlot()||!b.building())return "Not your building";
        if(!b.complete())return "Building under construction";
        if(isAuxiliary(b.sprite().type()))return "Auxiliary building does not train units";
        if(b.queue().size()>=config.maxTrainingQueue)return "Queue full";
        if(snap.activePopulation()+snap.reservedPopulation()+u.population()>config.maxPopulation)return "Population limit";
        if(!affordable(snap.resources(),u.cost()))return "Insufficient resources";
        return "";
    }
    /** Advisory preflight shared by the construction panel and tile preview. */
    public String constructionBlock(LiveSnapshot snap,LiveSnapshot.Entity worker,BuildingOption type){
        if(type==null||snap==null||worker==null||!worker.unit()||!"worker".equals(worker.sprite().type())||
                worker.sprite().slot()!=snap.ownSlot()||!worker.alive())return "Select your worker";
        if(!"IDLE".equals(worker.state()))return "Worker must be idle";
        if(!canConstruct(type.type(),snap.ownFaction()))return "Building not available to your faction";
        if(!affordable(snap.resources(),type.cost()))return "Insufficient resources";
        if(type.limit()>=0&&snap.entities().stream().filter(e->e.building()&&e.sprite().slot()==snap.ownSlot()
                &&type.type().equals(e.sprite().type())).count()>=type.limit())return "Building limit reached";
        return "";
    }
    public Placement placement(PreviewMap map,LiveSnapshot snap,LiveSnapshot.Entity worker,BuildingOption type,int x,int y){
        return placement(map,snap,worker,type,x,y,0);
    }
    public Placement placement(PreviewMap map,LiveSnapshot snap,LiveSnapshot.Entity worker,BuildingOption type,int x,int y,int rotation){
        if(type==null)return null;
        String error=constructionBlock(snap,worker,type);
        if(error.isEmpty()){
            if(x<0||y<0||x+type.width()>map.width()||y+type.height()>map.height())error="Footprint outside map";
            else cells: for(int gx=x;gx<x+type.width();gx++)for(int gy=y;gy<y+type.height();gy++){
                if(!map.isBuildable(gx,gy)){error="Terrain blocked";break cells;}
                for(var entity:snap.entities()) if(entity.sprite().occupies(gx,gy)){error="Occupied footprint";break cells;}
            }
        }
        var ghost=snap!=null&&FortificationVisual.rotatable(type.type())?
                new PreviewMap.MapObject(type.type(),x,y,snap.ownSlot(),type.width(),type.height(),0,
                        "buildings",snap.ownFaction().toLowerCase(Locale.ROOT),1,rotation,false):null;
        return new Placement(x,y,type.width(),type.height(),error.isEmpty(),
                error.isEmpty()?"Locally valid; server makes final decision":error,ghost);
    }
}
