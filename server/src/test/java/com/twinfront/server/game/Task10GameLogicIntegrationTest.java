package com.twinfront.server.game;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import com.twinfront.shared.protocol.*;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import static com.twinfront.server.game.Task56Support.*;
import static com.twinfront.server.game.Task08GarrisonTest.commander;
import static com.twinfront.server.game.Task08GarrisonTest.keep;
import static com.twinfront.shared.game.CommandResult.Code.*;
import static org.junit.jupiter.api.Assertions.*;

/** 第10项：跨子系统验收，不重复实现网络、前端或Shared业务。 */
class Task10GameLogicIntegrationTest {
    private static Player player(GameEngine g,String owner){
        return g.snapshot().players().stream().filter(p->p.playerId().equals(owner)).findFirst().orElseThrow();
    }
    private static List<GameEvent> until(GameEngine g,BooleanSupplier condition,int max){
        List<GameEvent> events=new ArrayList<>();
        for(int i=0;i<max&&!condition.getAsBoolean();i++)events.addAll(g.advanceTick().events());
        assertTrue(condition.getAsBoolean(),"等待权威状态超时");return events;
    }
    private static void invariant(GameSnapshot s){
        Set<Long> ids=new HashSet<>();Set<GridCell> positions=new HashSet<>();
        for(var u:s.units()){
            assertTrue(ids.add(u.unitId()));assertTrue(u.hp()>0&&u.hp()<=u.maxHp());
            if(u.state()==UnitState.GARRISONED){
                assertNull(u.position());assertNull(u.destination());assertNull(u.targetId());
                assertTrue(s.buildings().stream().anyMatch(b->Objects.equals(b.garrisonedCommanderId(),u.unitId())
                        &&Objects.equals(u.garrisonedInBuildingId(),b.buildingId())&&b.ownerPlayerId().equals(u.ownerPlayerId())));
            } else {assertNotNull(u.position());assertTrue(positions.add(u.position()),"单位占位重叠");}
        }
        for(var b:s.buildings()){
            assertTrue(ids.add(b.buildingId()));assertTrue(b.hp()>0&&b.hp()<=b.maxHp());
            assertTrue(b.trainingQueue().size()<=5);
        }
        for(var r:s.resourceNodes()){assertTrue(ids.add(r.nodeId()));assertTrue(r.remaining()>=0&&r.remaining()<=r.initialStock());}
        for(var p:s.players()){
            assertEquals(s.units().stream().filter(u->u.ownerPlayerId().equals(p.playerId())).count(),p.activePopulation());
            assertTrue(p.activePopulation()+p.reservedPopulation()<=200);
            assertTrue(p.activeCommanders()<=1&&p.reservedCommanders()==0);
            assertTrue(p.resources().values().stream().allMatch(n->n>=0));
        }
    }
    private static GameEngine official(String id)throws IOException{
        return GameEngine.createDefault(id,new GameEngine.PlayerSpec(A,1,FactionType.OTTOMAN),new GameEngine.PlayerSpec(B,2,FactionType.BYZANTINE));
    }
    private static ObjectNode obj(){return Frames.JSON.createObjectNode();}
    private static CommandResult wire(GameEngine g,GameWireAdapter a,String p,String type,ObjectNode payload){
        var decoded=a.decode(type,payload);assertFalse(decoded.grouped());assertEquals(1,decoded.commands().size());
        return g.execute(p,decoded.commands().getFirst());
    }
    private static JsonNode row(JsonNode data,String collection,String field,long id){
        for(var r:data.path(collection))if(Long.toString(id).equals(r.path(field).asText()))return r;
        throw new AssertionError("实体缺失："+id);
    }
    @Test void economyBuildResumeTrainMoveCombatAndResult()throws Exception{
        var m=map();m.initialUnits.get(2).x=15;m.initialUnits.get(2).y=8;
        var g=game(config(),m,FactionType.OTTOMAN,FactionType.BYZANTINE);
        long w=worker(g),w2=workers(g,A).getLast().unitId(),enemy=workers(g,B).getFirst().unitId();
        var wood=g.snapshot().resourceNodes().stream().filter(n->n.type()==ResourceType.WOOD).findFirst().orElseThrow();
        int before=balance(g,A).get(ResourceType.WOOD);
        ok(g.execute(A,GameCommand.gather(w,wood.nodeId())));
        until(g,()->balance(g,A).get(ResourceType.WOOD)>before,500);
        assertEquals(10,balance(g,A).get(ResourceType.WOOD)-before);
        assertEquals(10,wood.remaining()-g.snapshot().resourceNodes().stream().filter(n->n.nodeId()==wood.nodeId()).findFirst().orElseThrow().remaining());
        ok(g.execute(A,GameCommand.stop(w)));invariant(g.snapshot());
        var funds=balance(g,A);long b=build(g,w,BuildingType.BARRACKS,p(11,8));
        until(g,()->building(g,b).buildTicks()>=30,400);
        ok(g.execute(A,GameCommand.stop(w)));int progress=building(g,b).buildTicks();var paid=balance(g,A);
        cost(funds,config().buildings.get("barracks").cost,paid);
        ticks(g,30);assertEquals(progress,building(g,b).buildTicks());
        ok(g.execute(A,GameCommand.resume(w2,b)));assertEquals(paid,balance(g,A));
        until(g,()->building(g,b).complete(),600);
        int pop=player(g,A).activePopulation();ok(g.execute(A,GameCommand.train(b,UnitType.SWORDSMAN)));
        assertEquals(pop,player(g,A).activePopulation());assertEquals(1,player(g,A).reservedPopulation());
        until(g,()->player(g,A).activePopulation()==pop+1,500);assertEquals(0,player(g,A).reservedPopulation());
        long sword=units(g,A).stream().filter(u->u.type()==UnitType.SWORDSMAN).findFirst().orElseThrow().unitId();
        ok(g.execute(A,GameCommand.move(sword,p(14,10))));idle(g,sword);
        ok(g.execute(A,GameCommand.attack(sword,enemy)));
        var deaths=until(g,()->g.snapshot().units().stream().noneMatch(u->u.unitId()==enemy),300);
        assertEquals(1,deaths.stream().filter(e->e.type()==GameEvent.Type.UNIT_DIED&&e.entityId()==enemy).count());
        assertEquals(2,player(g,B).activePopulation());invariant(g.snapshot());
        ok(g.execute(B,GameCommand.surrender()));var end=g.advanceTick();
        assertEquals(A,end.snapshot().outcome().winnerPlayerId());
        assertEquals(EndReason.SURRENDER,end.snapshot().outcome().resultReason());
        assertEquals(1,end.events().stream().filter(e->e.type()==GameEvent.Type.GAME_OVER).count());
        var frozen=g.snapshot();ticks(g,20);assertEquals(frozen,g.snapshot());
        reject(g,A,GameCommand.move(sword,p(14,11)),MATCH_ENDED);
    }
    @Test void officialWireSnapshotGarrisonQueueAndExit()throws Exception{
        var g=official("wire");var adapter=new GameWireAdapter(OfficialMatchMetadata.loadDefault());
        long u=commander(g,A),k=keep(g,A);
        var entry=obj().put("commanderId",Long.toString(u)).put("keepId",Long.toString(k));
        ok(wire(g,adapter,A,"ENTER_KEEP",entry));
        until(g,()->unit(g,u).state()==UnitState.GARRISONED,500);
        var frame=Frames.message("STATE_SNAPSHOT");frame.set("payload",adapter.snapshotData(g.snapshot()));
        var bytes=new ByteArrayOutputStream();Frames.write(new DataOutputStream(bytes),frame);
        var data=Frames.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray()))).path("payload");
        assertEquals("2.2",data.path("mapVersion").asText());assertEquals("1.4",data.path("balanceVersion").asText());
        assertEquals(Long.toString(k),row(data,"units","unitId",u).path("garrisonedInBuildingId").asText());
        assertTrue(row(data,"units","unitId",u).path("position").isNull());
        assertEquals(Long.toString(u),row(data,"buildings","buildingId",k).path("garrisonedCommanderId").asText());
        assertEquals(3,player(g,A).activePopulation());
        var train=obj().put("buildingId",Long.toString(k)).put("unitType","worker");
        for(int i=0;i<5;i++)ok(wire(g,adapter,A,"TRAIN",train));
        var prior=g.snapshot();assertEquals(QUEUE_FULL,wire(g,adapter,A,"TRAIN",train).code());assertEquals(prior,g.snapshot());
        assertEquals(5,player(g,A).reservedPopulation());assertEquals(3,player(g,A).activePopulation());
        ok(wire(g,adapter,A,"EXIT_KEEP",entry));
        var e=g.advanceTick().events().stream().filter(v->v.type()==GameEvent.Type.COMMANDER_EXITED).findFirst().orElseThrow();
        var ed=adapter.eventData(e);assertEquals("COMMANDER_EXITED",ed.path("eventType").asText());
        assertEquals("MANUAL",ed.path("data").path("reason").asText());assertTrue(ed.path("data").path("targetId").isNull());
        assertEquals(g.snapshot().tick(),e.tick());assertEquals(3,player(g,A).activePopulation());invariant(g.snapshot());
    }
    @Test void matchIsolationEvenWithSamePlayerAndEntityIds()throws Exception{
        var a=official("room-a");var b=official("room-b");var initialB=b.snapshot();
        long k=keep(a,A),u=commander(a,A);
        assertEquals(k,keep(b,A));assertEquals(u,commander(b,A));
        ok(a.execute(A,GameCommand.enterKeep(u,k)));
        until(a,()->unit(a,u).state()==UnitState.GARRISONED,500);
        ok(a.execute(A,GameCommand.train(k,UnitType.WORKER)));ticks(a,150);
        ok(a.execute(A,GameCommand.surrender()));a.advanceTick();
        assertEquals(initialB,b.snapshot());assertNull(b.snapshot().outcome());assertEquals(0,b.snapshot().tick());
        assertEquals(B,a.snapshot().outcome().winnerPlayerId());invariant(a.snapshot());invariant(b.snapshot());
    }
    @Test void repeatableTickTraceWithBothFactionsAndInvalidCommands()throws Exception{
        var a=game(config(),map(),FactionType.BYZANTINE,FactionType.OTTOMAN);
        var b=game(config(),map(),FactionType.BYZANTINE,FactionType.OTTOMAN);
        long w=worker(a),k=keep(a,A),c=commander(a,A);assertEquals(a.snapshot(),b.snapshot());
        List<GameCommand> seq=List.of(GameCommand.move(w,p(11,7)),GameCommand.stop(w),GameCommand.enterKeep(c,k),
                GameCommand.train(k,UnitType.WORKER),GameCommand.exitKeep(c,k),GameCommand.attack(c,commander(a,B)));
        for(var command:seq){
            var ar=a.execute(A,command);var br=b.execute(A,command);assertEquals(ar,br);
            for(int i=0;i<140;i++){assertEquals(a.advanceTick(),b.advanceTick());}
            assertEquals(a.snapshot(),b.snapshot());invariant(a.snapshot());
            reject(a,B,GameCommand.move(w,p(15,15)),NOT_OWNER);assertEquals(a.snapshot(),b.snapshot());
        }
    }
    @Test void simultaneousMixedForfeitEmitsOneFrozenTerminalSnapshot()throws Exception{
        var g=official("mixed");var adapter=new GameWireAdapter(OfficialMatchMetadata.loadDefault());
        ok(g.execute(A,GameCommand.surrender()));ok(g.disconnectTimeout(B));var update=g.advanceTick();
        assertNotNull(update.snapshot());assertEquals(EndReason.DRAW_MIXED_FORFEIT,update.snapshot().outcome().resultReason());
        var data=adapter.snapshotData(update.snapshot());assertEquals("FINISHED",data.path("status").asText());
        assertEquals("DRAW_MIXED_FORFEIT",data.path("outcome").path("resultReason").asText());
        assertEquals(1,update.events().stream().filter(e->e.type()==GameEvent.Type.GAME_OVER).count());
        var frozen=g.snapshot();assertTrue(g.advanceTick().events().isEmpty());assertEquals(frozen,g.snapshot());
    }
}
