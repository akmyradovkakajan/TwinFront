package com.twinfront.server.game;

import com.twinfront.shared.game.GridCell;
import com.twinfront.shared.model.GameConfig;
import com.twinfront.shared.model.BuildingConfig;
import com.twinfront.shared.model.MapConfig;
import com.twinfront.shared.model.ResourceType;
import java.util.*;

/** 固定世界网格；地形矩形采用后定义覆盖规则（例如桥梁覆盖水域）。 */
public final class WorldMap {
    public record Tile(String terrain, boolean walkable, boolean buildable) {}
    private final int width, height;
    private final Tile[][] tiles;
    private final GridCell[] coordinates;
    private record ResourceSpec(String type, int amount) {}
    private final Map<GridCell, ResourceSpec> resources = new HashMap<>();

    public WorldMap(MapConfig map) {
        if (map == null || map.width != 160 || map.height != 160)
            throw new IllegalArgumentException("Expected 160x160 map");
        width = map.width; height = map.height;
        tiles = new Tile[height][width];
        coordinates = new GridCell[width*height];
        for (int i=0;i<coordinates.length;i++) coordinates[i]=new GridCell(i%width,i/width);
        for (Tile[] row : tiles) Arrays.fill(row, new Tile("grass",true,true));
        if (map.terrain == null || map.resources == null)
            throw new IllegalArgumentException("Missing terrain or resources");
        for (var a : map.terrain) {
            if (a == null || a.type == null || a.type.isBlank() || a.w <= 0 || a.h <= 0
                    || a.x < 0 || a.y < 0 || a.x > width-a.w || a.y > height-a.h)
                throw new IllegalArgumentException("Invalid terrain rectangle");
            String type = a.type.toLowerCase(Locale.ROOT);
            // 水域、河流和岩石不能因错误配置而变成可通行/可建造地形。
            if (Set.of("water","river","rock").contains(type) && (a.walkable || a.buildable))
                throw new IllegalArgumentException("Blocked terrain cannot be walkable or buildable");
            Tile tile = new Tile(type,a.walkable,a.buildable);
            for (int y=a.y;y<a.y+a.h;y++) for(int x=a.x;x<a.x+a.w;x++) tiles[y][x]=tile;
        }
        for (var r : map.resources) {
            if (r == null || r.type == null || r.amount <= 0)
                throw new IllegalArgumentException("Invalid resource stock or type");
            ResourceType.valueOf(r.type.toUpperCase(Locale.ROOT));
            GridCell p = new GridCell(r.x,r.y);
            if (!contains(p) || resources.putIfAbsent(p,new ResourceSpec(r.type,r.amount)) != null)
                throw new IllegalArgumentException("Invalid or overlapping resource node: "+p);
            Tile t = tiles[p.y()][p.x()];
            // 节点耗尽后仍保留地块用途；采集库存由每局 GameEngine 独立维护。
            tiles[p.y()][p.x()] = new Tile(t.terrain(),false,false);
        }
    }

    GridCell coordinate(int index) { return coordinates[index]; }
    public int width() { return width; }
    public int height() { return height; }
    public boolean contains(GridCell p) { return p!=null && p.x()>=0 && p.y()>=0 && p.x()<width && p.y()<height; }
    public Tile tile(GridCell p) {
        if (!contains(p)) throw new IllegalArgumentException("Out of bounds");
        return tiles[p.y()][p.x()];
    }
    public boolean walkable(GridCell p) { return contains(p) && tiles[p.y()][p.x()].walkable(); }
    public boolean buildable(GridCell p) { return contains(p) && tiles[p.y()][p.x()].buildable(); }

    private GridCell mirror(GridCell p) { return new GridCell(width-1-p.x(),height-1-p.y()); }

