package com.twinfront.server.game;

import com.twinfront.shared.game.GameCommand;
import com.twinfront.shared.game.GridCell;
import com.twinfront.shared.game.GameSnapshot;
import com.twinfront.shared.model.ConfigLoader;
import com.twinfront.shared.model.FactionType;
import com.twinfront.shared.model.UnitType;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** 网络负载测试专用：用真实引擎训练出每方200单位，不修改正式地图或配置文件。 */
public final class Student3PeakTransportScenario {
    public static final String A = "student3-peak-a", B = "student3-peak-b";
    private Student3PeakTransportScenario() {}

    private static List<GameSnapshot.Unit> owned(GameEngine engine, String owner) {
        return engine.snapshot().units().stream().filter(u -> owner.equals(u.ownerPlayerId())).toList();
    }
    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void advance(GameEngine engine, int ticks) {
        for (int i=0; i<ticks; i++) engine.advanceTick();
    }

    public static GameEngine create() throws IOException {
        return create("student3-peak-transport",new GameEngine.PlayerSpec(A,1,FactionType.OTTOMAN),
                new GameEngine.PlayerSpec(B,2,FactionType.BYZANTINE));
    }

    /** Test-only preparation with the actual connected room identities. */
    public static GameEngine create(String roomId,GameEngine.PlayerSpec first,GameEngine.PlayerSpec second) throws IOException {
        require(first.slot()==1&&second.slot()==2,"Expected slot 1 and 2");
        String aId=first.playerId(),bId=second.playerId();
        var meta = OfficialMatchMetadata.loadDefault();
        var config = ConfigLoader.loadGameConfigFromResource(OfficialMatchMetadata.BALANCE_RESOURCE);
        // 仅加速准备阶段；不改变人口上限、Tick频率或快照频率。
        config.startingResources.put("food", 100_000);
        config.units.get("worker").trainingTimeSeconds = 1;
        var map = ConfigLoader.loadMapFromResource(OfficialMatchMetadata.MAP_RESOURCE);
        var world = new WorldMap(map);
        var engine = new GameEngine(roomId,config,map,meta.mapHash(),first,second);
        var cells = new ArrayList<GridCell>();
        for (int x=3; x<=32; x++) for (int y=3; y<=32; y++) {
            if (Math.max(Math.abs(x-17),Math.abs(y-17))<=6) continue;
            var p = new GridCell(x,y);
            if (world.walkable(p) && world.walkable(new GridCell(159-x,159-y))) cells.add(p);
        }
        cells.sort(Comparator.<GridCell>comparingInt(p -> Math.abs(p.x()-17)+Math.abs(p.y()-17))
                .reversed().thenComparingInt(GridCell::x).thenComparingInt(GridCell::y));
        require(cells.size()>=197,"Insufficient staging cells");
        long ka = engine.snapshot().buildings().getFirst().buildingId();
        long kb = engine.snapshot().buildings().getLast().buildingId();
        for (int i=0; i<197; i++) {
            require(engine.execute(aId,GameCommand.train(ka,UnitType.WORKER)).accepted(),"A train "+i);
            require(engine.execute(bId,GameCommand.train(kb,UnitType.WORKER)).accepted(),"B train "+i);
            advance(engine,40);
            var a=owned(engine,aId); var b=owned(engine,bId);
            require(a.size()==i+4 && b.size()==i+4,"Blocked fixture at "+i);
            GridCell p=cells.get(i);
            require(engine.execute(aId,GameCommand.move(a.getLast().unitId(),p)).accepted(),"A move "+i);
            require(engine.execute(bId,GameCommand.move(b.getLast().unitId(),new GridCell(159-p.x(),159-p.y()))).accepted(),"B move "+i);
            advance(engine,40);
        }
        advance(engine,400);
        require(owned(engine,aId).size()==200 && owned(engine,bId).size()==200,"400-unit fixture missing");
        require(engine.snapshot().outcome()==null,"Fixture ended prematurely");
        return engine;
    }
}
