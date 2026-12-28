package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import java.util.*;

/** 第5、6项测试共用工具；独立入口与 JUnit 使用同样断言。 */
final class Task56Support {
    static final String A="a", B="b";
    @FunctionalInterface interface Check {void run() throws Exception;}
    static void eq(Object a,Object b){if(!Objects.equals(a,b))throw new AssertionError("expected="+a+" actual="+b);}
    static void require(boolean b,String m){if(!b)throw new AssertionError(m);}
    static GridCell p(int x,int y){return new GridCell(x,y);}
    static GameConfig config()throws Exception{return ConfigLoader.loadGameConfigFromResource("config/game-config.json");}
    static GameConfig funded()throws Exception{var c=config();c.startingResources.replaceAll((k,v)->10000);return c;}
    static MapConfig map()throws Exception{return ConfigLoader.loadMapFromResource("maps/task03-scenario.json");}
    static GameEngine game(GameConfig c,MapConfig m){return game(c,m,FactionType.OTTOMAN,FactionType.OTTOMAN);}
    static GameEngine game(GameConfig c,MapConfig m,FactionType a,FactionType b){
        return new GameEngine("task56",c,m,"test-only",new GameEngine.PlayerSpec(A,1,a),new GameEngine.PlayerSpec(B,2,b));
    }
    static GameEngine game()throws Exception{return game(funded(),map());}
    static List<Unit> units(GameEngine g,String owner){return g.snapshot().units().stream().filter(u->u.ownerPlayerId().equals(owner)).toList();}
    static List<Unit> workers(GameEngine g,String owner){return units(g,owner).stream().filter(u->u.type()==UnitType.WORKER).toList();}
    static long worker(GameEngine g){return workers(g,A).getFirst().unitId();}
    static Unit unit(GameEngine g,long id){return g.snapshot().units().stream().filter(u->u.unitId()==id).findFirst().orElseThrow();}
    static Building building(GameEngine g,long id){return g.snapshot().buildings().stream().filter(b->b.buildingId()==id).findFirst().orElseThrow();}
    static Map<ResourceType,Integer> balance(GameEngine g,String owner){return g.snapshot().players().stream().filter(t->t.playerId().equals(owner)).findFirst().orElseThrow().resources();}
    static CommandResult ok(CommandResult r){require(r.accepted(),r.toString());eq(CommandResult.Code.OK,r.code());return r;}
    static void reject(GameEngine g,String owner,GameCommand c,CommandResult.Code code){var before=g.snapshot();eq(code,g.execute(owner,c).code());eq(before,g.snapshot());}
    static List<GameEvent> ticks(GameEngine g,int n){var e=new ArrayList<GameEvent>();for(int i=0;i<n;i++)e.addAll(g.advanceTick().events());return e;}
    static void idle(GameEngine g,long id){for(int i=0;i<7000;i++){if(unit(g,id).state()==UnitState.IDLE)return;g.advanceTick();}throw new AssertionError("Timeout "+id);}
    static long build(GameEngine g,long w,BuildingType type,GridCell p){return ok(g.execute(A,GameCommand.build(w,type,p))).entityId();}
    static void cost(Map<ResourceType,Integer> start,Map<String,Integer> c,Map<ResourceType,Integer> end){
        for(var r:ResourceType.values())eq(start.get(r)-c.getOrDefault(r.json(),0),end.get(r));
    }
    static void run(String title,Map<String,Check> tests)throws Exception{
        int passed=0;for(var e:tests.entrySet()){e.getValue().run();System.out.println("PASS "+e.getKey());passed++;}
        System.out.println(title+": "+passed+"/"+tests.size()+" passed");
    }
}
