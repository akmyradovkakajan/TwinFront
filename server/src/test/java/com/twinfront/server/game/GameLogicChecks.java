package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import java.util.*;
import static com.twinfront.shared.game.CommandResult.Code.*;

/**
 * 可执行的回归测试套件，也由 GameEngineTest 在 JUnit 中运行。
 * 测试场景仅修改私有配置和地图副本，不修改正式资源。
 */
public final class GameLogicChecks {
    private static final String A="player-a",B="player-b";
    private static int passed,failed;
    private static final List<String> evidence=new ArrayList<>();
    @FunctionalInterface interface Check {void run() throws Exception;}
    private static void check(String name,Check c)throws Exception {
        try { c.run();passed++;evidence.add("PASS "+name);System.out.println("PASS "+name); } catch (AssertionError | Exception e) { failed++;System.out.println("FAIL "+name+": "+e);e.printStackTrace(System.out); }
    }
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
    private static void eq(Object expected,Object actual){if(!Objects.equals(expected,actual))throw new AssertionError("expected="+expected+", actual="+actual);}
    private static void ok(CommandResult r){require(r.accepted(),r.toString());}
    private static void reject(CommandResult.Code code,CommandResult r){eq(code,r.code());require(!r.accepted(),"Must reject");}
    private static GameEngine standard()throws Exception{return GameEngine.createValidated("test",config(),fixtureBytes(),ConfigLoader.mapContentSha256(new java.io.ByteArrayInputStream(fixtureBytes())),new GameEngine.PlayerSpec(A,1,FactionType.OTTOMAN),new GameEngine.PlayerSpec(B,2,FactionType.BYZANTINE));}
    private static GameConfig config()throws Exception{return ConfigLoader.loadGameConfigFromResource("config/game-config.json");}
    private static byte[] fixtureBytes() throws Exception {try(var in=GameLogicChecks.class.getClassLoader().getResourceAsStream("maps/task03-scenario.json")){return in.readAllBytes();}}
    private static MapConfig map()throws Exception{return ConfigLoader.loadMapFromResource("maps/task03-scenario.json");}
    private static GameEngine scenario(GameConfig c,MapConfig m){return new GameEngine("scenario",c,m,"test-hash",new GameEngine.PlayerSpec(A,1,FactionType.OTTOMAN),new GameEngine.PlayerSpec(B,2,FactionType.BYZANTINE));}
    private static List<Unit> units(GameEngine g,String owner){return g.snapshot().units().stream().filter(u->u.ownerPlayerId().equals(owner)).toList();}
    private static Unit unit(GameEngine g,long id){return g.snapshot().units().stream().filter(u->u.unitId()==id).findFirst().orElseThrow();}
    private static Building building(GameEngine g,long id){return g.snapshot().buildings().stream().filter(b->b.buildingId()==id).findFirst().orElseThrow();}
    private static Building keep(GameEngine g,String player){return g.snapshot().buildings().stream().filter(b->b.ownerPlayerId().equals(player)&&b.type()==BuildingType.KEEP).findFirst().orElseThrow();}
    private static Player player(GameEngine g,String player){return g.snapshot().players().stream().filter(p->p.playerId().equals(player)).findFirst().orElseThrow();}
    private static int res(GameEngine g,String owner,ResourceType t){return player(g,owner).resources().get(t);}
    private static void ticks(GameEngine g,int n){for(int i=0;i<n;i++)g.advanceTick();}
    private static void untilIdle(GameEngine g,long u){for(int i=0;i<12000;i++){if(unit(g,u).state()==UnitState.IDLE)return;g.advanceTick();}throw new AssertionError("Unit did not become idle");}
    private static long construct(GameEngine g,String owner,long worker,BuildingType type,GridCell p){
        CommandResult r=g.execute(owner,GameCommand.build(worker,type,p));ok(r);
        untilIdle(g,worker);require(building(g,r.entityId()).complete(),"Construction complete");return r.entityId();
    }
    static void initial()throws Exception{
        GameEngine g=standard();GameSnapshot s=g.snapshot();
        eq(6,s.units().size());eq(2,s.buildings().size());require(s.resourceNodes().stream().map(ResourceNode::type).distinct().count()==5,"All five resource types");
        eq(64,s.mapHash().length());eq(60,s.units().getFirst().hp());eq(2000,s.buildings().getFirst().hp());
        eq(300,res(g,A,ResourceType.WOOD));eq(200,res(g,B,ResourceType.IRON));eq(3,player(g,A).activePopulation());
        eq(null,g.advanceTick().snapshot());eq(2L,g.advanceTick().snapshot().tick());
        boolean immutable=false;try{s.players().getFirst().resources().put(ResourceType.WOOD,100000);}catch(UnsupportedOperationException e){immutable=true;}require(immutable,"Snapshot immutable");
    }
    static void terrainAndPath()throws Exception{
        WorldMap w=new WorldMap(map());
        for(int y=0;y<160;y++)for(int x=0;x<160;x++){
            GridCell p=new GridCell(x,y);eq(w.tile(p),w.tile(new GridCell(159-x,159-y)));
        }
        require(w.walkable(new GridCell(31,31)),"Bridge traversable");
        require(!w.walkable(new GridCell(30,30)),"Water blocked");
        require(!w.buildable(new GridCell(12,6)),"Resource cannot be built on");
        List<GridCell> p=Pathfinder.find(w,new GridCell(19,20),new GridCell(22,20)::equals,w::walkable);
        eq(5,p.size());require(p.stream().noneMatch(c->!w.walkable(c)),"Path avoids rock");
        eq(null,Pathfinder.find(w,new GridCell(19,20),new GridCell(20,20)::equals,w::walkable));
    }
    static void movement()throws Exception{
        GameEngine g=standard();long u=units(g,A).getFirst().unitId(),other=units(g,B).getFirst().unitId();
        reject(NOT_OWNER,g.execute(A,GameCommand.move(other,new GridCell(10,10))));
        reject(INVALID_POSITION,g.execute(A,GameCommand.move(u,new GridCell(160,1))));
        reject(INVALID_POSITION,g.execute(A,GameCommand.move(u,new GridCell(8,8))));
        reject(INVALID_POSITION,g.execute(A,GameCommand.move(u,new GridCell(30,30))));
        ok(g.execute(A,GameCommand.move(u,new GridCell(10,7))));
        ticks(g,9);eq(new GridCell(10,8),unit(g,u).position());ticks(g,1);eq(new GridCell(10,7),unit(g,u).position());
        var rs=g.moveGroup(A,units(g,A).stream().filter(x->x.type()==UnitType.WORKER).map(Unit::unitId).toList(),new GridCell(15,12));
        rs.values().forEach(GameLogicChecks::ok);ticks(g,400);
        var us=units(g,A);require(!us.get(0).position().equals(us.get(1).position()),"No overlaps");require(us.stream().filter(x->x.type()==UnitType.WORKER).allMatch(x->x.position().distance(new GridCell(15,12))<=1),"Group target");
    }
    static void gather()throws Exception{
        GameConfig c=config();MapConfig m=map();m.resources.getFirst().amount=13;
        // 将第一个工人放置在第一个资源节点旁。
        m.initialUnits.getFirst().x=12;m.initialUnits.getFirst().y=7;
        GameEngine g=scenario(c,m);long u=units(g,A).getFirst().unitId(),n=g.snapshot().resourceNodes().getFirst().nodeId();
        ok(g.execute(A,GameCommand.gather(u,n)));ticks(g,99);eq(300,res(g,A,ResourceType.WOOD));
        ticks(g,1);eq(310,res(g,A,ResourceType.WOOD));ticks(g,100);
        eq(313,res(g,A,ResourceType.WOOD));eq(300,res(g,B,ResourceType.WOOD));eq(0,g.snapshot().resourceNodes().getFirst().remaining());
        eq(UnitState.IDLE,unit(g,u).state());reject(INVALID_STATE,g.execute(A,GameCommand.gather(u,n)));
        // 五种资源分别独立采集。
        for(ResourceType rt:ResourceType.values()){
            GameEngine h=standard();long worker=units(h,A).getFirst().unitId();
            var node=h.snapshot().resourceNodes().stream().filter(r->r.type()==rt).findFirst().orElseThrow();
            int start=res(h,A,rt);ok(h.execute(A,GameCommand.gather(worker,node.nodeId())));ticks(h,400);
            require(res(h,A,rt)>start,"Gather "+rt);
        }
    }
    static void construction()throws Exception{
        GameEngine g=standard();long w=units(g,A).getFirst().unitId(),w2=units(g,A).stream().filter(u->u.type()==UnitType.WORKER).toList().getLast().unitId();
        reject(BAD_REQUEST,g.execute(A,GameCommand.build(w,BuildingType.KEEP,new GridCell(11,8))));
        reject(INVALID_FACTION,g.execute(A,GameCommand.build(w,BuildingType.CHURCH,new GridCell(11,8))));
        reject(INVALID_POSITION,g.execute(A,GameCommand.build(w,BuildingType.WALL,new GridCell(12,6))));
        reject(INVALID_POSITION,g.execute(A,GameCommand.build(w,BuildingType.BARRACKS,new GridCell(159,159))));
        ok(g.previewBuild(A,w,BuildingType.BARRACKS,new GridCell(11,8)));eq(300,res(g,A,ResourceType.WOOD));
        var r=g.execute(A,GameCommand.build(w,BuildingType.BARRACKS,new GridCell(11,8)));ok(r);long b=r.entityId();
        eq(150,res(g,A,ResourceType.WOOD));eq(100,res(g,A,ResourceType.STONE));
        reject(INVALID_STATE,g.execute(A,GameCommand.train(b,UnitType.SWORDSMAN)));
        reject(INVALID_POSITION,g.execute(A,GameCommand.build(w2,BuildingType.WALL,new GridCell(11,8))));
        ticks(g,80);eq(80,building(g,b).buildTicks());
        ok(g.execute(A,GameCommand.stop(w)));ticks(g,200);eq(80,building(g,b).buildTicks());
        ok(g.execute(A,GameCommand.resume(w2,b)));untilIdle(g,w2);require(building(g,b).complete(),"Resumed");
        eq(150,res(g,A,ResourceType.WOOD));reject(NOT_OWNER,g.execute(B,GameCommand.train(b,UnitType.SWORDSMAN)));
        long b2=construct(g,A,w,BuildingType.BARRACKS,new GridCell(11,12));require(b2!=b,"Different ID");
        reject(INVALID_STATE,g.execute(A,GameCommand.build(w,BuildingType.BARRACKS,new GridCell(16,12))));
        int wood=res(g,A,ResourceType.WOOD);reject(INSUFFICIENT_RESOURCE,g.execute(A,GameCommand.build(w,BuildingType.WALL,new GridCell(16,12))));eq(wood,res(g,A,ResourceType.WOOD));
    }
    static void training()throws Exception{
        GameEngine g=standard();long k=keep(g,A).buildingId();
        reject(COMMANDER_NOT_TRAINABLE,g.execute(A,GameCommand.train(k,UnitType.EMPEROR)));
        reject(BAD_REQUEST,g.execute(A,GameCommand.train(k,UnitType.SWORDSMAN)));
        ok(g.execute(A,GameCommand.train(k,UnitType.WORKER)));eq(250,res(g,A,ResourceType.FOOD));eq(1,player(g,A).reservedPopulation());
        ticks(g,119);eq(3,units(g,A).size());ticks(g,1);eq(4,units(g,A).size());eq(0,player(g,A).reservedPopulation());
        reject(COMMANDER_NOT_TRAINABLE,g.execute(A,GameCommand.train(k,UnitType.SULTAN)));
        eq(1L,units(g,A).stream().filter(u->u.type()==UnitType.SULTAN).count());
        for(int i=0;i<5;i++){ok(g.execute(A,GameCommand.train(k,UnitType.WORKER)));ticks(g,120);}
        reject(INSUFFICIENT_RESOURCE,g.execute(A,GameCommand.train(k,UnitType.WORKER)));
        GameConfig c=config();c.startingResources.put("food",10000);GameEngine h=scenario(c,map());long hk=keep(h,A).buildingId();
        for(int i=0;i<5;i++)ok(h.execute(A,GameCommand.train(hk,UnitType.WORKER)));
        reject(QUEUE_FULL,h.execute(A,GameCommand.train(hk,UnitType.WORKER)));
    }
    private static GameEngine closeMatch(int keepHp)throws Exception{
        GameConfig c=config();c.buildings.get("keep").hp=keepHp;
        c.units.get("sultan").trainingTimeSeconds=1;c.units.get("emperor").trainingTimeSeconds=1;
        MapConfig m=map();m.initialBuildings.get(1).x=14;m.initialBuildings.get(1).y=7;
        m.initialUnits.get(2).x=13;m.initialUnits.get(2).y=8;m.initialUnits.get(3).x=15;m.initialUnits.get(3).y=10;
        m.initialCommanders.get(1).x=15;m.initialCommanders.get(1).y=6;
        return scenario(c,m);
    }
    private static long commander(GameEngine g,String p){return units(g,p).stream().filter(u->u.type()==UnitType.SULTAN||u.type()==UnitType.EMPEROR).findFirst().orElseThrow().unitId();}
    static void combat()throws Exception{
        GameEngine g=closeMatch(2000);long ka=keep(g,A).buildingId(),kb=keep(g,B).buildingId();
        ticks(g,20);long u=commander(g,A);
        reject(BAD_REQUEST,g.execute(A,GameCommand.attack(u,ka)));
        reject(BAD_REQUEST,g.execute(A,GameCommand.attack(units(g,A).getFirst().unitId(),kb)));
        ok(g.execute(A,GameCommand.attack(u,kb)));
        for(int i=0;i<500&&building(g,kb).hp()==2000;i++)g.advanceTick();
        eq(1970,building(g,kb).hp());ticks(g,19);eq(1970,building(g,kb).hp());ticks(g,1);eq(1940,building(g,kb).hp());
        // 单方主城被摧毁时，比赛仅结束一次。
        GameEngine h=closeMatch(30);long a=keep(h,A).buildingId(),b=keep(h,B).buildingId();
        ticks(h,20);ok(h.execute(A,GameCommand.attack(commander(h,A),b)));
        int ends=0;for(int i=0;i<500;i++)ends+=(int)h.advanceTick().events().stream().filter(e->e.type()==GameEvent.Type.GAME_OVER).count();
        eq(1,ends);eq(A,h.snapshot().outcome().winnerPlayerId());eq(EndReason.KEEP_DESTROYED,h.snapshot().outcome().resultReason());
        var frozen=h.snapshot();reject(MATCH_ENDED,h.execute(A,GameCommand.surrender()));ticks(h,20);eq(frozen,h.snapshot());
    }
    static void drawAndTimeout()throws Exception{
        GameEngine g=standard();ok(g.execute(A,GameCommand.surrender()));ok(g.execute(B,GameCommand.surrender()));
        g.advanceTick();require(g.snapshot().outcome().draw(),"Double surrender draw");eq(EndReason.DRAW_BOTH_SURRENDER,g.snapshot().outcome().resultReason());
        GameEngine h=standard();ok(h.disconnectTimeout(A));ok(h.disconnectTimeout(B));h.advanceTick();require(h.snapshot().outcome().draw(),"Double timeout draw");eq(EndReason.DRAW_BOTH_TIMEOUT,h.snapshot().outcome().resultReason());
        GameEngine j=standard();ok(j.disconnectTimeout(B));j.advanceTick();eq(A,j.snapshot().outcome().winnerPlayerId());
        GameEngine k=standard();ticks(k,35999);eq(Status.IN_GAME,k.snapshot().status());k.advanceTick();eq(36000L,k.snapshot().outcome().endTick());eq(EndReason.DRAW_TIME_LIMIT,k.snapshot().outcome().resultReason());
    }
    static void simultaneousKeep()throws Exception{
        GameEngine g=closeMatch(30);long ka=keep(g,A).buildingId(),kb=keep(g,B).buildingId();
        ticks(g,20);
        long a=commander(g,A),b=commander(g,B);
        // 将攻击者放置在敌方建筑占地旁，并在同一逻辑帧攻击。
        // STOP 在测试布置阶段阻止自动迎敌；显式 ATTACK 恢复攻击。
        ok(g.execute(A,GameCommand.stop(a)));ok(g.execute(B,GameCommand.stop(b)));
        ok(g.execute(A,GameCommand.move(a,new GridCell(16,6))));
        untilIdle(g,a);ok(g.execute(A,GameCommand.stop(a)));
        ok(g.execute(B,GameCommand.move(b,new GridCell(9,6))));
        untilIdle(g,b);ok(g.execute(B,GameCommand.stop(b)));
        eq(new GridCell(16,6),unit(g,a).position());eq(new GridCell(9,6),unit(g,b).position());
        ok(g.execute(A,GameCommand.attack(a,kb)));ok(g.execute(B,GameCommand.attack(b,ka)));g.advanceTick();
        require(g.snapshot().outcome().draw(),"Double Keep destruction draw");eq(EndReason.DRAW_BOTH_KEEP,g.snapshot().outcome().resultReason());
    }
    static void factionsAndGate()throws Exception{
        GameEngine g=standard();long a=units(g,A).getFirst().unitId(),b=units(g,B).getFirst().unitId();
        long stable=construct(g,A,a,BuildingType.STABLE,new GridCell(11,8));ok(g.execute(A,GameCommand.train(stable,UnitType.HORSE_ARCHER)));
        reject(INVALID_FACTION,g.execute(A,GameCommand.train(stable,UnitType.ARCHER)));
        long stableB=construct(g,B,b,BuildingType.STABLE,new GridCell(146,150));reject(INVALID_FACTION,g.execute(B,GameCommand.train(stableB,UnitType.HORSE_ARCHER)));
        ticks(g,240);require(units(g,A).stream().anyMatch(x->x.type()==UnitType.HORSE_ARCHER),"Horse archer spawned");
        long gate=construct(g,A,a,BuildingType.GATE,new GridCell(10,6));reject(NOT_OWNER,g.execute(B,GameCommand.gate(gate,true)));ok(g.execute(A,GameCommand.gate(gate,true)));
        ok(g.execute(A,GameCommand.move(a,new GridCell(10,6))));untilIdle(g,a);reject(INVALID_POSITION,g.execute(A,GameCommand.gate(gate,false)));
        ok(g.execute(A,GameCommand.move(a,new GridCell(9,6))));untilIdle(g,a);ok(g.execute(A,GameCommand.gate(gate,false)));
    }
    static void populationAndBlockedSpawn()throws Exception{
        GameConfig c=config();c.startingResources.put("food",100000);
        c.units.get("worker").trainingTimeSeconds=1;c.units.get("worker").moveSpeed=20;
        GameEngine g=scenario(c,map());long keep=keep(g,A).buildingId();
        Set<Long> sent=new HashSet<>();
        // 将新工人移动至远离主城的不同格子，以释放生成通道。
        int i=0;
        while(player(g,A).activePopulation()<199){
            ok(g.execute(A,GameCommand.train(keep,UnitType.WORKER)));ticks(g,20);
            Unit u=units(g,A).getLast();
            require(sent.add(u.unitId()),"Spawn must complete");
            ok(g.execute(A,GameCommand.move(u.unitId(),new GridCell(35+i%20,2+i/20))));
            untilIdle(g,u.unitId());i++;
        }
        ok(g.execute(A,GameCommand.train(keep,UnitType.WORKER)));
        eq(199,player(g,A).activePopulation());eq(1,player(g,A).reservedPopulation());
        reject(POPULATION_LIMIT,g.execute(A,GameCommand.train(keep,UnitType.WORKER)));
        ticks(g,20);eq(200,player(g,A).activePopulation());eq(0,player(g,A).reservedPopulation());
        // 用地形封堵所有相邻生成出口，但保留两个初始工人的位置。
        MapConfig m=map();
        for(int x=7;x<=9;x++)for(int y:new int[]{6,10})if(!(x==8&&(y==10||y==6))){
            MapConfig.TerrainArea t=new MapConfig.TerrainArea();t.x=x;t.y=y;t.w=t.h=1;t.type="rock";m.terrain.add(t);
        }
        for(int y=7;y<=9;y++)for(int x:new int[]{6,10})if(!(x==10&&y==8)){
            MapConfig.TerrainArea t=new MapConfig.TerrainArea();t.x=x;t.y=y;t.w=t.h=1;t.type="rock";m.terrain.add(t);
        }
        GameEngine h=scenario(c,m);long hk=keep(h,A).buildingId();ok(h.execute(A,GameCommand.train(hk,UnitType.WORKER)));
        ticks(h,100);eq(3,units(h,A).size());eq(1,player(h,A).reservedPopulation());
        long w=units(h,A).getFirst().unitId();ok(h.execute(A,GameCommand.move(w,new GridCell(11,8))));ticks(h,20);
        eq(4,units(h,A).size());eq(0,player(h,A).reservedPopulation());
    }
    static void towerAndDeath()throws Exception{
        GameEngine g=closeMatch(2000);long w=units(g,A).getFirst().unitId();
        long tower=construct(g,A,w,BuildingType.TOWER,new GridCell(11,8));
        long enemy=units(g,B).getFirst().unitId();
        // 敌方工人与塔的曼哈顿距离分别为 2 和 6，因此攻击最近目标。
        int hp=unit(g,enemy).hp();
        require(hp<=60,"Health bounded");
        ticks(g,100);
        require(units(g,B).stream().noneMatch(u->u.unitId()==enemy),"Tower killed nearest enemy worker");
        reject(BAD_REQUEST,g.execute(B,GameCommand.move(enemy,new GridCell(14,12))));
        require(building(g,tower).complete(),"Tower operational");
        eq(Status.IN_GAME,g.snapshot().status());
    }
    static void rejectionAtomicity()throws Exception{
        GameEngine g=standard();long w=units(g,A).getFirst().unitId(),k=keep(g,A).buildingId();
        var start=g.snapshot();
        reject(BAD_REQUEST,g.execute("unknown",GameCommand.move(w,new GridCell(10,7))));
        reject(BAD_REQUEST,g.execute(A,null));
        reject(BAD_REQUEST,g.execute(A,new GameCommand(null,w,0,null,null,null,false)));
        reject(INVALID_POSITION,g.execute(A,GameCommand.move(w,null)));
        reject(BAD_REQUEST,g.execute(A,GameCommand.train(k,null)));
        reject(BAD_REQUEST,g.previewBuild("unknown",w,BuildingType.BARRACKS,new GridCell(11,8)));
        reject(NOT_OWNER,g.execute(B,GameCommand.stop(w)));
        eq(start,g.snapshot());
        reject(COMMANDER_NOT_TRAINABLE,g.execute(A,GameCommand.train(k,UnitType.SULTAN)));
        eq(start,g.snapshot());
        eq(0,player(g,A).reservedCommanders());eq(1,player(g,A).activeCommanders());
    }
    static void isolatedNoPath()throws Exception{
        MapConfig m=map();
        for(GridCell p:Pathfinder.neighbors(new GridCell(17,17))){
            MapConfig.TerrainArea a=new MapConfig.TerrainArea();a.x=p.x();a.y=p.y();a.w=a.h=1;a.type="rock";m.terrain.add(a);
        }
        GameEngine g=scenario(config(),m);long w=units(g,A).getFirst().unitId();
        var before=g.snapshot();reject(NO_PATH,g.execute(A,GameCommand.move(w,new GridCell(17,17))));eq(before,g.snapshot());
    }
    static void sharedDepletion()throws Exception{
        MapConfig m=map();m.resources.getFirst().amount=13;
        m.initialUnits.getFirst().x=12;m.initialUnits.getFirst().y=7;
        m.initialUnits.get(2).x=13;m.initialUnits.get(2).y=6;
        GameEngine g=scenario(config(),m);long n=g.snapshot().resourceNodes().getFirst().nodeId();
        ok(g.execute(A,GameCommand.gather(units(g,A).getFirst().unitId(),n)));
        ok(g.execute(B,GameCommand.gather(units(g,B).getFirst().unitId(),n)));
        ticks(g,100);
        eq(310,res(g,A,ResourceType.WOOD));eq(303,res(g,B,ResourceType.WOOD));eq(0,g.snapshot().resourceNodes().getFirst().remaining());
        eq(UnitState.IDLE,units(g,A).getFirst().state());eq(UnitState.IDLE,units(g,B).getFirst().state());
    }
    static void jsonAndDeterminism()throws Exception{
        GameEngine a=standard(),b=standard();
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
        var c=GameCommand.move(units(a,A).getFirst().unitId(),new GridCell(15,12));
        eq(c,mapper.readValue(mapper.writeValueAsBytes(c),GameCommand.class));
        eq(a.execute(A,c),b.execute(A,c));
        for(int i=0;i<300;i++)eq(a.advanceTick(),b.advanceTick());
        eq(a.snapshot(),mapper.readValue(mapper.writeValueAsBytes(a.snapshot()),GameSnapshot.class));
        ok(a.execute(A,GameCommand.surrender()));a.advanceTick();
        eq(a.snapshot(),mapper.readValue(mapper.writeValueAsBytes(a.snapshot()),GameSnapshot.class));
    }
    static void keepPriorityAndMixedForfeit()throws Exception{
        GameEngine g=closeMatch(30);long kb=keep(g,B).buildingId();
        ticks(g,20);
        long u=commander(g,A);ok(g.execute(A,GameCommand.move(u,new GridCell(16,6))));untilIdle(g,u);
        ok(g.execute(A,GameCommand.surrender()));ok(g.execute(A,GameCommand.attack(u,kb)));
        g.advanceTick();eq(A,g.snapshot().outcome().winnerPlayerId());eq(EndReason.KEEP_DESTROYED,g.snapshot().outcome().resultReason());
        GameEngine h=standard();ok(h.execute(A,GameCommand.surrender()));ok(h.disconnectTimeout(B));h.advanceTick();
        eq(null,h.snapshot().outcome().winnerPlayerId());eq(EndReason.DRAW_MIXED_FORFEIT,h.snapshot().outcome().resultReason());
    }
    static void destroyedQueueAndCommander()throws Exception{
        GameConfig c=config();c.startingResources.put("food",10000);c.startingResources.put("gold",10000);
        c.buildings.get("barracks").hp=30;
        c.units.get("sultan").trainingTimeSeconds=1;c.units.get("emperor").trainingTimeSeconds=1;
        c.units.get("emperor").hp=30;c.units.get("swordsman").trainingTimeSeconds=500;
        MapConfig m=map();m.initialBuildings.get(1).x=14;m.initialBuildings.get(1).y=7;
        m.initialUnits.get(2).x=13;m.initialUnits.get(2).y=8;m.initialUnits.get(3).x=15;m.initialUnits.get(3).y=10;
        m.initialCommanders.get(1).x=15;m.initialCommanders.get(1).y=6;
        GameEngine g=scenario(c,m);
        long b=construct(g,B,units(g,B).getFirst().unitId(),BuildingType.BARRACKS,new GridCell(12,10));
        ok(g.execute(B,GameCommand.train(b,UnitType.SWORDSMAN)));eq(1,player(g,B).reservedPopulation());
        int food=res(g,B,ResourceType.FOOD);
        ticks(g,20);long attacker=commander(g,A);
        ok(g.execute(A,GameCommand.attack(attacker,b)));ticks(g,400);
        require(g.snapshot().buildings().stream().noneMatch(x->x.buildingId()==b),"Building destroyed");
        eq(0,player(g,B).reservedPopulation());eq(food,res(g,B,ResourceType.FOOD));
        ticks(g,20);
        long emperor=commander(g,B);ok(g.execute(A,GameCommand.attack(attacker,emperor)));ticks(g,400);
        eq(Status.IN_GAME,g.snapshot().status());eq(0,player(g,B).activeCommanders());
        reject(COMMANDER_NOT_TRAINABLE,g.execute(B,GameCommand.train(keep(g,B).buildingId(),UnitType.EMPEROR)));
    }
    static void dynamicBlockAndResume()throws Exception{
        GameEngine g=standard();long w=units(g,A).getFirst().unitId(),w2=units(g,A).stream().filter(u->u.type()==UnitType.WORKER).toList().getLast().unitId();
        ok(g.execute(A,GameCommand.move(w,new GridCell(15,8))));
        ok(g.execute(A,GameCommand.build(w2,BuildingType.WALL,new GridCell(12,8))));
        ticks(g,300);eq(new GridCell(15,8),unit(g,w).position());
        require(g.snapshot().units().stream().map(Unit::position).distinct().count()==g.snapshot().units().size(),"No collision");
    }
    static void rangeAndArtillery()throws Exception{
        GameConfig c=config();for(String r:c.startingResources.keySet())c.startingResources.put(r,10000);
        GameEngine g=scenario(c,map());
        long aw=units(g,A).getFirst().unitId(),bw=units(g,B).getFirst().unitId();
        long stable=construct(g,A,aw,BuildingType.STABLE,new GridCell(11,8));
        long barracks=construct(g,B,bw,BuildingType.BARRACKS,new GridCell(146,150));
        ok(g.execute(A,GameCommand.train(stable,UnitType.HORSE_ARCHER)));
        ok(g.execute(B,GameCommand.train(barracks,UnitType.ARCHER)));ticks(g,240);
        Unit horse=units(g,A).stream().filter(u->u.type()==UnitType.HORSE_ARCHER).findFirst().orElseThrow();
        Unit archer=units(g,B).stream().filter(u->u.type()==UnitType.ARCHER).findFirst().orElseThrow();
        require(horse.moveSpeed()>archer.moveSpeed(),"Horse Archer faster");
        long workshop=construct(g,A,aw,BuildingType.SIEGE_WORKSHOP,new GridCell(15,9));
        ok(g.execute(A,GameCommand.train(workshop,UnitType.ARTILLERY)));ticks(g,400);
        Unit artillery=units(g,A).stream().filter(u->u.type()==UnitType.ARTILLERY).findFirst().orElseThrow();
        require(artillery.moveSpeed()<archer.moveSpeed(),"Artillery slower");
        long target=keep(g,B).buildingId();
        ok(g.execute(A,GameCommand.move(artillery.unitId(),new GridCell(144,150))));untilIdle(g,artillery.unitId());
        int hp=building(g,target).hp();ok(g.execute(A,GameCommand.attack(artillery.unitId(),target)));g.advanceTick();
        eq(hp-artillery.attack(),building(g,target).hp());
        ticks(g,artillery.attackCooldownTicks()-1);eq(hp-artillery.attack(),building(g,target).hp());
        g.advanceTick();eq(hp-2*artillery.attack(),building(g,target).hp());
        ok(g.execute(A,GameCommand.stop(artillery.unitId()))); // 避免远距离测试期间持续攻城提前结束比赛。
        // 验证弓箭手在合法射程内射击，而不是移动到近战距离。
        ok(g.execute(B,GameCommand.move(archer.unitId(),new GridCell(14,8))));untilIdle(g,archer.unitId());
        long enemy=units(g,A).stream().filter(u->u.type()==UnitType.WORKER).min(Comparator.comparingInt(u->u.position().distance(new GridCell(14,8)))).orElseThrow().unitId();
        int distance=unit(g,archer.unitId()).position().distance(unit(g,enemy).position());
        require(distance>1&&distance<=archer.range(),"Ranged target within range");
        int before=unit(g,enemy).hp();ok(g.execute(B,GameCommand.attack(archer.unitId(),enemy)));g.advanceTick();
        eq(before-archer.attack(),unit(g,enemy).hp());
    }
    static void resumeContract() throws Exception {
        GameEngine g=standard(); long w=units(g,A).getFirst().unitId();
        long w2=units(g,A).stream().filter(u->u.type()==UnitType.WORKER).toList().getLast().unitId();
        var r=g.execute(A,GameCommand.build(w,BuildingType.BARRACKS,new GridCell(11,8)));ok(r);
        long b=r.entityId();ticks(g,80);ok(g.execute(A,GameCommand.stop(w)));
        var before=g.snapshot();
        reject(NOT_OWNER,g.execute(B,GameCommand.resume(units(g,B).getFirst().unitId(),b)));
        reject(BAD_REQUEST,g.execute(A,GameCommand.resume(commander(g,A),b)));
        reject(INVALID_STATE,g.execute(A,GameCommand.resume(w2,keep(g,A).buildingId())));
        reject(BAD_REQUEST,g.execute(A,GameCommand.resume(w2,999999)));
        eq(before,g.snapshot());
        int progress=building(g,b).buildTicks();require(progress>0,"Partial progress");
        int wood=res(g,A,ResourceType.WOOD),stone=res(g,A,ResourceType.STONE);
        ok(g.execute(A,GameCommand.resume(w2,b)));
        eq(progress,building(g,b).buildTicks());eq(wood,res(g,A,ResourceType.WOOD));eq(stone,res(g,A,ResourceType.STONE));
        var resumed=g.snapshot();reject(INVALID_STATE,g.execute(A,GameCommand.resume(w,b)));eq(resumed,g.snapshot());
        untilIdle(g,w2);require(building(g,b).complete(),"Resumed building complete");
    }
    static void resumeUnreachable() throws Exception {
        MapConfig m=map();
        for(GridCell pos:List.of(new GridCell(7,10),new GridCell(9,10),new GridCell(8,11))){
            MapConfig.TerrainArea rock=new MapConfig.TerrainArea();
            rock.x=pos.x();rock.y=pos.y();rock.w=rock.h=1;rock.type="rock";m.terrain.add(rock);
        }
        GameEngine g=scenario(config(),m);
        long w=units(g,A).getFirst().unitId();
        long w2=units(g,A).stream().filter(u->u.type()==UnitType.WORKER).toList().getLast().unitId();
        var r=g.execute(A,GameCommand.build(w,BuildingType.BARRACKS,new GridCell(11,8)));ok(r);
        ticks(g,80);ok(g.execute(A,GameCommand.stop(w)));
        var before=g.snapshot();
        reject(NO_PATH,g.execute(A,GameCommand.resume(w2,r.entityId())));
        eq(before,g.snapshot());
    }
    static void configAndMapContract() throws Exception {
        var mapper=new com.fasterxml.jackson.databind.ObjectMapper();
        GameConfig cfg=config();
        eq("1.4",cfg.version);eq(200,cfg.maxPopulation);eq(36000,cfg.maxMatchTicks);
        eq(5,cfg.workerGatherIntervalSeconds);eq(10,cfg.workerGatherAmount);
        eq(List.of("worker"),cfg.buildings.get("keep").trains);
        eq(null,cfg.units.get("sultan").trainingBuilding);
        MapConfig m=map();
        // 每类资源只保留一对镜像节点；不限制固定数量。
        List<MapConfig.ResourceNode> selected=new ArrayList<>();
        Set<String> kinds=new HashSet<>();
        for(var r:m.resources)if(kinds.add(r.type)){
            selected.add(r);selected.add(m.resources.stream().filter(q->q.x==159-r.x&&q.y==159-r.y).findFirst().orElseThrow());
        }
        m.resources=selected;
        eq(10,ConfigLoader.loadMap(new java.io.ByteArrayInputStream(mapper.writeValueAsBytes(m))).resources.size());
        m.resources.getFirst().amount++;
        boolean rejected=false;try{ConfigLoader.loadMap(new java.io.ByteArrayInputStream(mapper.writeValueAsBytes(m)));}catch(IllegalArgumentException ex){rejected=true;}
        require(rejected,"Asymmetric resource stock must be rejected");
    }
    static void mixedForfeitOrder() throws Exception {
        for(boolean reverse:new boolean[]{false,true}){
            GameEngine g=standard();
            if(reverse){ok(g.disconnectTimeout(B));ok(g.execute(A,GameCommand.surrender()));}
            else{ok(g.execute(A,GameCommand.surrender()));ok(g.disconnectTimeout(B));}
            eq(null,g.snapshot().outcome());
            var update=g.advanceTick();
            eq(EndReason.DRAW_MIXED_FORFEIT,g.snapshot().outcome().resultReason());
            eq(null,g.snapshot().outcome().winnerPlayerId());
            eq(1L,update.events().stream().filter(e->e.type()==GameEvent.Type.GAME_OVER).count());
            var frozen=g.snapshot();eq(List.of(),g.advanceTick().events());eq(frozen,g.snapshot());
        }
    }
    static void sameFaction() throws Exception {
        GameEngine g=GameEngine.createDefault("mirror",new GameEngine.PlayerSpec(A,1,FactionType.OTTOMAN),new GameEngine.PlayerSpec(B,2,FactionType.OTTOMAN));
        eq(UnitType.SULTAN,unit(g,commander(g,A)).type());eq(UnitType.SULTAN,unit(g,commander(g,B)).type());
        var before=g.snapshot();
        reject(NOT_OWNER,g.execute(A,GameCommand.move(commander(g,B),new GridCell(10,7))));
        reject(NOT_OWNER,g.execute(A,GameCommand.train(keep(g,B).buildingId(),UnitType.WORKER)));
        eq(before,g.snapshot());ok(g.execute(A,GameCommand.attack(commander(g,A),commander(g,B))));
    }
    public static void main(String[] args)throws Exception{
        passed=0;failed=0;evidence.clear();
        check("Initialization, fixed 20Hz/10Hz cadence and immutable snapshots",GameLogicChecks::initial);
        check("Terrain overlay, 180-degree symmetry, bridge and shortest path",GameLogicChecks::terrainAndPath);
        check("Move speed, bounds, ownership, obstacles and group movement",GameLogicChecks::movement);
        check("Five resources, 5-second gathering cycle and partial depletion",GameLogicChecks::gather);
        check("Placement, atomic debit, pause/resume, overlap and building limit",GameLogicChecks::construction);
        check("Worker timing, queue, commander uniqueness and training validation",GameLogicChecks::training);
        check("Attack damage/cooldown, enemy target, Keep destruction and freeze",GameLogicChecks::combat);
        check("Simultaneous Keep destruction",GameLogicChecks::simultaneousKeep);
        check("Surrender, disconnect timeout, draw and 36,000 tick limit",GameLogicChecks::drawAndTimeout);
        check("Exclusive units and optional gate permission/collision",GameLogicChecks::factionsAndGate);
        check("Population 199+1 reservation, 200 cap and blocked spawning",GameLogicChecks::populationAndBlockedSpawn);
        check("Tower targeting, lethal damage and dead entity rejection",GameLogicChecks::towerAndDeath);
        check("Rejected commands are atomic and commander snapshot fields",GameLogicChecks::rejectionAtomicity);
        check("Unreachable walkable target returns NO_PATH",GameLogicChecks::isolatedNoPath);
        check("Two players exhaust one resource without double credit",GameLogicChecks::sharedDepletion);
        check("Jackson roundtrip and deterministic replay",GameLogicChecks::jsonAndDeterminism);
        check("Keep priority and mixed forfeit policy",GameLogicChecks::keepPriorityAndMixedForfeit);
        check("Building destruction releases queue; commander death forbids retraining",GameLogicChecks::destroyedQueueAndCommander);
        check("Dynamic blocker reroute",GameLogicChecks::dynamicBlockAndResume);
        check("Faction ranged units and artillery range, exact damage and cooldown",GameLogicChecks::rangeAndArtillery);
        check("RESUME_BUILD validated and atomic",GameLogicChecks::resumeContract);
        check("Unreachable RESUME_BUILD is atomic",GameLogicChecks::resumeUnreachable);
        check("V1.4 config and variable mirrored resource count",GameLogicChecks::configAndMapContract);
        check("Mixed forfeit order and state freeze",GameLogicChecks::mixedForfeitOrder);
        check("Same faction ownership",GameLogicChecks::sameFaction);
        System.out.println("TOTAL: "+passed+" PASSED, "+failed+" FAILED");
        if(failed>0)throw new AssertionError("Failed checks: "+failed);
    }
}
