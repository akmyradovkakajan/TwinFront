package com.twinfront.server.game;

import com.twinfront.shared.game.CommandResult;
import com.twinfront.shared.game.GameCommand;
import com.twinfront.shared.game.GameSnapshot;
import com.twinfront.shared.game.GameSnapshot.Building;
import com.twinfront.shared.game.GameSnapshot.Player;
import com.twinfront.shared.game.GameSnapshot.Unit;
import com.twinfront.shared.game.GridCell;
import com.twinfront.shared.model.BuildingConfig;
import com.twinfront.shared.model.BuildingType;
import com.twinfront.shared.model.ConfigLoader;
import com.twinfront.shared.model.FactionType;
import com.twinfront.shared.model.GameConfig;
import com.twinfront.shared.model.MapConfig;
import com.twinfront.shared.model.ResourceType;
import com.twinfront.shared.model.UnitType;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static com.twinfront.shared.game.CommandResult.Code.*;

/**
 * Task 8 (Student 4): black-box acceptance checks named by SRS V1.4 acceptance criteria (AC-xx).
 * Every expected value is taken from the SRS (tables in section 7.3 and the AC text), never from the
 * engine output. Only the public GameEngine API is used. The 199+1 population-cap case is covered by
 * Student 2 (GameLogicChecks.populationAndBlockedSpawn) and is not repeated here. JUnit and the standalone runner share these methods.
 */
public final class AcceptanceCriteriaChecks {
    private static final String A = "player-a", B = "player-b";

    private static void require(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }
    private static void eq(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError("expected=" + expected + " actual=" + actual);
    }

    private static GameEngine official(FactionType a, FactionType b) throws Exception {
        return GameEngine.createDefault("ac-test", new GameEngine.PlayerSpec(A, 1, a), new GameEngine.PlayerSpec(B, 2, b));
    }
    private static GameEngine official() throws Exception { return official(FactionType.OTTOMAN, FactionType.BYZANTINE); }

    private static Player player(GameEngine g, String id) {
        return g.snapshot().players().stream().filter(p -> p.playerId().equals(id)).findFirst().orElseThrow();
    }
    private static List<Unit> units(GameEngine g, String id) {
        return g.snapshot().units().stream().filter(u -> u.ownerPlayerId().equals(id)).toList();
    }
    private static long worker(GameEngine g, String id) {
        return units(g, id).stream().filter(u -> u.type() == UnitType.WORKER).findFirst().orElseThrow().unitId();
    }
    private static Building keep(GameEngine g, String id) {
        return g.snapshot().buildings().stream()
                .filter(b -> b.ownerPlayerId().equals(id) && b.type() == BuildingType.KEEP).findFirst().orElseThrow();
    }
    private static int stock(GameEngine g, String id, ResourceType r) { return player(g, id).resources().get(r); }
    private static Building building(GameEngine g, long buildingId) {
        return g.snapshot().buildings().stream().filter(b -> b.buildingId() == buildingId).findFirst().orElseThrow();
    }
    /** First cell near the player's Keep where the engine itself accepts a 2x2 Barracks for this worker. */
    private static GridCell freeBarracksSite(GameEngine g, String id, long workerId) {
        Building k = keep(g, id);
        for (int dx = -8; dx <= 12; dx++)
            for (int dy = -8; dy <= 12; dy++) {
                GridCell c = new GridCell(k.footprintTopLeft().x() + dx, k.footprintTopLeft().y() + dy);
                if (g.previewBuild(id, workerId, BuildingType.BARRACKS, c).accepted()) return c;
            }
        throw new AssertionError("a legal Barracks position near the Keep");
    }

    /** A rejected command must report the expected code and change nothing at all (atomic, no charge). */
    private static void rejected(GameEngine g, String id, GameCommand cmd, CommandResult.Code code) {
        GameSnapshot before = g.snapshot();
        CommandResult r = g.execute(id, cmd);
        require(!r.accepted(), "must be rejected: " + cmd.type());
        eq(code, r.code());
        eq(before, g.snapshot());
    }

