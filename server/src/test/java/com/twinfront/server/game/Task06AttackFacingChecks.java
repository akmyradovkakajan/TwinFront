package com.twinfront.server.game;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import java.util.*;
import static com.twinfront.server.game.Task56Support.*;

/** 攻击方向独立于路径距离、伤害、射程和冷却。 */
public final class Task06AttackFacingChecks {
    private static Facing expected(GridCell from,GridCell to){
        int dx=to.x()-from.x(),dy=to.y()-from.y();
        return Math.abs(dx)>=Math.abs(dy)?(dx>0?Facing.EAST:Facing.WEST):(dy>0?Facing.SOUTH:Facing.NORTH);
    }
    private static long commander(GameEngine g,String owner){return units(g,owner).stream().filter(u->u.type()==UnitType.SULTAN||u.type()==UnitType.EMPEROR).findFirst().orElseThrow().unitId();}
    private static long train(GameEngine g,UnitType type,BuildingType buildingType)throws Exception{
        long w=worker(g);long id=build(g,w,buildingType,p(11,8));idle(g,w);
        ok(g.execute(A,GameCommand.train(id,type)));ticks(g,20);
        return units(g,A).stream().filter(u->u.type()==type).findFirst().orElseThrow().unitId();
    }
    static void allCombatTypesAndMovingTarget()throws Exception{
        for(var type:List.of(UnitType.SWORDSMAN,UnitType.ARCHER,UnitType.HORSE_ARCHER,UnitType.ARTILLERY,UnitType.SULTAN,UnitType.EMPEROR)){
            var faction=type==UnitType.ARCHER||type==UnitType.EMPEROR?FactionType.BYZANTINE:FactionType.OTTOMAN;
            var c=funded();c.units.values().forEach(u->{if(u.trainable)u.trainingTimeSeconds=1;});c.units.get("worker").hp=10000;
            var m=map();m.initialUnits.get(2).x=43;m.initialUnits.get(2).y=39;
            var g=game(c,m,faction,faction);
            long fighter=switch(type){
                case SULTAN,EMPEROR -> commander(g,A);
                case SWORDSMAN,ARCHER -> train(g,type,BuildingType.BARRACKS);
                case HORSE_ARCHER -> train(g,type,BuildingType.STABLE);
                case ARTILLERY -> train(g,type,BuildingType.SIEGE_WORKSHOP);
                default -> throw new AssertionError(type);
            };
            long target=workers(g,B).getFirst().unitId();ok(g.execute(A,GameCommand.move(fighter,p(40,40))));idle(g,fighter);
            var before=unit(g,fighter);ok(g.execute(A,GameCommand.attack(fighter,target)));
            eq(Facing.EAST,unit(g,fighter).facing());
            ok(g.execute(B,GameCommand.move(target,p(39,36))));
            boolean turned=false;
            for(int i=0;i<110;i++){
                g.advanceTick();
                var a=unit(g,fighter);var b=unit(g,target);eq(expected(a.position(),b.position()),a.facing());
                eq(before.attack(),a.attack());eq(before.range(),a.range());eq(before.attackCooldownTicks(),a.attackCooldownTicks());
                if(a.facing()!=Facing.EAST)turned=true;
            }
            require(turned,"No dynamic facing change for "+type);
        }
    }
    static void buildingFootprintAndSnapshot()throws Exception{
        var m=map();m.initialBuildings.get(1).x=40;m.initialBuildings.get(1).y=40;
        m.initialCommanders.getFirst().x=42;m.initialCommanders.getFirst().y=38;
        var g=game(funded(),m);long u=commander(g,A);
        long keep=g.snapshot().buildings().stream().filter(b->b.ownerPlayerId().equals(B)).findFirst().orElseThrow().buildingId();
        ok(g.execute(A,GameCommand.attack(u,keep)));eq(Facing.SOUTH,unit(g,u).facing());
        // 左上角会误判为WEST；正确朝向占地最近点 (42,40)。
        var json=new ObjectMapper().valueToTree(g.snapshot());var us=json.path("units");
        boolean found=false;for(var n:us)if(n.path("unitId").asLong()==u){eq("SOUTH",n.path("facing").asText());found=true;}
        require(found,"Missing unit in snapshot");
        for(int i=0;i<30;i++)g.advanceTick();eq(Facing.SOUTH,unit(g,u).facing());
    }
    public static void main(String[] args)throws Exception{
        var tests=new LinkedHashMap<String,Check>();tests.put("allCombatTypesAndMovingTarget",Task06AttackFacingChecks::allCombatTypesAndMovingTarget);
        tests.put("buildingFootprintAndSnapshot",Task06AttackFacingChecks::buildingFootprintAndSnapshot);run("AttackFacing",tests);
    }
}
