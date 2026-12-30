package com.twinfront.frontend.rendering;

import com.twinfront.shared.model.ConfigLoader;
import com.twinfront.shared.model.GameConfig;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class InteractionHintsTest {
    private final InteractionRules rules=new InteractionRules();
    private final InteractionHints hints=new InteractionHints(rules);
    private final GameConfig config;
    InteractionHintsTest() throws Exception {config=ConfigLoader.loadGameConfigFromResource(OfficialMatchMetadata.BALANCE_RESOURCE);}
    private final Map<String,Integer> rich=Map.of("wood",1000,"stone",1000,"food",1000,"gold",1000,"iron",1000);
    private LiveSnapshot snap(String faction, Map<String,Integer> money,int active,int reserved,LiveSnapshot.Entity... es){
        return new LiveSnapshot(10,1,active,reserved,money,List.of(es),"IN_GAME",faction);
    }
    private LiveSnapshot.Entity entity(String id,int slot,String type,String category,int hp,int max,boolean complete,String state,List<LiveSnapshot.Training> queue){
        var o=new PreviewMap.MapObject(type,20,20,slot,1,1,0,category,"ottoman",hp);
        return new LiveSnapshot.Entity(id,"player"+slot,o,max,state,"SOUTH",0,0,complete,queue,"");
    }
    private LiveSnapshot.Entity worker(){return entity("w",1,"worker","units",60,60,true,"IDLE",List.of());}
    private LiveSnapshot.Entity building(String type){return entity("b",1,type,"buildings",500,800,true,"IDLE",List.of());}
    private void includes(String actual,String... expected){for(String part:expected)assertTrue(actual.contains(part),()->"Missing '"+part+"' in:\n"+actual);}
    @Test void shortagesAreExactOrderedAndExcludeSufficientResources(){
        assertEquals("Missing: Wood 3 · Food 7 · Iron 2",InteractionHints.missingResources(
            Map.of("wood",2,"stone",6,"food",3,"gold",9),Map.of("wood",5,"stone",6,"food",10,"gold",1,"iron",2)));
        assertEquals("",InteractionHints.missingResources(rich,Map.of("wood",150)));
        assertEquals("",InteractionHints.missingResources(Map.of(),Map.of()));
    }
    @Test void everyResourceHudShowsLiveInventoryAndNodeRemainingSeparately(){
        for(String key:InteractionHints.RESOURCES){
            var s=snap("OTTOMAN",Map.of(key,42),3,0);
            var node=new LiveSnapshot.Entity("r","",new PreviewMap.MapObject(key,20,20,0,1,1,117,"resources","",0),0);
            includes(hints.resource(key,s),InteractionRules.label(key),"Your stock: 42");
            includes(hints.entity(node,s),"Remaining: 117","Your stock: 42");
            includes(hints.entity(node,snap("OTTOMAN",Map.of(key,52),3,0)),"Your stock: 52");
        }
    }
    @Test void allOfferedBuildingsReadOfficialStatsForBothFactions(){
        for(String faction:List.of("OTTOMAN","BYZANTINE"))for(var option:rules.buildings(faction)){
            var official=config.buildings.get(option.type());
            var s=snap(faction,rich,3,0,worker());
            String tip=hints.building(option,s,worker());
            includes(tip,"Max HP: "+official.hp,"Build time: "+official.buildTimeSeconds+" s",
                    "Cost: "+InteractionRules.costText(official.cost),"Footprint: "+official.footprintW+" × "+official.footprintH);
            assertFalse(tip.contains("Missing:"));
            assertEquals("",rules.constructionBlock(s,worker(),option));
        }
    }
    @Test void buildShowsEachExactShortageAndBusyWorkerReason(){
        var wall=rules.buildings("OTTOMAN").stream().filter(o->o.type().equals("wall")).findFirst().orElseThrow();
        var busy=entity("w",1,"worker","units",60,60,true,"MOVING",List.of());
        var s=snap("OTTOMAN",Map.of("wood",5,"stone",4),3,0,busy);
        includes(hints.building(wall,s,busy),"Wood: 5 in stock / 20 required","Stone: 4 in stock / 10 required",
                "Missing: Wood 15 · Stone 6","Worker must be idle");
        includes(hints.explain(rules.constructionBlock(s,busy,wall),s,wall.cost()),"Worker must be idle","Missing: Wood 15 · Stone 6");
    }
    @Test void constructionLimitAndPlacementUseTheSamePreflight(){
        var option=rules.buildings("OTTOMAN").stream().filter(o->o.type().equals("barracks")).findFirst().orElseThrow();
        var w=worker();
        List<LiveSnapshot.Entity> es=new ArrayList<>();es.add(w);
        for(int i=0;i<option.limit();i++)es.add(entity("b"+i,1,"barracks","buildings",800,800,true,"IDLE",List.of()));
        var s=snap("OTTOMAN",rich,3,0,es.toArray(LiveSnapshot.Entity[]::new));
        includes(hints.building(option,s,w),"Building limit: "+option.limit()+" / "+option.limit(),"Building limit reached");
        assertEquals(rules.constructionBlock(s,w,option),rules.placement(PreviewMap.load(),s,w,option,20,20).reason());
    }
    @Test void allTrainableUnitsUseOfficialStatsAndPopulationCap(){
        for(String faction:List.of("OTTOMAN","BYZANTINE")){
            for(String producer:config.buildings.keySet()){
                var b=building(producer);
                var s=snap(faction,rich,10,2,b);
                for(var option:rules.trainable(producer,faction)){
                    var u=config.units.get(option.type());
                    includes(hints.training(option,s,b),"Max HP: "+u.hp,"Training time: "+u.trainingTimeSeconds+" s",
                        "Cost: "+InteractionRules.costText(u.cost),"Population: 10 active + 2 reserved / "+config.maxPopulation,
                        "Unit requires: "+u.populationCost,"Queue: 0 / "+config.maxTrainingQueue);
                }
            }
        }
    }
    @Test void populationAndQueueAndResourceShortagesStayVisibleTogether(){
        var unit=rules.trainable("keep","OTTOMAN").getFirst();
        var q=Collections.nCopies(config.maxTrainingQueue,new LiveSnapshot.Training("worker",10,1));
        var keep=entity("b",1,"keep","buildings",2000,2000,true,"IDLE",q);
        var s=snap("OTTOMAN",Map.of("food",10),195,5,keep);
        String tip=hints.training(unit,s,keep);
        includes(tip,"Missing: Food 40","Population limit: need 1 more free","Queue full","Queue: 5 / 5");
        includes(hints.trainingReason(s,keep,unit),"Queue full","Population limit: need 1 more free","Missing: Food 40");
    }
    @Test void unfinishedAndEnemyBuildingsCannotBePresentedAsTrainable(){
        var u=rules.trainable("keep","OTTOMAN").getFirst();
        var half=entity("b",1,"keep","buildings",10,2000,false,"IDLE",List.of());
        var enemy=entity("e",2,"keep","buildings",2000,2000,true,"IDLE",List.of());
        var s=snap("OTTOMAN",rich,3,0,half,enemy);
        includes(hints.training(u,s,half),"Building under construction");
        includes(hints.training(u,s,enemy),"Not your building");
    }
    @Test void battlefieldUsesCurrentHpAndNeverOffersCommanderTraining(){
        var s=snap("OTTOMAN",rich,3,0);
        var unit=entity("u",2,"archer","units",17,90,true,"ATTACKING",List.of());
        includes(hints.entity(unit,s),"Archer · Player 2","HP: 17 / 90","Training time: "+config.units.get("archer").trainingTimeSeconds+" s","Population cost: 1");
        assertFalse(hints.entity(unit,s).contains("in stock"));
        includes(hints.entity(entity("c",1,"sultan","units",200,300,true,"IDLE",List.of()),s),"Initial commander · not trainable");
        includes(hints.entity(entity("b",1,"tower","buildings",43,700,false,"IDLE",List.of()),s),"HP: 43 / 700","Under construction");
    }
    @Test void missingSelectionAndSnapshotAreSafe(){
        assertEquals("",hints.entity(null,null));
        includes(hints.resource("wood",null),"Waiting for snapshot");
        includes(hints.building(null,null,null),"Select one Worker");
        includes(hints.training(null,null,null),"Select your production building");
    }
}