    /**
     * AC-05 / AC-06: every resource node of the official map can be reached by a Worker of each player. The engine answers
     * NO_PATH for a node that cannot be approached, so a node that is accepted for both players is reachable for both.
     */
    static void ac05_allResourceNodesReachableByBothPlayers() throws Exception {
        var nodes = official().snapshot().resourceNodes();
        require(nodes.size() >= 10 && nodes.size() % 2 == 0, "mirrored node pairs expected, found " + nodes.size());
        for (var n : nodes) {
            var g = official();
            for (String id : List.of(A, B)) {
                var r = g.execute(id, GameCommand.gather(worker(g, id), n.nodeId()));
                require(r.accepted(), id + " cannot reach node " + n.nodeId() + " at " + n.position() + ": " + r);
            }
        }
    }

    /** AC-06 / DR-02: both players start with the V1.4 five-resource stock. */
    static void ac06_startingResources() throws Exception {
        var g = official();
        for (String id : List.of(A, B)) {
            eq(300, stock(g, id, ResourceType.WOOD));
            eq(200, stock(g, id, ResourceType.STONE));
            eq(300, stock(g, id, ResourceType.FOOD));
            eq(200, stock(g, id, ResourceType.GOLD));
            eq(200, stock(g, id, ResourceType.IRON));
        }
    }

    /** AC-05 / SRS 7.3.2: free Keep (HP 2000, 3x3), 2 Workers, 1 Commander each; Keeps are 180-degree mirrored. */
    static void ac05_initialObjectsAndSymmetry() throws Exception {
        var g = official();
        for (String id : List.of(A, B)) {
            Building k = keep(g, id);
            eq(2000, k.maxHp()); eq(2000, k.hp());
            eq(3, k.footprintW()); eq(3, k.footprintH());
            require(k.complete(), "Keep must exist and be complete at start (free)");
            eq(2L, units(g, id).stream().filter(u -> u.type() == UnitType.WORKER).count());
            eq(1L, units(g, id).stream().filter(u -> u.type() == UnitType.SULTAN || u.type() == UnitType.EMPEROR).count());
        }
        Building ka = keep(g, A), kb = keep(g, B);
        eq(160 - ka.footprintTopLeft().x() - 3, kb.footprintTopLeft().x());
        eq(160 - ka.footprintTopLeft().y() - 3, kb.footprintTopLeft().y());
    }

    /** Official map digest of "Anatolian Borderlands" 2.2 (same literal that Student 3 pins in ProtocolCompatibilityChecks). */
    static final String OFFICIAL_MAP_VERSION = "2.2";
    static final String OFFICIAL_MAP_SHA256 = "7f5c68c9a17132b06f0a1038352c394136483d6e55fdb5ee9f4dfddbc917fc11";

    /** AC-19: the match carries map version 2.2, balance version 1.4 and the official map hash. */
    static void ac19_officialVersionsAndHash() throws Exception {
        var s = official().snapshot();
        eq(OFFICIAL_MAP_VERSION, s.mapVersion());
        eq("1.4", s.configVersion());
        eq(160, s.width()); eq(160, s.height());
        eq(OFFICIAL_MAP_SHA256, s.mapHash());
        try (InputStream in = AcceptanceCriteriaChecks.class.getClassLoader().getResourceAsStream("maps/default.sha256")) {
            require(in != null, "maps/default.sha256 missing");
            eq(OFFICIAL_MAP_SHA256, new String(in.readAllBytes(), StandardCharsets.UTF_8).trim());
        }
    }

    /** AC-26 (same faction legal) and AC-28 (one commander per player even when factions are equal). */
    static void ac26_ac28_sameFactionHasOneCommanderEach() throws Exception {
        var g = official(FactionType.OTTOMAN, FactionType.OTTOMAN);
        for (String id : List.of(A, B)) {
            eq(FactionType.OTTOMAN, player(g, id).factionId());
            eq(1, player(g, id).activeCommanders());
            eq(1L, units(g, id).stream().filter(u -> u.type() == UnitType.SULTAN).count());
        }
        var h = official(FactionType.BYZANTINE, FactionType.BYZANTINE);
        eq(1L, units(h, A).stream().filter(u -> u.type() == UnitType.EMPEROR).count());
    }

    /** AC-28: a commander can never be trained, for either faction, and the refusal costs nothing. */
    static void ac28_commanderNeverTrainable() throws Exception {
        var g = official();
        long keepA = keep(g, A).buildingId(), keepB = keep(g, B).buildingId();
        for (UnitType t : List.of(UnitType.SULTAN, UnitType.EMPEROR)) {
            rejected(g, A, GameCommand.train(keepA, t), COMMANDER_NOT_TRAINABLE);
            rejected(g, B, GameCommand.train(keepB, t), COMMANDER_NOT_TRAINABLE);
        }
    }

