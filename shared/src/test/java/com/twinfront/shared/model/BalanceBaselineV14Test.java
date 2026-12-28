package com.twinfront.shared.model;

import org.junit.jupiter.api.Test;
import static com.twinfront.shared.model.TestSupport.assertCost;
import static org.junit.jupiter.api.Assertions.*;

/** Every number of SRS V1.4 section 7.3 (Lords Of Kings) must be present in game-config.json. */
class BalanceBaselineV14Test {

    @Test void globalSettings() throws Exception {
        GameConfig c = TestSupport.cfg();
        assertEquals("1.4", c.version);
        assertFalse(c.provisional);
        assertEquals(20, c.tickRate);
        assertEquals(50, c.tickMs);
        assertEquals(10, c.snapshotHz);
        assertEquals(2, c.snapshotEveryTicks);
        assertEquals(30, c.maxMatchMinutes);
        assertEquals(36000, c.maxMatchTicks);
        assertEquals(30, c.victory.maxMatchMinutes);
        assertEquals(30, c.reconnectWindowSeconds);
        assertEquals(200, c.maxPopulation);
        assertEquals(5, c.maxTrainingQueue);
        assertEquals(5, c.workerGatherIntervalSeconds);
        assertEquals(10, c.workerGatherAmount);
        assertEquals(6, c.roomIdLength);
        assertEquals(6, c.commanderAutoExitRange);
        assertTrue(c.sameFactionAllowed);
        assertTrue(c.commanderInitial);
        assertFalse(c.commanderTrainable);
        assertTrue(c.keepTrainsOnlyWorker);
        assertCost(c.startingResources, 300, 200, 300, 200, 200);
    }

    @Test void unitsMatchSrs() throws Exception {
        GameConfig c = TestSupport.cfg();
        UnitConfig w = c.units.get("worker");
        assertEquals(60, w.hp); assertEquals(0, w.attack); assertEquals(2, w.moveSpeed); assertEquals(6, w.trainingTimeSeconds);
        assertCost(w.cost, 0, 0, 50, 0, 0);

        UnitConfig s = c.units.get("swordsman");
        assertEquals(150, s.hp); assertEquals(20, s.attack); assertEquals(1, s.attackRange);
        assertEquals(1000, s.attackCooldownMs); assertEquals(2, s.moveSpeed); assertEquals(8, s.trainingTimeSeconds);
        assertCost(s.cost, 0, 0, 50, 0, 0);

        UnitConfig a = c.units.get("archer");
        assertEquals(90, a.hp); assertEquals(15, a.attack); assertEquals(5, a.attackRange);
        assertEquals(1500, a.attackCooldownMs); assertEquals(2, a.moveSpeed); assertEquals(10, a.trainingTimeSeconds);
        assertCost(a.cost, 30, 0, 60, 0, 0);

        UnitConfig h = c.units.get("horseArcher");
        assertEquals(120, h.hp); assertEquals(15, h.attack); assertEquals(5, h.attackRange);
        assertEquals(1500, h.attackCooldownMs); assertEquals(3, h.moveSpeed); assertEquals(10, h.trainingTimeSeconds);
        assertCost(h.cost, 30, 0, 65, 20, 0);

        UnitConfig g = c.units.get("artillery");
        assertEquals(180, g.hp); assertEquals(60, g.attack); assertEquals(8, g.attackRange);
        assertEquals(4000, g.attackCooldownMs); assertEquals(1, g.moveSpeed); assertEquals(18, g.trainingTimeSeconds);
        assertCost(g.cost, 100, 0, 0, 40, 60);

        for (String id : new String[]{"sultan", "emperor"}) {
            UnitConfig k = c.units.get(id);
            assertEquals(300, k.hp, id); assertEquals(30, k.attack, id); assertEquals(1, k.attackRange, id);
            assertEquals(1000, k.attackCooldownMs, id); assertEquals(2, k.moveSpeed, id);
            assertFalse(k.trainable, id);
            assertNull(k.trainingBuilding, id);
            assertEquals(0, k.trainingTimeSeconds, id);
            assertTrue(k.cost.values().stream().allMatch(v -> v == 0), id);
            assertEquals(1, k.populationCost, id);
        }
        for (UnitConfig u : c.units.values()) assertEquals(1, u.populationCost);
    }

