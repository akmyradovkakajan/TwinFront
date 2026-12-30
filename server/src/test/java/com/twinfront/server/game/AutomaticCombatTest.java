package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.UnitState;
import com.twinfront.shared.model.*;
import org.junit.jupiter.api.Test;
import static com.twinfront.server.game.Task56Support.*;
import static org.junit.jupiter.api.Assertions.*;

class AutomaticCombatTest {
    private static long commander(GameEngine g,String owner){return units(g,owner).stream().filter(u->u.type()==UnitType.SULTAN||u.type()==UnitType.EMPEROR).findFirst().orElseThrow().unitId();}
    private static GameEngine nearby(int x,int y) throws Exception{
        var m=map();m.initialCommanders.get(0).x=12;m.initialCommanders.get(0).y=8;
        m.initialCommanders.get(1).x=x;m.initialCommanders.get(1).y=y;
        return game(config(),m,FactionType.OTTOMAN,FactionType.BYZANTINE);
    }
    @Test void adjacentCommandersAutomaticallyExchangeDamage()throws Exception{
        var g=nearby(13,8);long a=commander(g,A),b=commander(g,B);
        int ah=unit(g,a).hp(),bh=unit(g,b).hp();
        ticks(g,1);
        assertEquals(UnitState.ATTACKING,unit(g,a).state());assertEquals(UnitState.ATTACKING,unit(g,b).state());
        assertEquals(b,unit(g,a).targetId());assertEquals(a,unit(g,b).targetId());
        assertEquals(ah-30,unit(g,a).hp());assertEquals(bh-30,unit(g,b).hp());
        ticks(g,10);assertEquals(ah-30,unit(g,a).hp());assertEquals(bh-30,unit(g,b).hp());
    }
    @Test void nearbyEnemyIsApproachedAndIdleDefenderReturnsFire()throws Exception{
        var g=nearby(16,8);long a=commander(g,A),b=commander(g,B);
        int ah=unit(g,a).hp(),bh=unit(g,b).hp();
        ticks(g,1);assertEquals(UnitState.ATTACKING,unit(g,a).state());
        for(int i=0;i<100&&unit(g,a).hp()==ah&&unit(g,b).hp()==bh;i++)g.advanceTick();
        ticks(g,2);
        assertTrue(unit(g,a).hp()<ah);assertTrue(unit(g,b).hp()<bh);
    }
    @Test void stopAndExplicitMoveHavePriorityAndWorkersRemainPassive()throws Exception{
        var g=nearby(13,8);long a=commander(g,A),b=commander(g,B);
        ok(g.execute(A,GameCommand.stop(a)));ok(g.execute(B,GameCommand.stop(b)));ticks(g,5);
        assertEquals(UnitState.IDLE,unit(g,a).state());assertEquals(UnitState.IDLE,unit(g,b).state());
        ok(g.execute(A,GameCommand.move(a,p(12,7))));ticks(g,1);assertEquals(UnitState.MOVING,unit(g,a).state());
        assertEquals(UnitState.IDLE,unit(g,worker(g)).state());
        ticks(g,40);assertEquals(b,unit(g,a).targetId());
        assertEquals(UnitState.IDLE,unit(g,b).state());assertEquals(UnitState.IDLE,unit(g,worker(g)).state());
    }
    @Test void distantAttackerTriggersRetaliationEvenOutsideNoticeRadius()throws Exception{
        var m=map();m.initialCommanders.get(0).x=12;m.initialCommanders.get(0).y=8;
        m.initialCommanders.get(1).x=19;m.initialCommanders.get(1).y=8;
        var cfg=config();cfg.units.get("emperor").attackRange=8;
        var g=game(cfg,m,FactionType.OTTOMAN,FactionType.BYZANTINE);
        long a=commander(g,A),b=commander(g,B);
        ok(g.execute(B,GameCommand.attack(b,a)));ticks(g,1);
        assertEquals(a,unit(g,b).targetId());assertEquals(b,unit(g,a).targetId());
        assertEquals(UnitState.ATTACKING,unit(g,a).state());
    }
    @Test void autoPursuitDoesNotTraverseSealedBarrier()throws Exception{
        var m=map();m.initialCommanders.get(0).x=12;m.initialCommanders.get(0).y=8;
        m.initialCommanders.get(1).x=14;m.initialCommanders.get(1).y=8;
        // Isolate the enemy with a one-cell impassable ring.
        for(int x=13;x<=15;x++)for(int y=7;y<=9;y++)if(x!=14||y!=8){
            var t=new MapConfig.TerrainArea();t.type="rock";t.x=x;t.y=y;t.w=t.h=1;t.walkable=false;t.buildable=false;m.terrain.add(t);
        }
        var g=game(config(),m,FactionType.OTTOMAN,FactionType.BYZANTINE);long a=commander(g,A),b=commander(g,B);
        int ah=unit(g,a).hp(),bh=unit(g,b).hp();ticks(g,30);
        assertEquals(UnitState.IDLE,unit(g,a).state());assertEquals(UnitState.IDLE,unit(g,b).state());
        assertEquals(ah,unit(g,a).hp());assertEquals(bh,unit(g,b).hp());
    }
}