    /** AC-17: the Keep trains only the Worker. */
    static void ac17_keepTrainsOnlyWorker() throws Exception {
        var g = official();
        long k = keep(g, A).buildingId();
        for (UnitType t : List.of(UnitType.SWORDSMAN, UnitType.ARCHER, UnitType.HORSE_ARCHER, UnitType.ARTILLERY)) {
            GameSnapshot before = g.snapshot();
            require(!g.execute(A, GameCommand.train(k, t)).accepted(), "Keep must not train " + t);
            eq(before, g.snapshot());
        }
        require(g.execute(A, GameCommand.train(k, UnitType.WORKER)).accepted(), "Keep trains a Worker");
    }

    /** AC-17 / SRS: queue holds 5; Worker costs Food 50; 6th is refused and stock never goes negative. */
    static void ac17_queueLimitFiveAndStockNeverNegative() throws Exception {
        var g = official();
        long k = keep(g, A).buildingId();
        for (int i = 1; i <= 5; i++) {
            require(g.execute(A, GameCommand.train(k, UnitType.WORKER)).accepted(), "worker " + i);
            eq(300 - 50 * i, stock(g, A, ResourceType.FOOD));
        }
        eq(5, player(g, A).reservedPopulation());
        rejected(g, A, GameCommand.train(k, UnitType.WORKER), QUEUE_FULL);
        eq(50, stock(g, A, ResourceType.FOOD));
        for (ResourceType r : ResourceType.values()) require(stock(g, A, r) >= 0, "negative stock " + r);
    }

    /** AC-07 / SRS: Barracks costs Wood 150 + Stone 100, is 2x2 and takes 10 s; overlap and out-of-bounds are refused. */
    static void ac07_buildingPlacement() throws Exception {
        var g = official();
        long w = worker(g, A);
        Building k = keep(g, A);
        rejected(g, A, GameCommand.build(w, BuildingType.BARRACKS, k.footprintTopLeft()), INVALID_POSITION); // overlaps the Keep
        rejected(g, A, GameCommand.build(w, BuildingType.BARRACKS, new GridCell(-1, -1)), INVALID_POSITION);
        rejected(g, A, GameCommand.build(w, BuildingType.BARRACKS, new GridCell(159, 159)), INVALID_POSITION); // 2x2 leaves the map
        GridCell free = freeBarracksSite(g, A, w);
        int wood = stock(g, A, ResourceType.WOOD), stone = stock(g, A, ResourceType.STONE);
        var r = g.execute(A, GameCommand.build(w, BuildingType.BARRACKS, free));
        require(r.accepted(), "legal placement: " + r);
        eq(wood - 150, stock(g, A, ResourceType.WOOD));
        eq(stone - 100, stock(g, A, ResourceType.STONE));
        Building b = g.snapshot().buildings().stream().filter(x -> x.buildingId() == r.entityId()).findFirst().orElseThrow();
        eq(2, b.footprintW()); eq(2, b.footprintH());
        eq(800, b.maxHp());
        eq(10 * 20, b.requiredBuildTicks()); // 10 s at 20 Hz
    }

    /**
     * AC-27 / AC-29: the catalogue holds 10 unit entries (5 per faction: 4 trainable types + 1 commander) and
     * 22 building entries (10 common types + 1 own religious building = 11 per faction). Expected values come from the SRS.
     */
    static void ac27_ac29_catalogueCounts() throws Exception {
        GameConfig cfg = ConfigLoader.loadGameConfigFromResource("config/game-config.json");
        eq(2, cfg.factions.size());
        int units = 0, buildings = 0;
        for (var e : cfg.factions.entrySet()) {
            var list = e.getValue().units;
            eq(5, list.size());
            long trainable = list.stream().filter(u -> cfg.units.get(u).trainable).count();
            eq(4L, trainable);                       // AC-27: 4 trainable types per faction, 2 x 4 = 8
            eq(1L, list.stream().filter(u -> !cfg.units.get(u).trainable).count()); // the commander
            for (String u : list) require(cfg.units.containsKey(u), "unit entry exists: " + u);
            units += list.size();
            int own = 0;
            for (BuildingConfig b : cfg.buildings.values())
                if (b.faction == null || "BOTH".equals(b.faction) || b.faction.equals(e.getKey())) own++;
            eq(11, own);
            buildings += own;
        }
        eq(10, units);
        eq(22, buildings);
    }

