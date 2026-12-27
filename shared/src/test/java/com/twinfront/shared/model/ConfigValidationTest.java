package com.twinfront.shared.model;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConfigValidationTest {
    @Test void loadsValidConfigAndMap() throws Exception {
        GameConfig cfg = ConfigLoader.loadGameConfigFromResource("config/game-config.json");
        MapConfig map = ConfigLoader.loadMapFromResource("maps/default.json");
        assertNotNull(cfg); assertNotNull(map);
        assertEquals("Lords Of Kings", cfg.gameName);
        assertEquals("1.4", cfg.version);
        assertEquals(200, cfg.maxPopulation);
        assertEquals(5, cfg.maxTrainingQueue);
        assertEquals(1, cfg.commanderMaxAliveOrQueued);
        assertEquals(5, cfg.workerGatherIntervalSeconds);
        assertEquals(10, cfg.workerGatherAmount);
        assertEquals(36000, cfg.maxMatchTicks);
        assertEquals(30, cfg.maxMatchMinutes);
        assertEquals(6, cfg.roomIdLength);
        assertTrue(cfg.roomIdNumeric);
        assertTrue(cfg.sameFactionAllowed);
        assertTrue(cfg.commanderInitial);
        assertFalse(cfg.commanderTrainable);
        assertTrue(cfg.commanderGarrison);
        assertEquals(6, cfg.commanderAutoExitRange);
        assertTrue(cfg.keepTrainsOnlyWorker);
        assertEquals(1, cfg.buildings.get("keep").trains.size());
        assertEquals("worker", cfg.buildings.get("keep").trains.get(0));
        assertEquals(160, map.width); assertEquals(160, map.height);
        assertEquals(64, map.tileSize); assertEquals(32, map.tileHeight);
        assertEquals("180", map.symmetry);
        assertFalse(map.resources.isEmpty()); // node count is chosen by the map maker (SRS V1.4 FR-022)
        assertEquals(0, cfg.units.get("worker").attack);
        assertEquals(60, cfg.units.get("worker").hp);
        assertEquals(2, cfg.units.get("worker").moveSpeed);
        assertEquals(6, cfg.units.get("worker").trainingTimeSeconds);
        assertEquals(2000, cfg.buildings.get("keep").hp);
        assertEquals(800, cfg.buildings.get("barracks").hp);
        assertEquals(500, cfg.buildings.get("wall").hp);
        assertEquals(700, cfg.buildings.get("tower").hp);
        assertEquals(1, cfg.buildings.get("residentialHouse").footprintW);
        assertEquals(1, cfg.buildings.get("gate").footprintW);
        assertEquals(25, cfg.buildings.get("tower").attack);
        assertEquals(6, cfg.buildings.get("tower").attackRange);
        assertEquals(1500, cfg.buildings.get("tower").attackCooldownMs);
    }

    @Test void rejectsInvalidCost() throws Exception {
        // a valid config with one negative cost must be rejected because of that cost
        TestSupport.assertConfigRejected(c -> c.units.get("worker").cost.put("food", -1), "Negative cost for unit worker");
    }
}