    /**
     * 正式开局前验证地图公平性；使用成员4已有 MapConfig/GameConfig，不另建公共协议。
     * 测试可使用普通构造器构造非对称的局部场景，正式比赛必须调用此方法。
     */
    void validateCompetitive(MapConfig map, GameConfig config) {
        if (map.id==null || map.id.isBlank() || map.version==null || map.version.isBlank()
                || !"top-left".equals(map.coordinateRule) || !"180".equals(map.symmetry) || map.tileSize!=64 || map.tileHeight!=32)
            throw new IllegalArgumentException("Invalid V1.4 map metadata");
        if (map.spawnPoints==null || map.spawnPoints.size()!=2
                || map.initialBuildings==null || map.initialBuildings.size()!=2
                || map.initialUnits==null || map.initialUnits.size()!=4 || map.initialCommanders==null || map.initialCommanders.size()!=2)
            throw new IllegalArgumentException("Expected two starting sides");
        GridCell[] spawn = new GridCell[3], keep = new GridCell[3];
        for (var s:map.spawnPoints) {
            if (s==null || s.slot<1 || s.slot>2 || spawn[s.slot]!=null)
                throw new IllegalArgumentException("Invalid or duplicate spawn slot");
            GridCell p=new GridCell(s.x,s.y);
            if (!walkable(p)) throw new IllegalArgumentException("Invalid spawn cell");
            spawn[s.slot]=p;
        }
        var keepCfg=config.buildings.get("keep");
        if (keepCfg==null || keepCfg.footprintW!=3 || keepCfg.footprintH!=3)
            throw new IllegalArgumentException("Invalid Keep footprint");
        Set<GridCell> occupied=new HashSet<>();
        for (var b:map.initialBuildings) {
            if (b==null || !"keep".equals(b.type) || b.ownerSlot<1 || b.ownerSlot>2 || keep[b.ownerSlot]!=null)
                throw new IllegalArgumentException("Expected one Keep per slot");
            keep[b.ownerSlot]=new GridCell(b.x,b.y);
            for(int dy=0;dy<keepCfg.footprintH;dy++) for(int dx=0;dx<keepCfg.footprintW;dx++) {
                GridCell p=new GridCell(b.x+dx,b.y+dy);
                if(!buildable(p)||!occupied.add(p)) throw new IllegalArgumentException("Invalid initial Keep footprint");
            }
        }
        if (!keep[2].equals(new GridCell(width-keep[1].x()-keepCfg.footprintW,height-keep[1].y()-keepCfg.footprintH)))
            throw new IllegalArgumentException("Asymmetric Keep anchors");
        if(!spawn[1].equals(keep[1])||!spawn[2].equals(keep[2]))throw new IllegalArgumentException("Spawn must equal Keep anchor");
        Set<GridCell> unitCells=new HashSet<>();
        Map<Integer,Map<GridCell,String>> units=Map.of(1,new HashMap<>(),2,new HashMap<>());
        for(var u:map.initialUnits) {
            if(u==null || u.ownerSlot<1 || u.ownerSlot>2 || !"worker".equals(u.type))
                throw new IllegalArgumentException("Invalid initial unit");
            GridCell p=new GridCell(u.x,u.y);
            if(!walkable(p)||occupied.contains(p)||resources.containsKey(p)||!unitCells.add(p))
                throw new IllegalArgumentException("Invalid initial unit position");
            units.get(u.ownerSlot).put(p,u.type);
        }
        for(var c:map.initialCommanders){
            if(c==null||c.ownerSlot<1||c.ownerSlot>2)throw new IllegalArgumentException("Invalid commander slot");
            GridCell p=new GridCell(c.x,c.y);
            if(!walkable(p)||occupied.contains(p)||!unitCells.add(p))throw new IllegalArgumentException("Invalid commander position");
            units.get(c.ownerSlot).put(p,"commander");
        }
        for(int slot=1;slot<=2;slot++) {
            var own=units.get(slot);
            if(own.size()!=3 || own.values().stream().filter("worker"::equals).count()!=2)
                throw new IllegalArgumentException("Expected two Workers and one Commander per slot");
            for(var u:own.entrySet()) if(!u.getValue().equals(units.get(3-slot).get(mirror(u.getKey()))))
                throw new IllegalArgumentException("Asymmetric initial units");
        }
        for(GridCell p:coordinates) if(!tile(p).equals(tile(mirror(p))))
            throw new IllegalArgumentException("Asymmetric terrain: "+p);
        Set<ResourceType> kinds=EnumSet.noneOf(ResourceType.class);
        for(var entry:resources.entrySet()) {
            var r=entry.getValue(); var opposite=resources.get(mirror(entry.getKey()));
            kinds.add(ResourceType.valueOf(r.type.toUpperCase(Locale.ROOT)));
            if(opposite==null || !r.type.equalsIgnoreCase(opposite.type) || r.amount!=opposite.amount)
                throw new IllegalArgumentException("Asymmetric resource node: "+entry.getKey());
        }
        if(kinds.size()!=ResourceType.values().length) throw new IllegalArgumentException("Missing resource type");

        // 采用两次多源广度优先搜索：从各 Keep 合法相邻格出发，排除初始建筑占地。
        // 无需为每个节点重复寻路；比较镜像节点的最短可采集距离。
        int[] left=distances(perimeter(keep[1],keepCfg),occupied), right=distances(perimeter(keep[2],keepCfg),occupied);
        if(perimeter(keep[2],keepCfg).stream().noneMatch(p->distanceAt(left,p)>=0))
            throw new IllegalArgumentException("No route between starting bases");
        for(int slot=1;slot<=2;slot++) for(GridCell p:units.get(slot).keySet())
            if(distanceAt(slot==1?left:right,p)<0) throw new IllegalArgumentException("Initial unit isolated from base");
        // 同时从真实 Worker 出生格搜索，避免仅靠不可到达的 Keep 周边格误判可达。
        int[][] workers=new int[3][];
        for(int slot=1;slot<=2;slot++){
            Set<GridCell> starts=new HashSet<>();
            units.get(slot).forEach((p,type)->{if("worker".equals(type))starts.add(p);});
            workers[slot]=distances(starts,occupied);
        }
        if(units.get(2).entrySet().stream().filter(e->"worker".equals(e.getValue()))
                .noneMatch(e->distanceAt(workers[1],e.getKey())>=0))
            throw new IllegalArgumentException("No route between starting Workers");
        for(GridCell p:resources.keySet()) {
            int a=gatherDistance(left,p), b=gatherDistance(right,mirror(p));
            if(a<0 || b<0 || a!=b || gatherDistance(right,p)<0
                    || gatherDistance(workers[1],p)<0 || gatherDistance(workers[2],p)<0)
                throw new IllegalArgumentException("Resource unreachable or unfair: "+p);
        }
    }

