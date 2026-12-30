package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static com.twinfront.server.game.Task56Support.*;
import static com.twinfront.shared.game.CommandResult.Code.*;
import static org.junit.jupiter.api.Assertions.*;

/** 第8项：驻守双向关系、合法性、手动出堡及6格自动迎敌。 */
class Task08GarrisonTest {
    static long commander(GameEngine g,String owner){return units(g,owner).stream().filter(u->u.type()==UnitType.SULTAN||u.type()==UnitType.EMPEROR).findFirst().orElseThrow().unitId();}
    static long keep(GameEngine g,String owner){return g.snapshot().buildings().stream().filter(b->b.ownerPlayerId().equals(owner)&&b.type()==BuildingType.KEEP).findFirst().orElseThrow().buildingId();}
    static void enter(GameEngine g,String owner){
        long u=commander(g,owner);ok(g.execute(owner,GameCommand.enterKeep(u,keep(g,owner))));
        for(int i=0;i<3000&&unit(g,u).state()!=UnitState.GARRISONED;i++)g.advanceTick();
        assertEquals(UnitState.GARRISONED,unit(g,u).state());
    }
    static GameEngine localEnemy(int x,int y)throws Exception{
        var m=map();var c=config();
        m.initialCommanders.get(1).x=x;m.initialCommanders.get(1).y=y;
        return game(c,m);
    }
    @Test void entrySnapshotAndPopulation()throws Exception{
        var g=game();long u=commander(g,A), k=keep(g,A);var before=g.snapshot().players().getFirst();
        enter(g,A);var c=unit(g,u);assertNull(c.position());assertNull(c.targetId());assertNull(c.destination());
        assertEquals(k,c.garrisonedInBuildingId());assertEquals(u,building(g,k).garrisonedCommanderId());
        assertEquals(before,g.snapshot().players().getFirst());
    }
    @Test void manualExitEventExactlyOnce()throws Exception{
        var g=game();enter(g,A);long u=commander(g,A),k=keep(g,A);
        ok(g.execute(A,GameCommand.exitKeep(u,k)));var e=ticks(g,1).stream().filter(v->v.type()==GameEvent.Type.COMMANDER_EXITED).toList();
        assertEquals(1,e.size());assertEquals(GameEvent.ExitReason.MANUAL,e.getFirst().data().reason());
        assertNull(e.getFirst().data().targetId());assertEquals(k,e.getFirst().data().keepId());assertEquals(u,e.getFirst().data().commanderId());
        assertEquals(g.snapshot().tick(),e.getFirst().tick());assertNull(building(g,k).garrisonedCommanderId());assertNull(unit(g,u).garrisonedInBuildingId());
        assertEquals(UnitState.IDLE,unit(g,u).state());assertNotNull(unit(g,u).position());
        assertEquals(INVALID_GARRISON,g.execute(A,GameCommand.exitKeep(u,k)).code());assertTrue(ticks(g,10).isEmpty());
    }
    @Test void ownershipAndWorkerRejected()throws Exception{
        var g=game();long u=commander(g,A),k=keep(g,A);
        reject(g,B,GameCommand.enterKeep(u,k),NOT_OWNER);reject(g,A,GameCommand.enterKeep(u,keep(g,B)),NOT_OWNER);
        reject(g,A,GameCommand.enterKeep(worker(g),k),INVALID_GARRISON);
        reject(g,A,GameCommand.enterKeep(u,Long.MAX_VALUE),INVALID_GARRISON);
        reject(g,A,GameCommand.exitKeep(u,k),INVALID_GARRISON);
    }
    @Test void ordinaryCommandsAndGroupRejectedWhileHidden()throws Exception{
        var g=game();enter(g,A);long u=commander(g,A),k=keep(g,A),enemy=commander(g,B);
        reject(g,A,GameCommand.move(u,p(16,10)),INVALID_GARRISON);reject(g,A,GameCommand.stop(u),INVALID_GARRISON);
        reject(g,A,GameCommand.attack(u,enemy),INVALID_GARRISON);reject(g,A,GameCommand.enterKeep(u,k),INVALID_GARRISON);
        reject(g,B,GameCommand.attack(enemy,u),BAD_REQUEST);
        assertEquals(INVALID_GARRISON,g.moveGroup(A,List.of(u),p(16,10)).get(u).code());
        assertEquals(UnitState.GARRISONED,unit(g,u).state());
    }
    @Test void approachingKeepAndCancellation()throws Exception{
        var g=game();long u=commander(g,A),k=keep(g,A);
        ok(g.execute(A,GameCommand.move(u,p(16,10))));idle(g,u);
        ok(g.execute(A,GameCommand.enterKeep(u,k)));assertEquals(UnitState.MOVING,unit(g,u).state());
        ok(g.execute(A,GameCommand.stop(u)));ticks(g,120);assertEquals(UnitState.IDLE,unit(g,u).state());
        enter(g,A);
    }
    @Test void sameFactionOwnership()throws Exception{
        var g=game();enter(g,A);enter(g,B);
        assertEquals(keep(g,A),unit(g,commander(g,A)).garrisonedInBuildingId());
        assertEquals(keep(g,B),unit(g,commander(g,B)).garrisonedInBuildingId());
        reject(g,A,GameCommand.exitKeep(commander(g,B),keep(g,B)),NOT_OWNER);
    }
    @Test void rangeSevenDoesNotExitThenSixDoes()throws Exception{
        var g=localEnemy(16,8);long u=commander(g,A),enemy=commander(g,B),k=keep(g,A);
        enter(g,A);assertTrue(ticks(g,20).isEmpty());assertEquals(UnitState.GARRISONED,unit(g,u).state());
        ok(g.execute(B,GameCommand.move(enemy,p(15,8))));
        var e=ticks(g,30).stream().filter(v->v.type()==GameEvent.Type.COMMANDER_EXITED).toList();
        assertEquals(1,e.size());assertEquals(GameEvent.ExitReason.AUTO_DEFEND,e.getFirst().data().reason());
        assertEquals(enemy,e.getFirst().data().targetId());assertEquals(k,e.getFirst().data().keepId());
        assertEquals(UnitState.ATTACKING,unit(g,u).state());assertEquals(enemy,unit(g,u).targetId());
        assertNull(building(g,k).garrisonedCommanderId());
    }
    @Test void nearestTargetTieUsesStableId()throws Exception{
        var m=map();m.initialUnits.get(2).x=14;m.initialUnits.get(2).y=8;
        m.initialUnits.get(3).x=8;m.initialUnits.get(3).y=14;
        var g=game(config(),m);var enemies=workers(g,B);long c=commander(g,A);
        ok(g.execute(A,GameCommand.enterKeep(c,keep(g,A))));
        var ev=ticks(g,1).stream().filter(v->v.type()==GameEvent.Type.COMMANDER_EXITED).findFirst().orElseThrow();
        assertEquals(enemies.stream().mapToLong(Unit::unitId).min().orElseThrow(),ev.data().targetId());
    }
    @Test void keepDestructionKillsGarrisonWithoutHiddenTargeting()throws Exception{
        var m=map();m.initialCommanders.get(1).x=16;m.initialCommanders.get(1).y=8;
        var c=config();c.units.get("sultan").attackRange=8;c.units.get("sultan").attack=3000;
        var g=game(c,m);enter(g,A);long hidden=commander(g,A),k=keep(g,A);
        ok(g.execute(B,GameCommand.attack(commander(g,B),k)));var events=ticks(g,1);
        assertTrue(g.snapshot().units().stream().noneMatch(u->u.unitId()==hidden));
        assertTrue(events.stream().anyMatch(e->e.type()==GameEvent.Type.UNIT_DIED&&e.entityId()==hidden));
        assertTrue(events.stream().anyMatch(e->e.type()==GameEvent.Type.BUILDING_DESTROYED&&e.entityId()==k));
        assertEquals(EndReason.KEEP_DESTROYED,g.snapshot().outcome().resultReason());
    }
    @Test void blockedExitRetriesWithoutPrematureEvent()throws Exception{
        var m=map();
        m.initialUnits.get(0).x=8;m.initialUnits.get(0).y=5;
        m.initialUnits.get(1).x=5;m.initialUnits.get(1).y=8;
        m.initialCommanders.get(1).x=16;m.initialCommanders.get(1).y=8;
        // 只保留北侧 (8,6) 一个出口，然后用己方 Worker 动态封堵。
        for(int x=6;x<=10;x++)for(int y=6;y<=10;y++){
            if((x==6||x==10||y==6||y==10)&&!(x==8&&y==6)){
                var a=new MapConfig.TerrainArea();a.type="rock";a.x=x;a.y=y;a.w=a.h=1;
                a.walkable=a.buildable=false;m.terrain.add(a);
            }
        }
        var g=game(config(),m);enter(g,A);long u=commander(g,A),k=keep(g,A),w=worker(g);
        ok(g.execute(A,GameCommand.move(w,p(8,6))));idle(g,w);
        reject(g,A,GameCommand.exitKeep(u,k),NO_PATH);
        long enemy=commander(g,B);ok(g.execute(B,GameCommand.move(enemy,p(15,8))));idle(g,enemy);
        assertTrue(ticks(g,20).isEmpty());assertEquals(UnitState.GARRISONED,unit(g,u).state());
        ok(g.execute(A,GameCommand.move(w,p(8,5))));
        var events=ticks(g,30);
        assertEquals(1,events.stream().filter(e->e.type()==GameEvent.Type.COMMANDER_EXITED).count());
        assertEquals(enemy,unit(g,u).targetId());assertNull(building(g,k).garrisonedCommanderId());
    }
    @Test void officialMapAndFactionCommander()throws Exception{
        var g=GameEngine.createDefault("official",new GameEngine.PlayerSpec(A,1,FactionType.OTTOMAN),new GameEngine.PlayerSpec(B,2,FactionType.BYZANTINE));
        enter(g,A);enter(g,B);assertEquals(UnitType.EMPEROR,unit(g,commander(g,B)).type());
        assertEquals("2.2",g.snapshot().mapVersion());
    }
}
