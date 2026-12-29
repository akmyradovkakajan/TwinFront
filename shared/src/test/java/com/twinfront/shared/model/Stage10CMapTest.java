package com.twinfront.shared.model;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class Stage10CMapTest {
    @Test void defaultMapValidatedWithOriginalBalance() throws Exception {
        var map = TestSupport.map();
        var config = TestSupport.cfg();
        ConfigLoader.validateAll(config, map);
        ConfigLoader.verifyMapDigest("maps/default.json", "maps/default.sha256");
        assertEquals("2.2", map.version);
        assertEquals(160, map.width); assertEquals(160, map.height);
        assertEquals(200, config.maxPopulation);
        assertEquals(30, config.maxMatchMinutes);
        assertEquals(Map.of("wood",300,"stone",200,"food",300,"gold",200,"iron",200), config.startingResources);
        assertEquals(2,map.initialBuildings.size()); assertEquals(4,map.initialUnits.size());
        assertEquals(2,map.initialCommanders.size());
    }
    @Test void all120NodesUniqueMirroredAndStockBalanced() throws Exception {
        var map = TestSupport.map();
        var nodes = new HashMap<String,MapConfig.ResourceNode>();
        assertEquals(120,map.resources.size());
        for (var n:map.resources) {
            assertNull(nodes.put(n.x+","+n.y,n));
            assertEquals(Set.of("wood","stone","food","gold","iron").contains(n.type),true);
            assertEquals(Set.of("wood","food").contains(n.type)?600:400,n.amount);
        }
        for (var n:map.resources) {
            var mirror=nodes.get((159-n.x)+","+(159-n.y));
            assertNotNull(mirror); assertEquals(n.type,mirror.type); assertEquals(n.amount,mirror.amount);
        }
        for(var t:List.of("wood","stone","food","gold","iron")) {
            assertEquals(24,map.resources.stream().filter(n->n.type.equals(t)).count());
            assertEquals(12,map.resources.stream().filter(n->n.type.equals(t)&&n.y<80).count());
        }
    }
    @Test void riverHasThreeOpenCrossingsAndEachSideCanReachEveryNode() throws Exception {
        var map=TestSupport.map();
        boolean[][] open=new boolean[160][160];
        String[][] type=new String[160][160];
        for(var a:map.terrain) for(int x=a.x;x<a.x+a.w;x++) for(int y=a.y;y<a.y+a.h;y++) {
            open[x][y]=a.walkable; type[x][y]=a.type;
        }
        int crossings=0;
        for(int x=0;x<160;x++) if("bridge".equals(type[x][80]) && (x==0 || !"bridge".equals(type[x-1][80]))) crossings++;
        assertEquals(3,crossings);
        for(var r:map.resources) open[r.x][r.y]=false;
        var config=TestSupport.cfg();
        for(var b:map.initialBuildings) {
            var d=config.buildings.get(b.type);
            for(int x=b.x;x<b.x+d.footprintW;x++)for(int y=b.y;y<b.y+d.footprintH;y++)open[x][y]=false;
        }
        int[][] steps={{1,0},{-1,0},{0,1},{0,-1}};
        for(var start:map.initialUnits) {
            boolean[][] seen=new boolean[160][160];
            var queue=new ArrayDeque<int[]>();
            queue.add(new int[]{start.x,start.y});seen[start.x][start.y]=true;
            while(!queue.isEmpty()) {
                var p=queue.remove();
                for(var d:steps) {
                    int x=p[0]+d[0],y=p[1]+d[1];
                    if(x>=0&&y>=0&&x<160&&y<160&&open[x][y]&&!seen[x][y]) {seen[x][y]=true;queue.add(new int[]{x,y});}
                }
            }
            for(var r:map.resources) {
                boolean reachable=false;
                for(var d:steps) {
                    int x=r.x+d[0],y=r.y+d[1];
                    if(x>=0&&y>=0&&x<160&&y<160&&seen[x][y])reachable=true;
                }
                assertTrue(reachable,"Unreachable node "+r.x+","+r.y+" from "+start.x+","+start.y);
            }
        }
    }
}
