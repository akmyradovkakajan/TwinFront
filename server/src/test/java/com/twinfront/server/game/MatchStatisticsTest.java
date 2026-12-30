package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.twinfront.server.game.Task56Support.*;

class MatchStatisticsTest {
    private PlayerStatistics stats(GameEngine g,String id){
        return g.snapshot().outcome().statistics().stream().filter(p->p.playerId().equals(id)).findFirst().orElseThrow();
    }
    private void end(GameEngine g){ok(g.execute(B,GameCommand.surrender()));g.advanceTick();}
    @Test void initialEntitiesAreNotNewProductionAndFinalStatsFreeze()throws Exception{
        var g=game();end(g);var a=stats(g,A);var b=stats(g,B);
        for(var p:new PlayerStatistics[]{a,b}){
            assertEquals(0,p.unitsTrained());assertEquals(0,p.buildingsCompleted());
            assertEquals(0,p.unitsLost());assertEquals(0,p.buildingsLost());assertEquals(0,p.damageDealt());
            assertEquals(3,p.unitsRemaining());assertEquals(1,p.buildingsRemaining());assertEquals(3,p.peakPopulation());
            assertEquals(3,p.finalPopulation());assertTrue(p.gathered().values().stream().allMatch(x->x==0));
            assertEquals(balance(g,p.playerId()),p.finalResources());
        }
        var frozen=g.snapshot().outcome();
        ticks(g,20);assertEquals(frozen,g.snapshot().outcome());
        assertThrows(UnsupportedOperationException.class,()->a.gathered().put(ResourceType.WOOD,1L));
    }
    @Test void partialResourceDepletionCountsActualCollectedAmountAndStock()throws Exception{
        var m=map();m.resources.getFirst().amount=13;
        m.initialUnits.getFirst().x=12;m.initialUnits.getFirst().y=7;
        var g=game(config(),m);var node=g.snapshot().resourceNodes().getFirst();
        ok(g.execute(A,GameCommand.gather(worker(g),node.nodeId())));ticks(g,200);
        end(g);assertEquals(13L,stats(g,A).gathered().get(ResourceType.WOOD));
        assertEquals(0L,stats(g,B).gathered().get(ResourceType.WOOD));
        assertEquals(313,stats(g,A).finalResources().get(ResourceType.WOOD));
    }
    @Test void completedConstructionAndTrainingCountOnlySuccessfulCompletion()throws Exception{
        var g=game();long w=worker(g);
        long id=build(g,w,BuildingType.BARRACKS,p(11,8));
        idle(g,w);assertTrue(building(g,id).complete());
        long keep=g.snapshot().buildings().stream().filter(b->b.ownerPlayerId().equals(A)&&b.type()==BuildingType.KEEP).findFirst().orElseThrow().buildingId();
        ok(g.execute(A,GameCommand.train(keep,UnitType.WORKER)));ticks(g,120);
        ok(g.execute(A,GameCommand.train(keep,UnitType.WORKER))); // still queued at game over
        end(g);var a=stats(g,A);assertEquals(1,a.buildingsCompleted());assertEquals(2,a.buildingsRemaining());
        assertEquals(1,a.unitsTrained());assertEquals(4,a.unitsRemaining());
        assertEquals(4,a.peakPopulation());assertEquals(4,a.finalPopulation());
    }
    @Test void simultaneousLethalHitsCountActualDamageNotOverkillAndBothLosses()throws Exception{
        var m=map();m.initialCommanders.get(0).x=12;m.initialCommanders.get(0).y=8;
        m.initialCommanders.get(1).x=13;m.initialCommanders.get(1).y=8;
        var c=config();c.units.get("sultan").attack=400;c.units.get("emperor").attack=400;
        var g=game(c,m,FactionType.OTTOMAN,FactionType.BYZANTINE);
        g.advanceTick();end(g);
        for(var p:g.snapshot().outcome().statistics()){
            assertEquals(300,p.damageDealt());assertEquals(1,p.unitsLost());assertEquals(2,p.unitsRemaining());
            assertEquals(3,p.peakPopulation());assertEquals(2,p.finalPopulation());
        }
    }
    @Test void garrisonCasualtyAndDestroyedKeepAreCountedOnce()throws Exception{
        var m=map();m.initialCommanders.get(1).x=16;m.initialCommanders.get(1).y=8;
        var c=config();c.units.get("sultan").attackRange=8;c.units.get("sultan").attack=3000;
        var g=game(c,m);Task08GarrisonTest.enter(g,A);
        long keep=Task08GarrisonTest.keep(g,A);
        int hp=building(g,keep).hp();
        ok(g.execute(B,GameCommand.attack(Task08GarrisonTest.commander(g,B),keep)));g.advanceTick();
        assertEquals(EndReason.KEEP_DESTROYED,g.snapshot().outcome().resultReason());
        var a=stats(g,A);var b=stats(g,B);
        assertEquals(1,a.unitsLost());assertEquals(2,a.unitsRemaining());assertEquals(1,a.buildingsLost());
        assertEquals(0,a.buildingsRemaining());assertEquals(hp,b.damageDealt());
    }
    @Test void unfinishedSiteIsNotCompletedConstruction()throws Exception{
        var g=game();build(g,worker(g),BuildingType.BARRACKS,p(11,8));end(g);
        assertEquals(0,stats(g,A).buildingsCompleted());assertEquals(2,stats(g,A).buildingsRemaining());
    }
    @Test void drawStillContainsBothPlayersStatistics()throws Exception{
        var g=game();ok(g.execute(A,GameCommand.surrender()));ok(g.disconnectTimeout(B));g.advanceTick();
        assertTrue(g.snapshot().outcome().draw());assertEquals(2,g.snapshot().outcome().statistics().size());
    }
}