    /** AC-11: a player (also with the same faction) can never command enemy units or buildings. */
    static void ac11_cannotCommandEnemy() throws Exception {
        for (FactionType fb : List.of(FactionType.BYZANTINE, FactionType.OTTOMAN)) {
            var g = official(FactionType.OTTOMAN, fb);
            rejected(g, A, GameCommand.move(worker(g, B), new GridCell(10, 10)), NOT_OWNER);
            rejected(g, A, GameCommand.train(keep(g, B).buildingId(), UnitType.WORKER), NOT_OWNER);
            rejected(g, B, GameCommand.stop(worker(g, A)), NOT_OWNER);
        }
    }

    /** AC-18: a confirmed surrender loses at once; the match is frozen and later commands are refused. */
    static void ac18_surrender() throws Exception {
        var g = official();
        require(g.execute(A, GameCommand.surrender()).accepted(), "surrender accepted");
        g.advanceTick();
        var s = g.snapshot();
        eq(GameSnapshot.Status.FINISHED, s.status());
        eq(B, s.outcome().winnerPlayerId());
        eq(GameSnapshot.EndReason.SURRENDER, s.outcome().resultReason());
        rejected(g, A, GameCommand.move(worker(g, A), new GridCell(10, 10)), MATCH_ENDED);
    }

    /**
     * AC-12 / FR-061, team rule DF-2: a surrender that is processed one Tick before the 30 s disconnect timeout of the
     * other side ends the match for the surrendering side; the late timeout is refused and changes nothing.
     */
    static void ac12_surrenderOneTickBeforeTimeout() throws Exception {
        for (String[] pair : new String[][]{{A, B}, {B, A}}) {
            String surrenderer = pair[0], other = pair[1];
            var g = official();
            require(g.execute(surrenderer, GameCommand.surrender()).accepted(), "surrender accepted");
            g.advanceTick();
            eq(other, g.snapshot().outcome().winnerPlayerId());
            eq(GameSnapshot.EndReason.SURRENDER, g.snapshot().outcome().resultReason());
            var frozen = g.snapshot();
            var late = g.disconnectTimeout(other);
            require(!late.accepted(), "the late timeout must be refused");
            eq(MATCH_ENDED, late.code());
            g.advanceTick();
            eq(frozen, g.snapshot());
        }
    }

    /** AC-12 / FR-061, team rule DF-3: the mirror case - the timeout comes one Tick first, so the disconnected side loses. */
    static void ac12_timeoutOneTickBeforeSurrender() throws Exception {
        for (String[] pair : new String[][]{{A, B}, {B, A}}) {
            String disconnected = pair[0], other = pair[1];
            var g = official();
            require(g.disconnectTimeout(disconnected).accepted(), "timeout accepted");
            g.advanceTick();
            eq(other, g.snapshot().outcome().winnerPlayerId());
            eq(GameSnapshot.EndReason.DISCONNECT_TIMEOUT, g.snapshot().outcome().resultReason());
            var frozen = g.snapshot();
            rejected(g, other, GameCommand.surrender(), MATCH_ENDED);
            g.advanceTick();
            eq(frozen, g.snapshot());
        }
    }

    /**
     * AC-07 / team rule RB-7: RESUME_BUILD finishes the building with the remaining build time only. Progress that was already
     * made is kept, the sum of all further progress is exactly (required - done), and nothing is charged a second time.
     */
    static void ac07_resumeBuildsOnlyRemainingTime() throws Exception {
        var g = official();
        long w = worker(g, A);
        long w2 = units(g, A).stream().filter(u -> u.type() == UnitType.WORKER).reduce((x, y) -> y).orElseThrow().unitId();
        require(w != w2, "two different workers are needed");
        var r = g.execute(A, GameCommand.build(w, BuildingType.BARRACKS, freeBarracksSite(g, A, w)));
        require(r.accepted(), "build accepted: " + r);
        long id = r.entityId();
        int required = building(g, id).requiredBuildTicks();
        eq(200, required);
        int guardStart = 0; // the builder first walks to the site; wait until real progress exists
        while (building(g, id).buildTicks() < 60 && guardStart++ < 2000) g.advanceTick();
        require(g.execute(A, GameCommand.stop(w)).accepted(), "stop accepted");
        int done = building(g, id).buildTicks();
        require(done >= 60 && done < required, "partial progress expected, was " + done);
        for (int i = 0; i < 40; i++) g.advanceTick();
        eq(done, building(g, id).buildTicks()); // paused: nothing moves while nobody builds
        int wood = stock(g, A, ResourceType.WOOD), stone = stock(g, A, ResourceType.STONE);
        require(g.execute(A, GameCommand.resume(w2, id)).accepted(), "resume accepted");
        int growth = 0, guard = 0;
        while (!building(g, id).complete() && guard++ < 2000) {
            int before = building(g, id).buildTicks();
            g.advanceTick();
            growth += building(g, id).buildTicks() - before;
        }
        require(building(g, id).complete(), "the resumed building must complete");
        eq(required - done, growth); // remaining time only, never the full 200 Ticks again
        eq(wood, stock(g, A, ResourceType.WOOD));
        eq(stone, stock(g, A, ResourceType.STONE));
    }

