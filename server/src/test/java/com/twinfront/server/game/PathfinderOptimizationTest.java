package com.twinfront.server.game;

import com.twinfront.shared.game.GridCell;
import com.twinfront.shared.model.MapConfig;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class PathfinderOptimizationTest {
    private static WorldMap openMap(){
        var m=new MapConfig();m.width=160;m.height=160;m.terrain=List.of();m.resources=List.of();
        return new WorldMap(m);
    }
    private static GridCell p(int x,int y){return new GridCell(x,y);}

    @Test void disconnectedPreferredGoalFallsBackToNearestReachableWithOriginalTieBreak(){
        WorldMap m=openMap();
        GridCell start=p(10,10),target=p(12,12),first=p(11,10),second=p(10,11);
        Set<GridCell> free=Set.of(start,target,first,second);
        assertNull(Pathfinder.to(m,start,target,free::contains));
        assertEquals(List.of(first),Pathfinder.closest(m,start,target,free::contains,x->true,3));
        assertEquals(List.of(second),Pathfinder.closest(m,start,target,free::contains,x->!x.equals(first),3));
        assertNull(Pathfinder.closest(m,start,target,free::contains,x->true,2));
    }

    @Test void boundedReverseCheckNeverRejectsLargeConnectedComponent(){
        var m=openMap();var a=p(2,2);var b=p(140,140);
        var route=Pathfinder.to(m,a,b,x->true);
        assertNotNull(route);
        assertEquals(138,route.size());
        assertEquals(b,route.getLast());
    }

    @Test void startingCellCanBeBlockedAndDiagonalStillRequiresBothSides(){
        var m=openMap();var a=p(10,10);var b=p(11,11);
        assertEquals(List.of(b),Pathfinder.to(m,a,b,x->!x.equals(a)));
        assertEquals(List.of(p(10,11),b),Pathfinder.to(m,a,b,x->!x.equals(a)&&!x.equals(p(11,10))));
    }

    @Test void occupancyCacheIsDiscardedBetweenSearches(){
        var m=openMap();var a=p(10,10);var b=p(12,10);
        var free=new java.util.HashSet<GridCell>();
        free.add(a);free.add(b);
        assertNull(Pathfinder.to(m,a,b,free::contains));
        free.add(p(11,10));
        assertEquals(List.of(p(11,10),b),Pathfinder.to(m,a,b,free::contains));
        free.remove(p(11,10));
        assertNull(Pathfinder.to(m,a,b,free::contains));
    }
}
