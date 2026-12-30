package com.twinfront.frontend.rendering;

import com.twinfront.shared.game.GameCommand;
import com.twinfront.shared.game.GridCell;
import com.twinfront.shared.model.BuildingType;
import com.twinfront.shared.protocol.Frames;
import com.twinfront.shared.protocol.GameWireAdapter;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** FR-093 / AC31: P1 construction uses the same client/server contract as P0. */
class AuxiliaryBuildingsTest {
    private final InteractionRules rules=new InteractionRules();
    private final InteractionHints hints=new InteractionHints(rules);
    private static final Map<String,Integer> RICH=Map.of("wood",1000,"stone",1000,"food",1000,"gold",1000,"iron",1000);
    private static final List<String> FACTIONS=List.of("OTTOMAN","BYZANTINE");
    private List<InteractionRules.BuildingOption> auxiliary(String faction){
        return rules.buildings(faction).stream().filter(o->InteractionRules.isAuxiliary(o.type())).toList();
    }
    private InteractionRules.BuildingOption option(String faction,String type){
        return rules.buildings(faction).stream().filter(o->o.type().equals(type)).findFirst().orElseThrow();
    }
    private LiveSnapshot.Entity entity(String id,String faction,int slot,String type,String category,int x,int y,int w,int h,boolean complete){
        return new LiveSnapshot.Entity(id,"p"+slot,new PreviewMap.MapObject(type,x,y,slot,w,h,0,category,faction.toLowerCase(Locale.ROOT),60),
                60,"IDLE","SOUTH",0,160,complete,List.of(),"");
    }
    private LiveSnapshot.Entity worker(String faction){
        return entity("1",faction,1,"worker","units",5,5,1,1,true);
    }
    private LiveSnapshot snapshot(String faction,Map<String,Integer> money,LiveSnapshot.Entity... es){
        return new LiveSnapshot(10,1,3,0,money,List.of(es),"IN_GAME",faction);
    }
    @Test void exactMenusIncludeFourLegalAuxiliaryChoicesPerFaction(){
        var core=List.of("barracks","wall","gate","tower","stable","siegeWorkshop");
        for(String faction:FACTIONS){
            var expected=new ArrayList<>(core);
            expected.addAll(List.of(faction.equals("OTTOMAN")?"mosque":"church","blacksmith","marketplace","residentialHouse"));
            assertEquals(expected,rules.buildings(faction).stream().map(InteractionRules.BuildingOption::type).toList());
        }
        assertTrue(rules.buildings("").isEmpty());
        assertTrue(rules.buildings(null).isEmpty());
        assertTrue(rules.buildings("UNKNOWN").isEmpty());
    }
    @Test void allAuxiliaryChoicesUseApprovedCostHpFootprintDurationAndLimit(){
        record Spec(int hp,int size,int seconds,int limit,int wood,int stone,int iron){}
        Map<String,Spec> expected=Map.of("mosque",new Spec(700,2,8,1,80,80,0),
                "church",new Spec(700,2,8,1,80,80,0),"blacksmith",new Spec(600,2,8,1,60,40,20),
                "marketplace",new Spec(600,2,8,1,80,40,0),"residentialHouse",new Spec(400,1,5,-1,40,20,0));
        for(String faction:FACTIONS)for(var o:auxiliary(faction)){
            var s=expected.get(o.type());var b=rules.config().buildings.get(o.type());
            assertEquals(s.hp(),b.hp);assertEquals(s.seconds(),b.buildTimeSeconds);
            assertEquals(s.size(),o.width());assertEquals(s.size(),o.height());assertEquals(s.limit(),o.limit());
            assertEquals(Map.of("wood",s.wood(),"stone",s.stone(),"iron",s.iron(),"gold",0,"food",0),o.cost());
            var w=worker(faction);String tip=hints.building(o,snapshot(faction,RICH,w),w);
            assertTrue(tip.contains("Max HP: "+s.hp()));
            assertTrue(tip.contains("Build time: "+s.seconds()+" s"));
            assertTrue(tip.contains("No unit production, trade, research, religious or population bonus"));
        }
    }
    @Test void placementOfEveryAuxiliaryRespectsTerrainAndFootprint(){
        var map=PreviewMap.load();
        for(String faction:FACTIONS)for(var o:auxiliary(faction)){
            var w=worker(faction);var s=snapshot(faction,RICH,w);
            assertTrue(rules.placement(map,s,w,o,20,20).valid(),o.type());
            assertFalse(rules.placement(map,s,w,o,160,160).valid());
            assertFalse(rules.placement(map,s,w,o,76,76).valid());
            var obstruction=entity("2",faction,2,"worker","units",20,20,1,1,true);
            assertEquals("Occupied footprint",rules.placement(map,snapshot(faction,RICH,w,obstruction),w,o,20,20).reason());
            assertEquals("Insufficient resources",rules.constructionBlock(snapshot(faction,Map.of(),w),w,o));
        }
    }
    @Test void wrongFactionAndInitialKeepCannotBePlacedEvenWithStaleOptions(){
        for(String faction:FACTIONS){
            var w=worker(faction);var s=snapshot(faction,RICH,w);
            String other=faction.equals("OTTOMAN")?"BYZANTINE":"OTTOMAN";
            var wrong=option(other,other.equals("OTTOMAN")?"mosque":"church");
            assertFalse(rules.placement(PreviewMap.load(),s,w,wrong,20,20).valid());
            var keep=new InteractionRules.BuildingOption("keep",3,3,1,Map.of());
            assertFalse(rules.placement(PreviewMap.load(),s,w,keep,20,20).valid());
        }
    }
    @Test void LimitsIncludeUnfinishedBuildingsButNotOpponentAndHousesAreUnlimited(){
        for(String faction:FACTIONS)for(var o:auxiliary(faction)){
            var w=worker(faction);
            for(boolean complete:List.of(false,true)){
                var own=entity("2",faction,1,o.type(),"buildings",30,30,o.width(),o.height(),complete);
                var opponent=entity("3",faction,2,o.type(),"buildings",35,35,o.width(),o.height(),true);
                assertEquals(o.limit()<0?"":"Building limit reached",
                        rules.constructionBlock(snapshot(faction,RICH,w,own),w,o));
                assertEquals("",rules.constructionBlock(snapshot(faction,RICH,w,opponent),w,o));
            }
        }
    }
    @Test void auxiliaryBuildingsOfferNoUnitTrainingEvenWithStaleUnitOption(){
        for(String faction:FACTIONS)for(var o:auxiliary(faction)){
            assertTrue(rules.trainable(o.type(),faction).isEmpty());
            var b=entity("2",faction,1,o.type(),"buildings",20,20,o.width(),o.height(),true);
            var stale=rules.trainable("keep",faction).getFirst();
            assertEquals("Auxiliary building does not train units",rules.trainingBlock(snapshot(faction,RICH,b),b,stale));
            assertTrue(hints.entity(b,snapshot(faction,RICH,b)).contains("No unit production"));
        }
        assertEquals(200,rules.config().maxPopulation);
    }
    @Test void existingBuildWireFormatDecodesEveryNewMenuChoice()throws Exception{
        var wire=new GameWireAdapter(OfficialMatchMetadata.loadDefault());
        for(String faction:FACTIONS)for(var o:auxiliary(faction)){
            var payload=Frames.JSON.createObjectNode().put("unitId","1").put("buildingType",o.type()).put("x",20).put("y",20);
            var decoded=wire.decode("BUILD",payload);
            assertFalse(decoded.grouped());assertEquals(GameCommand.Type.BUILD,decoded.type());
            assertEquals(GameCommand.build(1,BuildingType.from(o.type()),new GridCell(20,20)),decoded.commands().getFirst());
        }
    }
    @Test void allEightFactionBuildingCombinationsHaveExistingBaseAndFourDirectionalPngs()throws Exception{
        for(String faction:FACTIONS)for(var o:auxiliary(faction)){
            String base="/assets/buildings/"+faction.toLowerCase(Locale.ROOT)+"/"+o.type();
            for(String suffix:List.of("","_0","_90","_180","_270")){
                String path=base+suffix+".png";
                try(var stream=getClass().getResourceAsStream(path)){
                    assertNotNull(stream,path);
                    var img=ImageIO.read(stream);
                    assertNotNull(img,path);
                    assertTrue(img.getWidth()>0&&img.getHeight()>0,path);
                }
            }
        }
    }
}
