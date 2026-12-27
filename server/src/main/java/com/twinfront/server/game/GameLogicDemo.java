package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.model.*;

/** 成员2的无界面确定性演示，不启动多人游戏服务器。 */
public final class GameLogicDemo {
    private static void accepted(CommandResult r) { if(!r.accepted())throw new IllegalStateException(r.toString()); }
    private static void ticks(GameEngine game,int n) {
        for(int i=0;i<n;i++)for(GameEvent e:game.advanceTick().events())
            System.out.printf("tick %-4d | %-20s | %s%n",e.tick(),e.type(),e.detail());
    }
    public static void main(String[] args)throws Exception{
        String a="ottoman-demo",b="byzantine-demo";
        GameEngine g=GameEngine.createDefault("demo",new GameEngine.PlayerSpec(a,1,FactionType.OTTOMAN),new GameEngine.PlayerSpec(b,2,FactionType.BYZANTINE));
        System.out.println("LORDS OF KINGS V1.4 — Student 2 game-logic demonstration");
        System.out.println("Map "+g.snapshot().mapId()+" "+g.snapshot().width()+"x"+g.snapshot().height()+", 20Hz simulation");
        g.snapshot().players().forEach(System.out::println);
        var w=g.snapshot().units().stream().filter(u->u.ownerPlayerId().equals(a)).findFirst().orElseThrow();
        var node=g.snapshot().resourceNodes().stream().filter(n->n.type()==ResourceType.WOOD).findFirst().orElseThrow();
        accepted(g.execute(a,GameCommand.gather(w.unitId(),node.nodeId())));ticks(g,600);
        accepted(g.execute(a,GameCommand.stop(w.unitId())));
        CommandResult build=g.execute(a,GameCommand.build(w.unitId(),BuildingType.BARRACKS,new GridCell(21,18)));accepted(build);
        ticks(g,500);
        accepted(g.execute(a,GameCommand.train(build.entityId(),UnitType.SWORDSMAN)));ticks(g,160);
        var soldier=g.snapshot().units().stream().filter(u->u.type()==UnitType.SWORDSMAN).findFirst().orElseThrow();
        System.out.println("Created: "+soldier);
        var forbidden=g.execute(b,GameCommand.move(soldier.unitId(),new GridCell(24,22)));
        System.out.println("Enemy control rejected: "+forbidden.code());
        accepted(g.execute(a,GameCommand.move(soldier.unitId(),new GridCell(24,22))));ticks(g,200);
        System.out.println("Soldier position: "+g.snapshot().units().stream().filter(u->u.unitId()==soldier.unitId()).findFirst().orElseThrow().position());
        accepted(g.execute(b,GameCommand.surrender()));ticks(g,1);
        System.out.println("Result: "+g.snapshot().outcome());
        System.out.println("Demo finished. The full JavaFX UI and TCP server are separate student modules.");
    }
}