    @Test void buildingsMatchSrs() throws Exception {
        GameConfig c = TestSupport.cfg();
        check(c.buildings.get("keep"), 2000, 3, 3, 0, 0, 0, 0, 0, 0);
        check(c.buildings.get("barracks"), 800, 2, 2, 10, 150, 100, 0, 0, 0);
        check(c.buildings.get("wall"), 500, 1, 1, 3, 20, 10, 0, 0, 0);
        check(c.buildings.get("tower"), 700, 1, 1, 8, 100, 100, 0, 0, 0);
        check(c.buildings.get("stable"), 700, 2, 2, 8, 100, 60, 0, 0, 0);
        check(c.buildings.get("siegeWorkshop"), 900, 2, 2, 12, 140, 80, 0, 0, 40);
        check(c.buildings.get("mosque"), 700, 2, 2, 8, 80, 80, 0, 0, 0);
        check(c.buildings.get("church"), 700, 2, 2, 8, 80, 80, 0, 0, 0);
        check(c.buildings.get("blacksmith"), 600, 2, 2, 8, 60, 40, 0, 0, 20);
        check(c.buildings.get("marketplace"), 600, 2, 2, 8, 80, 40, 0, 0, 0);
        check(c.buildings.get("residentialHouse"), 400, 1, 1, 5, 40, 20, 0, 0, 0);
        check(c.buildings.get("gate"), 600, 1, 1, 6, 40, 20, 0, 0, 0);

        BuildingConfig t = c.buildings.get("tower");
        assertEquals(25, t.attack); assertEquals(6, t.attackRange); assertEquals(1500, t.attackCooldownMs);
        assertEquals(1, c.buildings.get("keep").maxPerPlayer);
        assertEquals(2, c.buildings.get("barracks").maxPerPlayer);
        assertEquals(4, t.maxPerPlayer);
        assertEquals(2, c.buildings.get("stable").maxPerPlayer);
        assertEquals(2, c.buildings.get("siegeWorkshop").maxPerPlayer);
    }

    @Test void trainingSourcesMatchSrs() throws Exception {
        GameConfig c = TestSupport.cfg();
        assertEquals(java.util.List.of("worker"), c.buildings.get("keep").trains);
        assertEquals(java.util.List.of("swordsman", "archer"), c.buildings.get("barracks").trains);
        assertEquals(java.util.List.of("horseArcher"), c.buildings.get("stable").trains);
        assertEquals(java.util.List.of("artillery"), c.buildings.get("siegeWorkshop").trains);
        for (var e : c.buildings.entrySet()) {
            for (String u : e.getValue().trains) {
                assertNotEquals("sultan", u, e.getKey());
                assertNotEquals("emperor", u, e.getKey());
            }
        }
    }

    @Test void noCandidateValuesLeft() throws Exception {
        GameConfig c = TestSupport.cfg();
        for (var e : c.units.entrySet()) assertFalse(e.getValue().provisional, "unit " + e.getKey());
        for (var e : c.buildings.entrySet()) assertFalse(e.getValue().provisional, "building " + e.getKey());
    }

    private static void check(BuildingConfig b, int hp, int w, int h, int buildTime,
                              int wood, int stone, int food, int gold, int iron) {
        assertEquals(hp, b.hp); assertEquals(w, b.footprintW); assertEquals(h, b.footprintH);
        assertEquals(buildTime, b.buildTimeSeconds);
        assertCost(b.cost, wood, stone, food, gold, iron);
    }
}