    /** AC-18 / SRS: 30 minutes = 36,000 ticks at 20 Hz ends as a draw, and the clock stops. */
    static void ac18_thirtyMinuteDraw() throws Exception {
        var g = official();
        int guard = 0;
        while (g.snapshot().status() == GameSnapshot.Status.IN_GAME && guard++ < 40_000) g.advanceTick();
        var s = g.snapshot();
        eq(GameSnapshot.Status.FINISHED, s.status());
        require(s.outcome().draw(), "time limit is a draw");
        eq(GameSnapshot.EndReason.DRAW_TIME_LIMIT, s.outcome().resultReason());
        eq(36_000L, s.outcome().endTick());
        long frozen = s.tick();
        for (int i = 0; i < 10; i++) g.advanceTick();
        eq(frozen, g.snapshot().tick());
    }

    interface Check { void run() throws Exception; }
    private static int passed, failed;
    private static void run(String name, Check c) {
        try { c.run(); passed++; System.out.println("PASS " + name); }
        catch (Throwable t) { failed++; System.out.println("FAIL " + name + ": " + t); }
    }

    public static void main(String[] args) {
        run("AC-06 starting resources", AcceptanceCriteriaChecks::ac06_startingResources);
        run("AC-05/06 every resource node reachable by both players", AcceptanceCriteriaChecks::ac05_allResourceNodesReachableByBothPlayers);
        run("AC-05 initial objects and 180-degree Keep symmetry", AcceptanceCriteriaChecks::ac05_initialObjectsAndSymmetry);
        run("AC-19 official versions and map hash", AcceptanceCriteriaChecks::ac19_officialVersionsAndHash);
        run("AC-26/28 same faction, one commander each", AcceptanceCriteriaChecks::ac26_ac28_sameFactionHasOneCommanderEach);
        run("AC-28 commander never trainable", AcceptanceCriteriaChecks::ac28_commanderNeverTrainable);
        run("AC-17 Keep trains only Worker", AcceptanceCriteriaChecks::ac17_keepTrainsOnlyWorker);
        run("AC-17 queue of 5, stock never negative", AcceptanceCriteriaChecks::ac17_queueLimitFiveAndStockNeverNegative);
        run("AC-07 building placement and cost", AcceptanceCriteriaChecks::ac07_buildingPlacement);
        run("AC-27/29 catalogue: 10 units, 22 buildings, 4 trainable per faction", AcceptanceCriteriaChecks::ac27_ac29_catalogueCounts);
        run("AC-11 cannot command enemy", AcceptanceCriteriaChecks::ac11_cannotCommandEnemy);
        run("AC-18 surrender", AcceptanceCriteriaChecks::ac18_surrender);
        run("AC-12 surrender one Tick before timeout (DF-2)", AcceptanceCriteriaChecks::ac12_surrenderOneTickBeforeTimeout);
        run("AC-12 timeout one Tick before surrender (DF-3)", AcceptanceCriteriaChecks::ac12_timeoutOneTickBeforeSurrender);
        run("AC-07 resume build, remaining time only (RB-7)", AcceptanceCriteriaChecks::ac07_resumeBuildsOnlyRemainingTime);
        run("AC-18 thirty minute draw", AcceptanceCriteriaChecks::ac18_thirtyMinuteDraw);
        System.out.println("TOTAL: " + passed + " PASSED, " + failed + " FAILED");
        if (failed > 0) System.exit(1);
    }
}
