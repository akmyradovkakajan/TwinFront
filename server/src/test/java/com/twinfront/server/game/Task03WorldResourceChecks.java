package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import java.util.*;
import static com.twinfront.shared.game.CommandResult.Code.*;

/** 第3项：地图与资源独立验收。与 JUnit 包装用例共享完全相同的检查方法。 */
public final class Task03WorldResourceChecks {
    private static final String A="a",B="b";
    private static final String HASH="a".repeat(64);
    private static final GameEngine.PlayerSpec P1=new GameEngine.PlayerSpec(A,1,FactionType.OTTOMAN);
    private static final GameEngine.PlayerSpec P2=new GameEngine.PlayerSpec(B,2,FactionType.BYZANTINE);
    private static GameConfig config() throws Exception {return ConfigLoader.loadGameConfigFromResource("config/game-config.json");}
    private static MapConfig map() throws Exception {return ConfigLoader.loadMapFromResource("maps/task03-scenario.json");}
    private static GameEngine standard() throws Exception {return valid(map());}
    private static GameEngine valid(MapConfig m) throws Exception {return valid(config(),m);}
    private static GameEngine valid(GameConfig c,MapConfig m) throws Exception {byte[] bytes=new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsBytes(m);return GameEngine.createValidated("task03",c,bytes,ConfigLoader.mapContentSha256(new java.io.ByteArrayInputStream(bytes)),P1,P2);}
    private static GameEngine scenario(GameConfig c, MapConfig m){return new GameEngine("task03-test",c,m,HASH,P1,P2);}
    private static void eq(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError("expected="+expected+" actual="+actual);}
    private static void require(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    @FunctionalInterface interface Check {void run() throws Exception;}
    private static void invalid(Check c)throws Exception {
        try{c.run();}catch(IllegalArgumentException expected){return;}
        throw new AssertionError("Invalid map/config accepted");
    }
    private static void ok(CommandResult r){require(r.accepted(),r.toString());}
    private static void reject(GameEngine g,String player,GameCommand command,CommandResult.Code code){
        var before=g.snapshot();var result=g.execute(player,command);eq(code,result.code());require(!result.accepted(),"Expected refusal");eq(before,g.snapshot());
    }
    private static Player player(GameEngine g,String who){return g.snapshot().players().stream().filter(p->p.playerId().equals(who)).findFirst().orElseThrow();}
    private static Unit worker(GameEngine g,String who){return g.snapshot().units().stream().filter(u->u.ownerPlayerId().equals(who)&&u.type()==UnitType.WORKER).findFirst().orElseThrow();}
    private static Unit unit(GameEngine g,long id){return g.snapshot().units().stream().filter(u->u.unitId()==id).findFirst().orElseThrow();}
    private static ResourceNode node(GameEngine g){return g.snapshot().resourceNodes().getFirst();}
    private static int balance(GameEngine g,String who,ResourceType t){return player(g,who).resources().get(t);}
    private static List<GameEvent> ticks(GameEngine g,int n){
        List<GameEvent> events=new ArrayList<>();
        for(int i=0;i<n;i++)events.addAll(g.advanceTick().events());return events;
    }
    private static MapConfig.TerrainArea area(int x,int y,int w,int h){
        var a=new MapConfig.TerrainArea();a.type="rock";a.x=x;a.y=y;a.w=w;a.h=h;return a;
    }
    static void fixedMapAndInitialization() throws Exception {
        GameEngine g=GameEngine.createDefault("task03",P1,P2),h=GameEngine.createDefault("task03",P1,P2);eq(g.snapshot(),h.snapshot());
        eq(160,g.snapshot().width());eq(160,g.snapshot().height());eq("2.2",g.snapshot().mapVersion());
        Map<ResourceType,Integer> expected=Map.of(ResourceType.WOOD,300,ResourceType.STONE,200,ResourceType.FOOD,300,ResourceType.GOLD,200,ResourceType.IRON,200);
        for(var p:g.snapshot().players()){eq(expected,p.resources());eq(3,p.activePopulation());}
        eq(6,g.snapshot().units().size());eq(2,g.snapshot().buildings().size());
        try(var in=Task03WorldResourceChecks.class.getClassLoader().getResourceAsStream("maps/default.json")){
            eq(ConfigLoader.mapContentSha256(in),g.snapshot().mapHash());
        }
        var same=GameEngine.createDefault("mirror",P1,new GameEngine.PlayerSpec(B,2,FactionType.OTTOMAN));
        eq(worker(g,B).position(),worker(same,B).position());eq(A,worker(same,A).ownerPlayerId());
        reject(same,A,GameCommand.gather(worker(same,B).unitId(),node(same).nodeId()),NOT_OWNER);
    }
    static void mapBoundsTerrainAndOccupancy() throws Exception {
        WorldMap world=new WorldMap(map());
        for(GridCell p:List.of(new GridCell(-1,0),new GridCell(0,-1),new GridCell(160,0),new GridCell(0,160))){
            require(!world.contains(p),"out of map");require(!world.buildable(p)&&!world.walkable(p),"illegal cell");invalid(()->world.tile(p));
        }
        require(world.walkable(new GridCell(31,31))&&!world.buildable(new GridCell(31,31)),"bridge");
        require(!world.walkable(new GridCell(30,30))&&!world.buildable(new GridCell(20,20)),"water/rock");
        GameEngine g=standard();long w=worker(g,A).unitId();
        for(GridCell p:List.of(new GridCell(-1,0),new GridCell(0,-1),new GridCell(160,0),new GridCell(0,160),
                new GridCell(8,8),new GridCell(30,30),new GridCell(20,20)))
            reject(g,A,GameCommand.move(w,p),INVALID_POSITION);
        for(GridCell p:List.of(new GridCell(159,159),new GridCell(8,8),node(g).position(),new GridCell(20,20)))
            reject(g,A,GameCommand.build(w,BuildingType.BARRACKS,p),INVALID_POSITION);
    }
    static void symmetryOfTerrainAndInitialEntities() throws Exception {
        MapConfig m=map();m.terrain.add(area(40,40,1,1));invalid(()->valid(m));
        MapConfig sp=map();sp.spawnPoints.getLast().slot=1;invalid(()->valid(sp));
        MapConfig u=map();u.initialUnits.getLast().x--;invalid(()->valid(u));
        MapConfig b=map();b.initialBuildings.getLast().x--;invalid(()->valid(b));
        MapConfig overlap=map();overlap.initialUnits.getFirst().x=8;overlap.initialUnits.getFirst().y=8;invalid(()->valid(overlap));
        MapConfig water=map();water.terrain.stream().filter(x->x.type.equals("water")).findFirst().orElseThrow().walkable=true;
        invalid(()->valid(water));
    }
    static void connectivityAndResourceReachability() throws Exception {
        var disconnected=map();disconnected.terrain.removeIf(x->x.type.equals("bridge")&&x.x==78);
        invalid(()->valid(disconnected));
        var isolated=map();var first=isolated.resources.getFirst();
        for(GridCell p:Pathfinder.neighbors(new GridCell(first.x,first.y))){
            isolated.terrain.add(area(p.x(),p.y(),1,1));isolated.terrain.add(area(159-p.x(),159-p.y(),1,1));
        }
        invalid(()->valid(isolated));
        // 两侧实际 Worker 出生格均被阻隔，但其余地形及资源仍对称。
        var trapped=map();
        for(var u:trapped.initialUnits) if("worker".equals(u.type))
            for(GridCell p:Pathfinder.neighbors(new GridCell(u.x,u.y))) {
                // 保留 Keep 占地，不修改任何初始对象。
                boolean keepCell=trapped.initialBuildings.stream().anyMatch(b->p.x()>=b.x&&p.x()<b.x+3&&p.y()>=b.y&&p.y()<b.y+3);
                if(!keepCell)trapped.terrain.add(area(p.x(),p.y(),1,1));
            }
        invalid(()->valid(trapped));
        valid(map());
    }
    static void resourceLayoutVariableAndInvalid() throws Exception {
        MapConfig m=map();
        Set<String> kinds=new HashSet<>();List<MapConfig.ResourceNode> selected=new ArrayList<>();
        for(var r:m.resources)if(kinds.add(r.type)){
            selected.add(r);selected.add(m.resources.stream().filter(q->q.x==159-r.x&&q.y==159-r.y).findFirst().orElseThrow());
        }
        m.resources=selected;eq(10,valid(m).snapshot().resourceNodes().size());
        selected.getFirst().amount++;invalid(()->valid(m));
        MapConfig missing=map();missing.resources.removeIf(r->r.type.equals("iron"));invalid(()->valid(missing));
        MapConfig duplicate=map();duplicate.resources.add(duplicate.resources.getFirst());invalid(()->valid(duplicate));
        MapConfig zero=map();zero.resources.getFirst().amount=0;invalid(()->valid(zero));
        MapConfig bounds=map();bounds.resources.getFirst().x=160;invalid(()->valid(bounds));
    }
    static void allFiveResourcesIndependent() throws Exception {
        for(ResourceType t:ResourceType.values()){
            GameEngine g=GameEngine.createDefault("task03",P1,P2);var target=g.snapshot().resourceNodes().stream().filter(r->r.type()==t).findFirst().orElseThrow();
            var before=player(g,A).resources();var other=player(g,B).resources();
            ok(g.execute(A,GameCommand.gather(worker(g,A).unitId(),target.nodeId())));ticks(g,1500);
            int delta=balance(g,A,t)-before.get(t);require(delta>0,"No resource gathered");
            eq(target.initialStock()-delta,g.snapshot().resourceNodes().stream().filter(r->r.nodeId()==target.nodeId()).findFirst().orElseThrow().remaining());
            for(ResourceType r:ResourceType.values())if(r!=t)eq(before.get(r),balance(g,A,r));
            eq(other,player(g,B).resources());
        }
    }
    static void continuousGatherAndRemainder() throws Exception {
        var m=map();m.resources.getFirst().amount=13;
        m.initialUnits.getFirst().x=12;m.initialUnits.getFirst().y=7;
        GameEngine g=scenario(config(),m);long w=worker(g,A).unitId(),r=node(g).nodeId();
        ok(g.execute(A,GameCommand.gather(w,r)));ticks(g,99);eq(300,balance(g,A,ResourceType.WOOD));eq(13,node(g).remaining());
        // 合法新命令中断采集；重新开始后必须完整等待100 Tick。
        ok(g.execute(A,GameCommand.stop(w)));ok(g.execute(A,GameCommand.gather(w,r)));
        ticks(g,99);eq(300,balance(g,A,ResourceType.WOOD));ticks(g,1);eq(310,balance(g,A,ResourceType.WOOD));eq(3,node(g).remaining());
        var ev=ticks(g,100);eq(313,balance(g,A,ResourceType.WOOD));eq(0,node(g).remaining());eq(UnitState.IDLE,unit(g,w).state());
        eq(1L,ev.stream().filter(e->e.type()==GameEvent.Type.RESOURCE_DEPLETED).count());
        reject(g,A,GameCommand.gather(w,r),INVALID_STATE);
        eq(0L,ticks(g,200).stream().filter(e->e.type()==GameEvent.Type.RESOURCE_DEPLETED).count());
        reject(g,A,GameCommand.build(w,BuildingType.WALL,node(g).position()),INVALID_POSITION);
    }
    static void concurrentGatherConservesStock() throws Exception {
        var m=map();m.resources.getFirst().amount=13;
        m.initialUnits.getFirst().x=12;m.initialUnits.getFirst().y=7;m.initialUnits.get(2).x=13;m.initialUnits.get(2).y=6;
        GameEngine g=scenario(config(),m);long n=node(g).nodeId();
        ok(g.execute(A,GameCommand.gather(worker(g,A).unitId(),n)));ok(g.execute(B,GameCommand.gather(worker(g,B).unitId(),n)));
        var events=ticks(g,100);
        eq(613,balance(g,A,ResourceType.WOOD)+balance(g,B,ResourceType.WOOD)+node(g).remaining());
        eq(0,node(g).remaining());eq(1L,events.stream().filter(e->e.type()==GameEvent.Type.RESOURCE_DEPLETED).count());
        eq(2L,events.stream().filter(e->e.type()==GameEvent.Type.RESOURCE_GATHERED).count());
        eq(UnitState.IDLE,worker(g,A).state());eq(UnitState.IDLE,worker(g,B).state());
    }
    static void invalidGatherAndUnreachable() throws Exception {
        GameEngine g=standard();long own=worker(g,A).unitId(),r=node(g).nodeId();
        reject(g,A,GameCommand.gather(worker(g,B).unitId(),r),NOT_OWNER);
        reject(g,A,GameCommand.gather(own,Long.MAX_VALUE),BAD_REQUEST);
        long commander=g.snapshot().units().stream().filter(u->u.ownerPlayerId().equals(A)&&u.type()==UnitType.SULTAN).findFirst().orElseThrow().unitId();
        reject(g,A,GameCommand.gather(commander,r),BAD_REQUEST);
        MapConfig m=map();var first=m.resources.getFirst();
        for(GridCell p:Pathfinder.neighbors(new GridCell(first.x,first.y)))m.terrain.add(area(p.x(),p.y(),1,1));
        GameEngine h=scenario(config(),m);reject(h,A,GameCommand.gather(worker(h,A).unitId(),node(h).nodeId()),NO_PATH);
    }
    static void atomicCostsAndBadConfiguration() throws Exception {
        var c=config();c.startingResources.put("wood",149);GameEngine g=scenario(c,map());long w=worker(g,A).unitId();
        reject(g,A,GameCommand.build(w,BuildingType.BARRACKS,new GridCell(11,8)),INSUFFICIENT_RESOURCE);
        var h=standard();ok(h.execute(A,GameCommand.build(worker(h,A).unitId(),BuildingType.BARRACKS,new GridCell(11,8))));
        eq(150,balance(h,A,ResourceType.WOOD));eq(100,balance(h,A,ResourceType.STONE));eq(300,balance(h,B,ResourceType.WOOD));
        var t=config();t.startingResources.put("food",49);GameEngine k=scenario(t,map());
        long keep=k.snapshot().buildings().stream().filter(b->b.ownerPlayerId().equals(A)).findFirst().orElseThrow().buildingId();
        reject(k,A,GameCommand.train(keep,UnitType.WORKER),INSUFFICIENT_RESOURCE);
        var bad=config();bad.buildings.get("barracks").cost.put("unknown",10);invalid(()->scenario(bad,map()));
        var negative=config();negative.startingResources.put("food",-1);invalid(()->scenario(negative,map()));
        var invalidV14=config();invalidV14.workerGatherAmount=11;invalid(()->valid(invalidV14,map()));
    }
    static void roomIsolationAndImmutableSnapshots() throws Exception {
        GameEngine a=standard(),b=standard();var before=b.snapshot();var old=a.snapshot();
        ok(a.execute(A,GameCommand.gather(worker(a,A).unitId(),node(a).nodeId())));ticks(a,400);
        eq(before,b.snapshot());eq(300,old.players().getFirst().resources().get(ResourceType.WOOD));eq(node(b).initialStock(),old.resourceNodes().getFirst().remaining());
        try{old.players().getFirst().resources().put(ResourceType.WOOD,1);throw new AssertionError("Mutable resources");}catch(UnsupportedOperationException expected){}
    }
    static void integerOverflowProtection() throws Exception {
        var c=config();c.startingResources.put("wood",Integer.MAX_VALUE-3);
        var m=map();m.resources.getFirst().amount=13;m.initialUnits.getFirst().x=12;m.initialUnits.getFirst().y=7;
        var g=scenario(c,m);long w=worker(g,A).unitId();ok(g.execute(A,GameCommand.gather(w,node(g).nodeId())));
        ticks(g,100);eq(Integer.MAX_VALUE,balance(g,A,ResourceType.WOOD));eq(10,node(g).remaining());
        ticks(g,100);eq(Integer.MAX_VALUE,balance(g,A,ResourceType.WOOD));eq(10,node(g).remaining());eq(UnitState.IDLE,unit(g,w).state());
    }
    static void canonicalDigestAndTampering() throws Exception {
        byte[] bytes;
        try(var in=Task03WorldResourceChecks.class.getClassLoader().getResourceAsStream("maps/default.json")){bytes=in.readAllBytes();}
        String expected=GameEngine.createDefault("official",P1,P2).snapshot().mapHash();
        String json=new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
        byte[] crlf=json.replace("\r\n","\n").replace("\n","\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        eq(expected,GameEngine.createValidated("windows",config(),crlf,expected,P1,P2).snapshot().mapHash());
        invalid(()->GameEngine.createValidated("wrong",config(),bytes,"0".repeat(64),P1,P2));
        byte[] altered=json.replace("Lords Of Kings — Anatolian Borderlands","Changed map").getBytes(java.nio.charset.StandardCharsets.UTF_8);
        invalid(()->GameEngine.createValidated("tamper",config(),altered,expected,P1,P2));
    }
    static void officialSharedMapAndCommanderSchema() throws Exception {
        var m=ConfigLoader.loadMapFromResource("maps/default.json");
        eq("top-left",m.coordinateRule);eq(4,m.initialUnits.size());eq(2,m.initialCommanders.size());
        var g=GameEngine.createDefault("official",P1,P2);
        for(var c:m.initialCommanders){
            var u=g.snapshot().units().stream().filter(x->x.ownerPlayerId().equals(c.ownerSlot==1?A:B)&&x.type()==(c.ownerSlot==1?UnitType.SULTAN:UnitType.EMPEROR)).findFirst().orElseThrow();
            eq(new GridCell(c.x,c.y),u.position());
        }
        for(var b:m.initialBuildings){
            var keep=g.snapshot().buildings().stream().filter(x->x.ownerPlayerId().equals(b.ownerSlot==1?A:B)).findFirst().orElseThrow();
            eq(new GridCell(b.x,b.y),keep.position());
        }
        var world=new WorldMap(m);
        for(var r:m.resources){GridCell cell=new GridCell(r.x,r.y);require(!world.walkable(cell)&&!world.buildable(cell),"Resource blocks occupancy");}
        m.initialCommanders.getFirst().ownerSlot=3;invalid(()->valid(m));
    }
    public static void main(String[] args) throws Exception {
        List<Map.Entry<String,Check>> tests=List.of(
            Map.entry("Fixed map, hash, initial states and same faction",Task03WorldResourceChecks::fixedMapAndInitialization),
            Map.entry("Bounds, terrain, bridge and occupancy",Task03WorldResourceChecks::mapBoundsTerrainAndOccupancy),
            Map.entry("Reject terrain/spawn/Keep/unit asymmetry",Task03WorldResourceChecks::symmetryOfTerrainAndInitialEntities),
            Map.entry("Reject disconnected bases and inaccessible resource",Task03WorldResourceChecks::connectivityAndResourceReachability),
            Map.entry("Variable mirrored resource count and invalid layouts",Task03WorldResourceChecks::resourceLayoutVariableAndInvalid),
            Map.entry("Five resources and independent balances",Task03WorldResourceChecks::allFiveResourcesIndependent),
            Map.entry("99/100 Tick, interruption and remainder",Task03WorldResourceChecks::continuousGatherAndRemainder),
            Map.entry("Two players conserve shared stock",Task03WorldResourceChecks::concurrentGatherConservesStock),
            Map.entry("Reject foreign/non-worker/unknown/unreachable gather",Task03WorldResourceChecks::invalidGatherAndUnreachable),
            Map.entry("Atomic costs and invalid configuration",Task03WorldResourceChecks::atomicCostsAndBadConfiguration),
            Map.entry("Room isolation and immutable snapshots",Task03WorldResourceChecks::roomIsolationAndImmutableSnapshots),
            Map.entry("Integer overflow protection",Task03WorldResourceChecks::integerOverflowProtection),
            Map.entry("Canonical digest, CRLF and tampering",Task03WorldResourceChecks::canonicalDigestAndTampering),
            Map.entry("Official map, commanders and node occupancy",Task03WorldResourceChecks::officialSharedMapAndCommanderSchema));
        int passed=0;
        for(var t:tests){try{t.getValue().run();passed++;System.out.println("PASS "+t.getKey());}catch(Exception|AssertionError e){System.out.println("FAIL "+t.getKey()+": "+e);e.printStackTrace(System.out);}}
        System.out.printf("TOTAL: %d PASSED, %d FAILED%n",passed,tests.size()-passed);
        if(passed!=tests.size())throw new AssertionError("Task 03 failed");
    }
}