    private Set<GridCell> perimeter(GridCell anchor, BuildingConfig cfg) {
        Set<GridCell> result=new HashSet<>();
        for(int x=0;x<cfg.footprintW;x++){
            result.add(new GridCell(anchor.x()+x,anchor.y()-1));
            result.add(new GridCell(anchor.x()+x,anchor.y()+cfg.footprintH));
        }
        for(int y=0;y<cfg.footprintH;y++){
            result.add(new GridCell(anchor.x()-1,anchor.y()+y));
            result.add(new GridCell(anchor.x()+cfg.footprintW,anchor.y()+y));
        }
        return result;
    }
    private int[] distances(Set<GridCell> starts, Set<GridCell> occupied) {
        int[] distance=new int[coordinates.length]; Arrays.fill(distance,-1);
        ArrayDeque<GridCell> queue=new ArrayDeque<>();
        for(GridCell p:starts) if(walkable(p)&&!occupied.contains(p)){
            distance[p.y()*width+p.x()]=0; queue.add(p);
        }
        while(!queue.isEmpty()){
            GridCell p=queue.remove();
            int next=distance[p.y()*width+p.x()]+1;
            for(GridCell n:Pathfinder.neighbors(p)) if(walkable(n)&&!occupied.contains(n)&&distance[n.y()*width+n.x()]<0){
                distance[n.y()*width+n.x()]=next;queue.add(n);
            }
        }
        return distance;
    }
    private int distanceAt(int[] d,GridCell p){return contains(p)?d[p.y()*width+p.x()]:-1;}
    private int gatherDistance(int[] d,GridCell node) {
        return Pathfinder.neighbors(node).stream().mapToInt(p->distanceAt(d,p)).filter(x->x>=0).min().orElse(-1);
    }
}
