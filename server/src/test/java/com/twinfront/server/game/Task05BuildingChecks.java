package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import java.util.*;
import java.util.concurrent.*;
import static com.twinfront.server.game.Task56Support.*;
import static com.twinfront.shared.game.CommandResult.Code.*;

/** FR-028～033、DR-02：服务器建造专项验收。 */
public final class Task05BuildingChecks {
    static void attributesAndBothFactions()throws Exception{
        var cfg=config();
        record Spec(BuildingType type,int hp,int size,int sec,int wood,int stone,int iron,int max){}
        for(var s:List.of(new Spec(BuildingType.BARRACKS,800,2,10,150,100,0,2),
                new Spec(BuildingType.WALL,500,1,3,20,10,0,-1),new Spec(BuildingType.TOWER,700,1,8,100,100,0,4),
                new Spec(BuildingType.STABLE,700,2,8,100,60,0,2),new Spec(BuildingType.SIEGE_WORKSHOP,900,2,12,140,80,40,2),
                new Spec(BuildingType.MOSQUE,700,2,8,80,80,0,1),new Spec(BuildingType.CHURCH,700,2,8,80,80,0,1),
                new Spec(BuildingType.BLACKSMITH,600,2,8,60,40,20,1),new Spec(BuildingType.MARKETPLACE,600,2,8,80,40,0,1),
                new Spec(BuildingType.RESIDENTIAL_HOUSE,400,1,5,40,20,0,-1),new Spec(BuildingType.GATE,600,1,6,40,20,0,-1))){
            var c=cfg.buildings.get(s.type.json());eq(s.hp,c.hp);eq(s.size,c.footprintH);eq(s.size,c.footprintW);
            eq(s.sec,c.buildTimeSeconds);eq(s.max,c.maxPerPlayer);
            eq(s.wood,c.cost.get("wood"));eq(s.stone,c.cost.get("stone"));eq(s.iron,c.cost.get("iron"));
            for(var f:FactionType.values()){
                var g=game(funded(),map(),f,f);long w=worker(g);var before=balance(g,A);
                if(s.type==BuildingType.MOSQUE&&f==FactionType.BYZANTINE||s.type==BuildingType.CHURCH&&f==FactionType.OTTOMAN){
                    reject(g,A,GameCommand.build(w,s.type,p(11,8)),INVALID_FACTION);continue;
                }
                long id=build(g,w,s.type,p(11,8));var b=building(g,id);eq(0,b.buildTicks());eq(s.hp,b.hp());eq(s.hp,b.maxHp());
                eq(p(11,8),b.footprintTopLeft());eq(s.size,b.footprintW());eq(s.sec*20,b.requiredBuildTicks());
                cost(before,c.cost,balance(g,A));ticks(g,s.sec*20-1);require(!building(g,id).complete(),"Early completion");
                var events=ticks(g,1);require(building(g,id).complete(),"Missing completion");
                eq(1L,events.stream().filter(e->e.type()==GameEvent.Type.BUILD_COMPLETED).count());eq(UnitState.IDLE,unit(g,w).state());
            }
        }
    }
    static void previewAndInvalidFootprint()throws Exception{
        var g=game();long w=worker(g);var snap=g.snapshot();ok(g.previewBuild(A,w,BuildingType.BARRACKS,p(11,8)));eq(snap,g.snapshot());
        for(var pos:List.of(p(-1,0),p(160,0),p(159,159),p(20,20),p(30,30),p(31,30),p(12,6),p(7,7),p(10,8),p(Integer.MAX_VALUE,0))){
            eq(INVALID_POSITION,g.previewBuild(A,w,BuildingType.BARRACKS,pos).code());reject(g,A,GameCommand.build(w,BuildingType.BARRACKS,pos),INVALID_POSITION);
        }
        reject(g,A,GameCommand.build(w,BuildingType.KEEP,p(11,8)),BAD_REQUEST);
    }
    static void insufficientAndOwnership()throws Exception{
        var c=config();c.startingResources.replaceAll((k,v)->0);var g=game(c,map());long w=worker(g);
        reject(g,A,GameCommand.build(w,BuildingType.WALL,p(11,8)),INSUFFICIENT_RESOURCE);
        eq(INSUFFICIENT_RESOURCE,g.previewBuild(A,w,BuildingType.WALL,p(11,8)).code());
        reject(g,B,GameCommand.build(w,BuildingType.WALL,p(11,8)),NOT_OWNER);
        long commander=units(g,A).stream().filter(u->u.type()==UnitType.SULTAN).findFirst().orElseThrow().unitId();
        reject(g,A,GameCommand.build(commander,BuildingType.WALL,p(11,8)),BAD_REQUEST);
    }
    static void arrivalAndNoEarlyFunction()throws Exception{
        var g=game();long w=worker(g);long id=build(g,w,BuildingType.BARRACKS,p(25,10));
        ticks(g,30);eq(0,building(g,id).buildTicks());reject(g,A,GameCommand.train(id,UnitType.SWORDSMAN),INVALID_STATE);
        for(int i=0;i<1000&&building(g,id).buildTicks()==0;i++)g.advanceTick();
        eq(1,building(g,id).buildTicks());ticks(g,198);eq(199,building(g,id).buildTicks());
        ticks(g,1);require(building(g,id).complete(),"Not completed");ok(g.execute(A,GameCommand.train(id,UnitType.SWORDSMAN)));
    }
    static void pauseResumeWithoutCharge()throws Exception{
        var g=game();long w=worker(g),w2=workers(g,A).getLast().unitId();
        long id=build(g,w,BuildingType.BARRACKS,p(11,8));ticks(g,37);eq(37,building(g,id).buildTicks());
        reject(g,A,GameCommand.resume(w2,id),INVALID_STATE);ok(g.execute(A,GameCommand.stop(w)));var money=balance(g,A);
        ticks(g,100);eq(37,building(g,id).buildTicks());reject(g,B,GameCommand.resume(workers(g,B).getFirst().unitId(),id),NOT_OWNER);
        ok(g.execute(A,GameCommand.resume(w2,id)));eq(money,balance(g,A));eq(37,building(g,id).buildTicks());
        idle(g,w2);eq(200,building(g,id).buildTicks());eq(money,balance(g,A));reject(g,A,GameCommand.resume(w,id),INVALID_STATE);
    }
    static void countIncludesUnfinished()throws Exception{
        var g=game();long w=worker(g),w2=workers(g,A).getLast().unitId();long a=build(g,w,BuildingType.BARRACKS,p(11,8));
        ok(g.execute(A,GameCommand.stop(w)));long b=build(g,w2,BuildingType.BARRACKS,p(8,11));ok(g.execute(A,GameCommand.stop(w2)));
        require(!building(g,a).complete()&&!building(g,b).complete(),"Expected unfinished buildings");
        reject(g,A,GameCommand.build(w,BuildingType.BARRACKS,p(15,8)),INVALID_STATE);
    }
    static void concurrentOverlap()throws Exception{
        var g=game();long w=worker(g),w2=workers(g,A).getLast().unitId();var before=balance(g,A);
        try(var pool=Executors.newFixedThreadPool(2)){
            var start=new CountDownLatch(1);var f1=pool.submit(()->{start.await();return g.execute(A,GameCommand.build(w,BuildingType.BARRACKS,p(11,8)));});
            var f2=pool.submit(()->{start.await();return g.execute(A,GameCommand.build(w2,BuildingType.BARRACKS,p(11,8)));});
            start.countDown();var a=f1.get();var b=f2.get();require(a.accepted()!=b.accepted(),"Exactly one succeeds");
            eq(INVALID_POSITION,a.accepted()?b.code():a.code());cost(before,config().buildings.get("barracks").cost,balance(g,A));
        }
    }
    static void gateOwnershipAndOccupancy()throws Exception{
        var g=game();long w=worker(g),id=build(g,w,BuildingType.GATE,p(11,8));reject(g,A,GameCommand.gate(id,true),INVALID_STATE);
        idle(g,w);reject(g,B,GameCommand.gate(id,true),NOT_OWNER);reject(g,A,GameCommand.move(w,p(11,8)),INVALID_POSITION);
        ok(g.execute(A,GameCommand.gate(id,true)));ok(g.execute(A,GameCommand.move(w,p(11,8))));idle(g,w);
        reject(g,A,GameCommand.gate(id,false),INVALID_POSITION);ok(g.execute(A,GameCommand.move(w,p(12,8))));idle(g,w);
        ok(g.execute(A,GameCommand.gate(id,false)));reject(g,A,GameCommand.move(w,p(11,8)),INVALID_POSITION);
    }
    static void invalidBuildingConfiguration()throws Exception{
        for(int i=0;i<4;i++){
            var c=config();var b=c.buildings.get("wall");switch(i){case 0->b.buildTimeSeconds=Integer.MAX_VALUE;case 1->b.buildTimeSeconds=0;case 2->b.footprintW=0;case 3->b.hp=0;}
            try{game(c,map());throw new AssertionError("Invalid configuration accepted");}catch(IllegalArgumentException expected){}
        }
    }
    static void workerDeathAndDestruction()throws Exception{
        var c=funded();c.buildings.get("barracks").hp=30;
        var m=map();m.initialBuildings.get(1).x=14;m.initialBuildings.get(1).y=7;
        m.initialUnits.get(2).x=13;m.initialUnits.get(2).y=8;m.initialUnits.get(3).x=15;m.initialUnits.get(3).y=10;
        m.initialCommanders.get(1).x=15;m.initialCommanders.get(1).y=6;
        var g=game(c,m);long w=worker(g),w2=workers(g,A).getLast().unitId();
        long id=build(g,w,BuildingType.BARRACKS,p(11,8));ticks(g,10);
        long enemy=units(g,B).stream().filter(u->u.type()==UnitType.SULTAN).findFirst().orElseThrow().unitId();
        ok(g.execute(B,GameCommand.attack(enemy,w)));
        for(int i=0;i<150&&g.snapshot().units().stream().anyMatch(u->u.unitId()==w);i++)g.advanceTick();
        require(g.snapshot().units().stream().noneMatch(u->u.unitId()==w),"Worker did not die");
        int progress=building(g,id).buildTicks();require(progress>0&&progress<200,"Expected paused construction");
        var funds=balance(g,A);ticks(g,20);eq(progress,building(g,id).buildTicks());
        ok(g.execute(A,GameCommand.resume(w2,id)));eq(funds,balance(g,A));eq(progress,building(g,id).buildTicks());
        ok(g.execute(B,GameCommand.attack(enemy,id)));var e=ticks(g,100);
        eq(1L,e.stream().filter(x->x.type()==GameEvent.Type.BUILDING_DESTROYED&&x.entityId()==id).count());
        require(g.snapshot().buildings().stream().noneMatch(b->b.buildingId()==id),"Building remains");
        eq(UnitState.IDLE,unit(g,w2).state());eq(funds,balance(g,A));
        ok(g.execute(B,GameCommand.move(enemy,p(11,8))));idle(g,enemy);eq(p(11,8),unit(g,enemy).position());
    }
    public static void main(String[] a)throws Exception{
        run("Task05",new LinkedHashMap<>(Map.ofEntries(Map.entry("attributesAndBothFactions",Task05BuildingChecks::attributesAndBothFactions),
                Map.entry("previewAndInvalidFootprint",Task05BuildingChecks::previewAndInvalidFootprint),Map.entry("insufficientAndOwnership",Task05BuildingChecks::insufficientAndOwnership),
                Map.entry("arrivalAndNoEarlyFunction",Task05BuildingChecks::arrivalAndNoEarlyFunction),Map.entry("pauseResumeWithoutCharge",Task05BuildingChecks::pauseResumeWithoutCharge),
                Map.entry("countIncludesUnfinished",Task05BuildingChecks::countIncludesUnfinished),Map.entry("concurrentOverlap",Task05BuildingChecks::concurrentOverlap),
                Map.entry("gateOwnershipAndOccupancy",Task05BuildingChecks::gateOwnershipAndOccupancy),Map.entry("invalidBuildingConfiguration",Task05BuildingChecks::invalidBuildingConfiguration),Map.entry("workerDeathAndDestruction",Task05BuildingChecks::workerDeathAndDestruction))));
    }
}
