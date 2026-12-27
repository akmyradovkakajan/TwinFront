package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import java.util.*;
import java.util.concurrent.*;
import static com.twinfront.shared.game.CommandResult.Code.*;

/** 第4项专项验收；JUnit 与独立执行入口共用同一套断言。正式 Shared 文件不修改。 */
public final class Task04UnitTrainingChecks {
    private static final String A="a", B="b";
    @FunctionalInterface interface Check { void run() throws Exception; }
    private static void eq(Object expected,Object actual) {
        if(!Objects.equals(expected,actual))throw new AssertionError("expected="+expected+" actual="+actual);
    }
    private static void require(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static GameConfig config() throws Exception {return ConfigLoader.loadGameConfigFromResource("config/game-config.json");}
    private static MapConfig map() throws Exception {return ConfigLoader.loadMapFromResource("maps/task03-scenario.json");}
    private static GameConfig funded() throws Exception {var c=config();c.startingResources.replaceAll((k,v)->10000);return c;}
    private static GameEngine scenario(GameConfig c,MapConfig m,FactionType a,FactionType b){
        return new GameEngine("task04-test",c,m,"test-only",new GameEngine.PlayerSpec(A,1,a),new GameEngine.PlayerSpec(B,2,b));
    }
    private static GameEngine scenario(GameConfig c,MapConfig m){return scenario(c,m,FactionType.OTTOMAN,FactionType.BYZANTINE);}
    private static GameEngine official(FactionType a,FactionType b)throws Exception{
        return GameEngine.createDefault("task04",new GameEngine.PlayerSpec(A,1,a),new GameEngine.PlayerSpec(B,2,b));
    }
    private static Player player(GameEngine g,String id){return g.snapshot().players().stream().filter(p->p.playerId().equals(id)).findFirst().orElseThrow();}
    private static List<Unit> units(GameEngine g,String id){return g.snapshot().units().stream().filter(u->u.ownerPlayerId().equals(id)).toList();}
    private static Unit unit(GameEngine g,long id){return g.snapshot().units().stream().filter(u->u.unitId()==id).findFirst().orElseThrow();}
    private static long worker(GameEngine g,String id){return units(g,id).stream().filter(u->u.type()==UnitType.WORKER).findFirst().orElseThrow().unitId();}
    private static long commander(GameEngine g,String id){return units(g,id).stream().filter(u->u.type()==UnitType.SULTAN||u.type()==UnitType.EMPEROR).findFirst().orElseThrow().unitId();}
    private static Building building(GameEngine g,long id){return g.snapshot().buildings().stream().filter(b->b.buildingId()==id).findFirst().orElseThrow();}
    private static long keep(GameEngine g,String id){return g.snapshot().buildings().stream().filter(b->b.ownerPlayerId().equals(id)&&b.type()==BuildingType.KEEP).findFirst().orElseThrow().buildingId();}
    private static int balance(GameEngine g,String id,ResourceType r){return player(g,id).resources().get(r);}
    private static void ok(CommandResult r){require(r.accepted(),r.toString());eq(OK,r.code());}
    private static void reject(GameEngine g,String id,GameCommand cmd,CommandResult.Code code){
        var before=g.snapshot();var result=g.execute(id,cmd);eq(code,result.code());require(!result.accepted(),"Must reject");eq(before,g.snapshot());
    }
    private static List<GameEvent> ticks(GameEngine g,int n){
        List<GameEvent> events=new ArrayList<>();for(int i=0;i<n;i++)events.addAll(g.advanceTick().events());return events;
    }
    private static void idle(GameEngine g,long id){
        for(int i=0;i<4000;i++){if(unit(g,id).state()==UnitState.IDLE)return;g.advanceTick();}
        throw new AssertionError("Unit did not become idle");
    }
    private static long build(GameEngine g,String owner,BuildingType type,GridCell pos){
        long w=worker(g,owner);var r=g.execute(owner,GameCommand.build(w,type,pos));ok(r);idle(g,w);
        require(building(g,r.entityId()).complete(),"Building not completed");return r.entityId();
    }
    private static void stats(Unit u,UnitConfig c,int tickMs){
        eq(c.hp,u.hp());eq(c.hp,u.maxHp());eq(c.attack,u.attack());eq(c.attackRange,u.range());eq(c.moveSpeed,u.moveSpeed());
        eq((c.attackCooldownMs+tickMs-1)/tickMs,u.attackCooldownTicks());eq(0,u.cooldownRemainingTicks());
    }
    private static void cost(Map<ResourceType,Integer> before,Map<String,Integer> price,Player after){
        for(var r:ResourceType.values())eq(before.get(r)-price.getOrDefault(r.json(),0),after.resources().get(r));
    }
    // 数值来自 SRS 7.3，不以引擎运行结果作为预期值。
    static void baselineAttributes()throws Exception{
        var c=config();
        record Expected(UnitType type,int hp,int speed,int attack,int range,int cooldown,int seconds,String source,Map<String,Integer> cost){}
        for(var e:List.of(
                new Expected(UnitType.WORKER,60,2,0,0,0,6,"keep",Map.of("food",50)),
                new Expected(UnitType.SWORDSMAN,150,2,20,1,1000,8,"barracks",Map.of("food",50)),
                new Expected(UnitType.ARCHER,90,2,15,5,1500,10,"barracks",Map.of("food",60,"wood",30)),
                new Expected(UnitType.HORSE_ARCHER,120,3,15,5,1500,10,"stable",Map.of("food",65,"wood",30,"gold",20)),
                new Expected(UnitType.ARTILLERY,180,1,60,8,4000,18,"siegeWorkshop",Map.of("wood",100,"iron",60,"gold",40)),
                new Expected(UnitType.SULTAN,300,2,30,1,1000,0,null,Map.of()),
                new Expected(UnitType.EMPEROR,300,2,30,1,1000,0,null,Map.of()))){
            var u=c.units.get(e.type.json());eq(e.hp,u.hp);eq(e.speed,u.moveSpeed);eq(e.attack,u.attack);eq(e.range,u.attackRange);
            eq(e.cooldown,u.attackCooldownMs);eq(e.seconds,u.trainingTimeSeconds);eq(e.source,u.trainingBuilding);eq(1,u.populationCost);
            eq(e.source!=null,u.trainable);
            for(var r:ResourceType.values())eq(e.cost.getOrDefault(r.json(),0),u.cost.getOrDefault(r.json(),0));
        }
        eq(7,c.units.size());eq(200,c.maxPopulation);eq(5,c.maxTrainingQueue);
    }
    static void initialFactionAndCommander()throws Exception{
        var c=config();
        for(var a:FactionType.values())for(var b:FactionType.values()){
            var g=official(a,b);
            for(var p:g.snapshot().players()){
                eq(3,p.activePopulation());eq(0,p.reservedPopulation());eq(1,p.activeCommanders());eq(0,p.reservedCommanders());
                eq(2L,units(g,p.playerId()).stream().filter(u->u.type()==UnitType.WORKER).count());
                eq(p.factionId()==FactionType.OTTOMAN?UnitType.SULTAN:UnitType.EMPEROR,unit(g,commander(g,p.playerId())).type());
                for(var u:units(g,p.playerId())){eq(p.factionId(),u.factionId());stats(u,c.units.get(u.type().json()),c.tickMs);}
                for(var r:ResourceType.values())eq(c.startingResources.get(r.json()),p.resources().get(r));
            }
            eq(6L,g.snapshot().units().stream().map(Unit::position).distinct().count());
        }
    }
    static void allLegalTrainingAndExactTicks()throws Exception{
        var c=config();
        for(var f:FactionType.values())for(var t:List.of(UnitType.WORKER,UnitType.SWORDSMAN, f==FactionType.OTTOMAN?UnitType.HORSE_ARCHER:UnitType.ARCHER,UnitType.ARTILLERY)){
            var g=scenario(funded(),map(),f,f);var u=c.units.get(t.json());
            long source=t==UnitType.WORKER?keep(g,A):build(g,A,BuildingType.from(u.trainingBuilding),new GridCell(11,8));
            var before=player(g,A).resources();var enemy=player(g,B);int active=player(g,A).activePopulation();
            ok(g.execute(A,GameCommand.train(source,t)));
            eq(active,player(g,A).activePopulation());eq(1,player(g,A).reservedPopulation());cost(before,u.cost,player(g,A));
            eq(new Training(t,u.trainingTimeSeconds*c.tickRate,1),building(g,source).trainingQueue().getFirst());
            require(ticks(g,u.trainingTimeSeconds*c.tickRate-1).stream().noneMatch(e->e.type()==GameEvent.Type.UNIT_TRAINED),"Early birth");
            eq(1,building(g,source).trainingQueue().getFirst().remainingTicks());eq(active,player(g,A).activePopulation());
            var results=ticks(g,1);var births=results.stream().filter(e->e.type()==GameEvent.Type.UNIT_TRAINED).toList();eq(1,births.size());
            var born=unit(g,births.getFirst().entityId());eq(t,born.type());eq(A,born.ownerPlayerId());eq(f,born.factionId());stats(born,u,c.tickMs);
            eq(active+1,player(g,A).activePopulation());eq(0,player(g,A).reservedPopulation());cost(before,u.cost,player(g,A));eq(enemy,player(g,B));
            var building=building(g,source);var p=born.position();var q=building.footprintTopLeft();
            int distance=Math.max(0,Math.max(q.x()-p.x(),p.x()-(q.x()+building.footprintW()-1)))+Math.max(0,Math.max(q.y()-p.y(),p.y()-(q.y()+building.footprintH()-1)));
            eq(1,distance);eq((long)g.snapshot().units().size(),g.snapshot().units().stream().map(Unit::position).distinct().count());
        }
    }
    static void invalidFactionAndTrainingSource()throws Exception{
        for(var f:FactionType.values()){
            var g=scenario(funded(),map(),f,f);
            long k=keep(g,A),b=build(g,A,BuildingType.BARRACKS,new GridCell(11,8)),s=build(g,A,BuildingType.STABLE,new GridCell(15,9));
            long w=build(g,A,BuildingType.SIEGE_WORKSHOP,new GridCell(11,12));
            for(var type:List.of(UnitType.WORKER,UnitType.SWORDSMAN,UnitType.HORSE_ARCHER,UnitType.ARCHER,UnitType.ARTILLERY)){
                for(long id:new long[]{k,b,s,w}){
                    var cfg=config().units.get(type.json());
                    if(!cfg.faction.equals("BOTH")&&!cfg.faction.equals(f.name()))reject(g,A,GameCommand.train(id,type),INVALID_FACTION);
                    else if(!cfg.trainingBuilding.equals(building(g,id).type().json()))reject(g,A,GameCommand.train(id,type),BAD_REQUEST);
                }
            }
        }
    }
    static void fifoAndQueueSnapshot()throws Exception{
        var g=scenario(funded(),map(),FactionType.BYZANTINE,FactionType.OTTOMAN);
        long b=build(g,A,BuildingType.BARRACKS,new GridCell(11,8));
        ok(g.execute(A,GameCommand.train(b,UnitType.SWORDSMAN)));ok(g.execute(A,GameCommand.train(b,UnitType.ARCHER)));
        var old=g.snapshot();eq(List.of(new Training(UnitType.SWORDSMAN,160,1),new Training(UnitType.ARCHER,200,1)),building(g,b).trainingQueue());
        ticks(g,159);eq(List.of(new Training(UnitType.SWORDSMAN,1,1),new Training(UnitType.ARCHER,200,1)),building(g,b).trainingQueue());
        ticks(g,1);eq(List.of(new Training(UnitType.ARCHER,200,1)),building(g,b).trainingQueue());eq(1,player(g,A).reservedPopulation());
        ticks(g,199);eq(1,building(g,b).trainingQueue().getFirst().remainingTicks());ticks(g,1);
        eq(5,player(g,A).activePopulation());eq(0,player(g,A).reservedPopulation());
        var oldQueue=old.buildings().stream().filter(x->x.buildingId()==b).findFirst().orElseThrow().trainingQueue();
        eq(160,oldQueue.getFirst().remainingTicks());
        try{oldQueue.clear();throw new AssertionError("Mutable queue");}catch(UnsupportedOperationException expected){}
    }
    static void fivePerBuildingAndParallelQueues()throws Exception{
        var g=scenario(funded(),map());long k=keep(g,A),b=build(g,A,BuildingType.BARRACKS,new GridCell(11,8));
        for(int i=0;i<5;i++){ok(g.execute(A,GameCommand.train(k,UnitType.WORKER)));ok(g.execute(A,GameCommand.train(b,UnitType.SWORDSMAN)));}
        eq(10,player(g,A).reservedPopulation());reject(g,A,GameCommand.train(k,UnitType.WORKER),QUEUE_FULL);
        reject(g,A,GameCommand.train(b,UnitType.SWORDSMAN),QUEUE_FULL);
        ticks(g,120);eq(4,building(g,k).trainingQueue().size());eq(40,building(g,b).trainingQueue().getFirst().remainingTicks());
        ok(g.execute(A,GameCommand.train(k,UnitType.WORKER)));eq(10,player(g,A).reservedPopulation());
        eq(0,player(g,B).reservedPopulation());
    }
    static void exactCostAndOneShort()throws Exception{
        for(var t:List.of(UnitType.WORKER,UnitType.SWORDSMAN,UnitType.ARCHER,UnitType.HORSE_ARCHER,UnitType.ARTILLERY)){
            var base=config();var u=base.units.get(t.json());var b=base.buildings.get(u.trainingBuilding);
            for(var r:ResourceType.values()){
                int required=u.cost.getOrDefault(r.json(),0);if(required==0)continue;
                for(int shortBy=0;shortBy<=1;shortBy++){
                    var c=funded();int constructionCost=t==UnitType.WORKER?0:b.cost.getOrDefault(r.json(),0);
                    c.startingResources.put(r.json(),constructionCost+required-shortBy);
                    var g=scenario(c,map(),t==UnitType.ARCHER?FactionType.BYZANTINE:FactionType.OTTOMAN,FactionType.BYZANTINE);long id=t==UnitType.WORKER?keep(g,A):build(g,A,BuildingType.from(u.trainingBuilding),new GridCell(11,8));
                    if(shortBy==1)reject(g,A,GameCommand.train(id,t),INSUFFICIENT_RESOURCE);
                    else {ok(g.execute(A,GameCommand.train(id,t)));eq(0,balance(g,A,r));eq(1,player(g,A).reservedPopulation());}
                }
            }
        }
    }
    static void ownershipAndUnfinished()throws Exception{
        var g=scenario(funded(),map(),FactionType.OTTOMAN,FactionType.OTTOMAN);
        long k=keep(g,A);reject(g,B,GameCommand.train(k,UnitType.WORKER),NOT_OWNER);
        reject(g,"unknown",GameCommand.train(k,UnitType.WORKER),BAD_REQUEST);
        reject(g,A,GameCommand.train(Long.MAX_VALUE,UnitType.WORKER),BAD_REQUEST);
        reject(g,A,GameCommand.train(worker(g,A),UnitType.WORKER),BAD_REQUEST);
        reject(g,A,GameCommand.train(k,null),BAD_REQUEST);
        var r=g.execute(A,GameCommand.build(worker(g,A),BuildingType.BARRACKS,new GridCell(11,8)));ok(r);
        reject(g,A,GameCommand.train(r.entityId(),UnitType.SWORDSMAN),INVALID_STATE);
        idle(g,worker(g,A));ok(g.execute(A,GameCommand.train(r.entityId(),UnitType.SWORDSMAN)));
    }
    static void concurrentQueueRequests()throws Exception{
        var g=scenario(funded(),map());long k=keep(g,A);int food=balance(g,A,ResourceType.FOOD);
        var start=new CountDownLatch(1);try(var pool=Executors.newFixedThreadPool(12)){
            List<Future<CommandResult>> calls=new ArrayList<>();
            for(int i=0;i<12;i++)calls.add(pool.submit(()->{start.await();return g.execute(A,GameCommand.train(k,UnitType.WORKER));}));
            start.countDown();int accepted=0;
            for(var call:calls){var r=call.get(10,TimeUnit.SECONDS);if(r.accepted())accepted++;else eq(QUEUE_FULL,r.code());}
            eq(5,accepted);
        }
        eq(5,player(g,A).reservedPopulation());eq(food-250,balance(g,A,ResourceType.FOOD));eq(5,building(g,k).trainingQueue().size());
    }
    static void capAcrossTrainingBuildings()throws Exception{
        var c=funded();c.startingResources.put("food",100000);c.units.get("worker").trainingTimeSeconds=1;c.units.get("worker").moveSpeed=20;
        var g=scenario(c,map());long k=keep(g,A),b=build(g,A,BuildingType.BARRACKS,new GridCell(11,8));
        for(int i=0;i<196;i++){
            ok(g.execute(A,GameCommand.train(k,UnitType.WORKER)));ticks(g,20);
            var last=units(g,A).getLast();eq(4+i,player(g,A).activePopulation());
            ok(g.execute(A,GameCommand.move(last.unitId(),new GridCell(35+i%20,2+i/20))));idle(g,last.unitId());
        }
        eq(199,player(g,A).activePopulation());ok(g.execute(A,GameCommand.train(k,UnitType.WORKER)));
        eq(1,player(g,A).reservedPopulation());reject(g,A,GameCommand.train(b,UnitType.SWORDSMAN),POPULATION_LIMIT);
        ticks(g,20);eq(200,player(g,A).activePopulation());eq(0,player(g,A).reservedPopulation());
        reject(g,A,GameCommand.train(k,UnitType.WORKER),POPULATION_LIMIT);ok(g.execute(B,GameCommand.train(keep(g,B),UnitType.WORKER)));
    }
    static void blockedSpawnKeepsFifoAndCost()throws Exception{
        var m=map();
        for(int x=7;x<=9;x++)for(int y:new int[]{6,10})if(x!=8)rock(m,x,y);
        for(int y=7;y<=9;y++)for(int x:new int[]{6,10})if(!(x==10&&y==8))rock(m,x,y);
        var g=scenario(funded(),m);long k=keep(g,A);int food=balance(g,A,ResourceType.FOOD);
        ok(g.execute(A,GameCommand.train(k,UnitType.WORKER)));ok(g.execute(A,GameCommand.train(k,UnitType.WORKER)));
        require(ticks(g,300).stream().noneMatch(e->e.type()==GameEvent.Type.UNIT_TRAINED),"Blocked birth");
        eq(List.of(new Training(UnitType.WORKER,0,1),new Training(UnitType.WORKER,120,1)),building(g,k).trainingQueue());
        eq(3,player(g,A).activePopulation());eq(2,player(g,A).reservedPopulation());eq(food-100,balance(g,A,ResourceType.FOOD));
        ok(g.execute(A,GameCommand.move(worker(g,A),new GridCell(11,8))));var events=ticks(g,10);
        eq(1L,events.stream().filter(e->e.type()==GameEvent.Type.UNIT_TRAINED).count());eq(4,player(g,A).activePopulation());
        eq(List.of(new Training(UnitType.WORKER,120,1)),building(g,k).trainingQueue());eq(food-100,balance(g,A,ResourceType.FOOD));
    }
    static void openGateIsNotFreeSpawnCell()throws Exception{
        var m=map();
        for(int x=7;x<=9;x++)for(int y:new int[]{6,10})if(x!=8)rock(m,x,y);
        for(int y=7;y<=9;y++)for(int x:new int[]{6,10})if(!(x==10&&(y==7||y==8)))rock(m,x,y);
        var g=scenario(funded(),m);long k=keep(g,A);
        long gate=build(g,A,BuildingType.GATE,new GridCell(10,7));
        ok(g.execute(A,GameCommand.gate(gate,true)));
        ok(g.execute(A,GameCommand.train(k,UnitType.WORKER)));ticks(g,120);
        eq(3,player(g,A).activePopulation());eq(1,player(g,A).reservedPopulation());
        eq(0,building(g,k).trainingQueue().getFirst().remainingTicks());
        ok(g.execute(A,GameCommand.move(worker(g,A),new GridCell(11,8))));ticks(g,10);
        eq(4,player(g,A).activePopulation());eq(0,player(g,A).reservedPopulation());
        require(g.snapshot().units().stream().noneMatch(u->u.position().equals(new GridCell(10,7))),"Spawn on gate footprint");
    }
    private static void rock(MapConfig m,int x,int y){var a=new MapConfig.TerrainArea();a.x=x;a.y=y;a.w=a.h=1;a.type="rock";m.terrain.add(a);}
    static void deathReleasesPopulationAndDestroyedQueue()throws Exception{
        var c=funded();c.buildings.get("barracks").hp=30;c.units.get("swordsman").trainingTimeSeconds=500;c.units.get("emperor").hp=30;
        var m=map();m.initialBuildings.get(1).x=14;m.initialBuildings.get(1).y=7;
        m.initialUnits.get(2).x=13;m.initialUnits.get(2).y=8;m.initialUnits.get(3).x=15;m.initialUnits.get(3).y=10;
        m.initialCommanders.get(1).x=15;m.initialCommanders.get(1).y=6;
        var g=scenario(c,m);long b=build(g,B,BuildingType.BARRACKS,new GridCell(12,10));
        for(int i=0;i<3;i++)ok(g.execute(B,GameCommand.train(b,UnitType.SWORDSMAN)));
        int food=balance(g,B,ResourceType.FOOD);eq(3,player(g,B).reservedPopulation());
        long attacker=commander(g,A);ok(g.execute(A,GameCommand.attack(attacker,b)));
        var kill=ticks(g,400);eq(1L,kill.stream().filter(e->e.type()==GameEvent.Type.BUILDING_DESTROYED&&e.entityId()==b).count());
        eq(0,player(g,B).reservedPopulation());eq(food,balance(g,B,ResourceType.FOOD));reject(g,B,GameCommand.train(b,UnitType.SWORDSMAN),BAD_REQUEST);
        long enemy=commander(g,B);GridCell formerPosition=unit(g,enemy).position();ok(g.execute(A,GameCommand.attack(attacker,enemy)));
        var dead=ticks(g,400);eq(1L,dead.stream().filter(e->e.type()==GameEvent.Type.UNIT_DIED&&e.entityId()==enemy).count());
        eq(2,player(g,B).activePopulation());eq(0,player(g,B).activeCommanders());eq(Status.IN_GAME,g.snapshot().status());
        ok(g.execute(A,GameCommand.move(attacker,formerPosition)));idle(g,attacker);eq(formerPosition,unit(g,attacker).position());
        reject(g,B,GameCommand.train(keep(g,B),UnitType.EMPEROR),COMMANDER_NOT_TRAINABLE);
        ok(g.execute(B,GameCommand.train(keep(g,B),UnitType.WORKER)));ticks(g,120);eq(3,player(g,B).activePopulation());eq(0,player(g,B).activeCommanders());
    }
    static void commanderNeverTrainable()throws Exception{
        var g=scenario(funded(),map());long k=keep(g,A),b=build(g,A,BuildingType.BARRACKS,new GridCell(11,8));
        long s=build(g,A,BuildingType.STABLE,new GridCell(15,9)),w=build(g,A,BuildingType.SIEGE_WORKSHOP,new GridCell(11,12));
        for(long id:new long[]{k,b,s,w})for(var t:List.of(UnitType.SULTAN,UnitType.EMPEROR))reject(g,A,GameCommand.train(id,t),COMMANDER_NOT_TRAINABLE);
        eq(1,player(g,A).activeCommanders());eq(0,player(g,A).reservedCommanders());
    }
    static void configIsolationAndInvalidTrainingDuration()throws Exception{
        var c=funded();var g=scenario(c,map());
        c.units.get("worker").trainingTimeSeconds=1;c.units.get("worker").hp=999;c.units.get("worker").cost.put("food",0);
        long k=keep(g,A);int start=balance(g,A,ResourceType.FOOD);ok(g.execute(A,GameCommand.train(k,UnitType.WORKER)));
        eq(120,building(g,k).trainingQueue().getFirst().remainingTicks());eq(start-50,balance(g,A,ResourceType.FOOD));ticks(g,120);eq(60,units(g,A).getLast().hp());
        for(int seconds:new int[]{0,-1,Integer.MAX_VALUE}){
            var bad=config();bad.units.get("worker").trainingTimeSeconds=seconds;
            try{scenario(bad,map());throw new AssertionError("Invalid duration accepted");}catch(IllegalArgumentException expected){}
        }
        var bad=config();bad.units.get("worker").populationCost=0;
        try{scenario(bad,map());throw new AssertionError("Invalid population cost accepted");}catch(IllegalArgumentException expected){}
    }
    static void matchEndReleasesReservations()throws Exception{
        var g=official(FactionType.OTTOMAN,FactionType.BYZANTINE);long k=keep(g,A);
        ok(g.execute(A,GameCommand.train(k,UnitType.WORKER)));int food=balance(g,A,ResourceType.FOOD);
        ok(g.execute(B,GameCommand.surrender()));g.advanceTick();eq(Status.FINISHED,g.snapshot().status());
        eq(0,player(g,A).reservedPopulation());eq(3,player(g,A).activePopulation());eq(food,balance(g,A,ResourceType.FOOD));
        reject(g,A,GameCommand.train(k,UnitType.WORKER),MATCH_ENDED);var state=g.snapshot();ticks(g,200);eq(state,g.snapshot());
    }
    public static void main(String[] args)throws Exception{
        Map<String,Check> tests=new LinkedHashMap<>();
        tests.put("baselineAttributes",Task04UnitTrainingChecks::baselineAttributes);
        tests.put("initialFactionAndCommander",Task04UnitTrainingChecks::initialFactionAndCommander);
        tests.put("allLegalTrainingAndExactTicks",Task04UnitTrainingChecks::allLegalTrainingAndExactTicks);
        tests.put("invalidFactionAndTrainingSource",Task04UnitTrainingChecks::invalidFactionAndTrainingSource);
        tests.put("fifoAndQueueSnapshot",Task04UnitTrainingChecks::fifoAndQueueSnapshot);
        tests.put("fivePerBuildingAndParallelQueues",Task04UnitTrainingChecks::fivePerBuildingAndParallelQueues);
        tests.put("exactCostAndOneShort",Task04UnitTrainingChecks::exactCostAndOneShort);
        tests.put("ownershipAndUnfinished",Task04UnitTrainingChecks::ownershipAndUnfinished);
        tests.put("concurrentQueueRequests",Task04UnitTrainingChecks::concurrentQueueRequests);
        tests.put("capAcrossTrainingBuildings",Task04UnitTrainingChecks::capAcrossTrainingBuildings);
        tests.put("blockedSpawnKeepsFifoAndCost",Task04UnitTrainingChecks::blockedSpawnKeepsFifoAndCost);
        tests.put("openGateIsNotFreeSpawnCell",Task04UnitTrainingChecks::openGateIsNotFreeSpawnCell);
        tests.put("deathReleasesPopulationAndDestroyedQueue",Task04UnitTrainingChecks::deathReleasesPopulationAndDestroyedQueue);
        tests.put("commanderNeverTrainable",Task04UnitTrainingChecks::commanderNeverTrainable);
        tests.put("configIsolationAndInvalidTrainingDuration",Task04UnitTrainingChecks::configIsolationAndInvalidTrainingDuration);
        tests.put("matchEndReleasesReservations",Task04UnitTrainingChecks::matchEndReleasesReservations);
        int passed=0;long start=System.nanoTime();
        for(var t:tests.entrySet()){
            try{t.getValue().run();passed++;System.out.println("PASS "+t.getKey());}
            catch(Exception|AssertionError e){System.out.println("FAIL "+t.getKey()+": "+e);e.printStackTrace(System.out);}
        }
        System.out.printf(Locale.ROOT,"TOTAL: %d PASSED, %d FAILED; %.3f seconds%n",passed,tests.size()-passed,(System.nanoTime()-start)/1e9);
        if(passed!=tests.size())throw new AssertionError("Task 04 validation failed");
    }
}
