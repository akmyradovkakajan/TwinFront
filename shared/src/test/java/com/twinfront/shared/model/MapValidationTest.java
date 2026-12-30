package com.twinfront.shared.model;

import org.junit.jupiter.api.Test;
import static com.twinfront.shared.model.TestSupport.assertMapRejected;
import static com.twinfront.shared.model.TestSupport.assertMapRejectedWithConfig;
import static org.junit.jupiter.api.Assertions.*;

/** Map legality: resources, initial objects, terrain, symmetry and reachability (SRS V1.4 DR-03 / DR-05). */
class MapValidationTest {

    private static MapConfig.TerrainArea area(String type, int x, int y, int w, int h, boolean walkable, boolean buildable) {
        MapConfig.TerrainArea t = new MapConfig.TerrainArea();
        t.type = type; t.x = x; t.y = y; t.w = w; t.h = h; t.walkable = walkable; t.buildable = buildable;
        return t;
    }

    // ---------------------------------------------------------------- the shipped map
    @Test void shippedMapAndConfigAreValid() throws Exception {
        assertDoesNotThrow(() -> ConfigLoader.validateAll(TestSupport.cfg(), TestSupport.map()));
    }

    @Test void resourceCountIsNotFixed() throws Exception {
        // the number of nodes is chosen by the map maker: a smaller mirrored map is still legal
        MapConfig m = TestSupport.map();
        assertFalse(m.resources.isEmpty());
        assertEquals(0, m.resources.size() % 2, "mirrored nodes come in pairs");
    }

    // ---------------------------------------------------------------- basic fields
    @Test void wrongSizeRejected() throws Exception { assertMapRejected(m -> m.width = 64, "Map must be 160x160"); }
    @Test void oldSizeRejected() throws Exception { assertMapRejected(m -> { m.width = 64; m.height = 64; }, "Map must be 160x160"); }
    @Test void wrongTileSizeRejected() throws Exception { assertMapRejected(m -> m.tileSize = 32, "Tile size must be 64x32"); }
    @Test void wrongSymmetryRejected() throws Exception { assertMapRejected(m -> m.symmetry = "none", "symmetry must be 180"); }
    @Test void missingVersionRejected() throws Exception { assertMapRejected(m -> m.version = " ", "Missing map version"); }
    @Test void missingIdRejected() throws Exception { assertMapRejected(m -> m.id = null, "Missing map id"); }

    // ---------------------------------------------------------------- resources
    @Test void invalidResourceTypeRejected() throws Exception { assertMapRejected(m -> m.resources.get(0).type = "unobtainium", "Invalid resource type"); }
    @Test void missingResourceTypeRejected() throws Exception { assertMapRejected(m -> m.resources.get(0).type = "", "Missing resource type"); }
    @Test void zeroStockRejected() throws Exception { assertMapRejected(m -> m.resources.get(0).amount = 0, "Invalid resource amount"); }
    @Test void negativeStockRejected() throws Exception { assertMapRejected(m -> m.resources.get(0).amount = -400, "Invalid resource amount"); }
    @Test void resourceOutOfBoundsRejected() throws Exception { assertMapRejected(m -> m.resources.get(0).x = 160, "resource out of bounds"); }
    @Test void negativeCoordinateRejected() throws Exception { assertMapRejected(m -> m.resources.get(0).y = -1, "resource out of bounds"); }
    @Test void overlappingResourcesRejected() throws Exception {
        assertMapRejected(m -> { m.resources.get(1).x = m.resources.get(0).x; m.resources.get(1).y = m.resources.get(0).y; }, "Resource overlap");
    }
    @Test void everyResourceTypeMustExist() throws Exception {
        assertMapRejected(m -> m.resources.removeIf(r -> "iron".equals(r.type)), "no resource node of type iron");
    }
    @Test void mirroredStockMustMatch() throws Exception {
        assertMapRejected(m -> m.resources.get(0).amount += 100, "no matching mirror node");
    }
    @Test void mirroredTypeMustMatch() throws Exception {
        assertMapRejected(m -> { MapConfig.ResourceNode r = m.resources.get(0); r.type = "wood".equals(r.type) ? "stone" : "wood"; }, "no matching mirror node");
    }
    @Test void unpairedResourceRejected() throws Exception { assertMapRejected(m -> m.resources.remove(1), "no matching mirror node"); }
    @Test void noResourcesRejected() throws Exception { assertMapRejected(m -> m.resources.clear(), "Map must have resource nodes"); }
    @Test void resourceOnWorkerRejected() throws Exception {
        assertMapRejected(m -> { m.resources.get(0).x = m.initialUnits.get(0).x; m.resources.get(0).y = m.initialUnits.get(0).y; }, "overlaps a unit or commander");
    }
    @Test void resourceOnWaterRejected() throws Exception {
        // A node AND its mirror node are moved onto a pair of mirrored water cells, so the mirror rule stays satisfied
        // and only the water rule can fire (before edition 13 such a map was accepted).
        assertMapRejected(m -> {
            String[][] t = new String[m.width][m.height];
            for (MapConfig.TerrainArea a : m.terrain)   // later areas override earlier ones
                for (int x = a.x; x < a.x + a.w; x++) for (int y = a.y; y < a.y + a.h; y++) t[x][y] = a.type;
            int[] water = null;
            for (int x = 0; x < m.width && water == null; x++)
                for (int y = 0; y < m.height; y++)
                    if ("water".equals(t[x][y]) && "water".equals(t[m.width - 1 - x][m.height - 1 - y])) { water = new int[]{x, y}; break; }
            assertNotNull(water, "the shipped map must have a pair of mirrored water cells for this test");
            MapConfig.ResourceNode a = m.resources.get(0), b = null;
            for (MapConfig.ResourceNode r : m.resources)
                if (r != a && r.x == m.width - 1 - a.x && r.y == m.height - 1 - a.y) b = r;
            assertNotNull(b, "mirror node of resource 0");
            a.x = water[0];
            a.y = water[1];
            b.x = m.width - 1 - water[0];
            b.y = m.height - 1 - water[1];
        }, "is on water");
    }
    @Test void resourceInsideKeepRejected() throws Exception {
        // (17,17) lies inside the 3x3 Keep at (16,16); mirror node moved too so only the footprint rule fires
        assertMapRejectedWithConfig(m -> {
            MapConfig.ResourceNode a = m.resources.get(0), b = m.resources.get(1);
            a.x = 17; a.y = 17; b.x = 159 - 17; b.y = 159 - 17; b.type = a.type; b.amount = a.amount;
        }, "overlaps building keep");
    }

    // ---------------------------------------------------------------- initial workers / keeps / commanders
    @Test void wrongWorkerCountRejected() throws Exception { assertMapRejected(m -> m.initialUnits.remove(0), "exactly 4 initial workers"); }
    @Test void unbalancedWorkersRejected() throws Exception { assertMapRejected(m -> m.initialUnits.get(0).ownerSlot = 2, "exactly 2 initial workers"); }
    @Test void invalidWorkerSlotRejected() throws Exception { assertMapRejected(m -> m.initialUnits.get(0).ownerSlot = 3, "Invalid worker ownerSlot"); }
    @Test void nonWorkerInitialUnitRejected() throws Exception { assertMapRejected(m -> m.initialUnits.get(0).type = "swordsman", "Initial unit must be worker"); }
    @Test void workerOutOfBoundsRejected() throws Exception { assertMapRejected(m -> m.initialUnits.get(0).x = 200, "initialUnit out of bounds"); }
    @Test void asymmetricWorkerRejected() throws Exception { assertMapRejected(m -> m.initialUnits.get(0).x += 1, "Initial workers are not 180-symmetric"); }
    @Test void workersOnSameCellRejected() throws Exception {
        assertMapRejected(m -> { m.initialUnits.get(1).x = m.initialUnits.get(0).x; m.initialUnits.get(1).y = m.initialUnits.get(0).y; }, "Initial objects overlap");
    }
    @Test void workerInsideKeepRejected() throws Exception {
        assertMapRejectedWithConfig(m -> {
            m.initialUnits.get(0).x = 17; m.initialUnits.get(0).y = 17;          // inside Keep (16..18)
            for (MapConfig.InitialUnit u : m.initialUnits) if (u.ownerSlot == 2 && u.x == 140 && u.y == 143) { u.x = 159 - 17; u.y = 159 - 17; }
        }, "overlaps building keep");
    }
    @Test void missingCommanderRejected() throws Exception { assertMapRejected(m -> m.initialCommanders.remove(0), "exactly 2 initial commanders"); }
    @Test void nullCommandersRejected() throws Exception { assertMapRejected(m -> m.initialCommanders = null, "exactly 2 initial commanders"); }
    @Test void duplicateCommanderSlotRejected() throws Exception { assertMapRejected(m -> m.initialCommanders.get(1).ownerSlot = 1, "Duplicate commander for slot 1"); }
    @Test void commanderOutOfBoundsRejected() throws Exception { assertMapRejected(m -> m.initialCommanders.get(0).y = -3, "initialCommander out of bounds"); }
    @Test void commanderOnWorkerRejected() throws Exception {
        assertMapRejected(m -> { m.initialCommanders.get(0).x = m.initialUnits.get(0).x; m.initialCommanders.get(0).y = m.initialUnits.get(0).y; }, "Initial objects overlap");
    }
    @Test void asymmetricCommanderRejected() throws Exception { assertMapRejected(m -> m.initialCommanders.get(1).x += 1, "Initial commanders are not 180-symmetric"); }
    @Test void commanderInsideKeepRejected() throws Exception {
        assertMapRejectedWithConfig(m -> { m.initialCommanders.get(0).x = 17; m.initialCommanders.get(0).y = 17;
                                           m.initialCommanders.get(1).x = 142; m.initialCommanders.get(1).y = 142; }, "Commander at 17,17 overlaps building keep");
    }
    @Test void extraKeepRejected() throws Exception { assertMapRejected(m -> m.initialBuildings.add(m.initialBuildings.get(0)), "exactly 2 initial buildings"); }
    @Test void duplicateKeepSlotRejected() throws Exception { assertMapRejected(m -> m.initialBuildings.get(1).ownerSlot = 1, "Duplicate keep for slot 1"); }
    @Test void nonKeepInitialBuildingRejected() throws Exception { assertMapRejected(m -> m.initialBuildings.get(0).type = "barracks", "Initial building must be keep"); }
    @Test void asymmetricKeepRejected() throws Exception { assertMapRejectedWithConfig(m -> m.initialBuildings.get(1).x -= 1, "not 180-symmetric"); }
    @Test void keepFootprintOutOfBoundsRejected() throws Exception {
        assertMapRejectedWithConfig(m -> { m.initialBuildings.get(0).x = 159; m.initialBuildings.get(0).y = 159; }, "footprint out of bounds");
    }
    @Test void spawnPointMustEqualKeepAnchor() throws Exception {
        assertMapRejectedWithConfig(m -> m.spawnPoints.get(0).x += 1, "Spawn point of slot 1 must equal its Keep anchor");
    }
    @Test void wrongSpawnPointCountRejected() throws Exception { assertMapRejected(m -> m.spawnPoints.remove(0), "exactly 2 spawn points"); }
    @Test void duplicateSpawnSlotRejected() throws Exception { assertMapRejected(m -> m.spawnPoints.get(1).slot = 1, "Duplicate spawn slot"); }

    // ---------------------------------------------------------------- terrain
    @Test void unknownTerrainTypeRejected() throws Exception { assertMapRejected(m -> m.terrain.get(1).type = "lava", "Unknown terrain type: lava"); }
    @Test void walkableWaterRejected() throws Exception {
        assertMapRejected(m -> { for (MapConfig.TerrainArea t : m.terrain) if ("water".equals(t.type)) t.walkable = true; }, "Terrain water must have walkable=false");
    }
    @Test void buildableBridgeRejected() throws Exception {
        assertMapRejected(m -> { for (MapConfig.TerrainArea t : m.terrain) if ("bridge".equals(t.type)) t.buildable = true; }, "Terrain bridge must have");
    }
    @Test void unwalkableGrassRejected() throws Exception { assertMapRejected(m -> m.terrain.get(0).walkable = false, "Terrain grass must have"); }
    @Test void terrainOutOfBoundsRejected() throws Exception { assertMapRejected(m -> m.terrain.get(1).x = 158, "Terrain area out of bounds"); }
    @Test void terrainWithZeroSizeRejected() throws Exception { assertMapRejected(m -> m.terrain.get(1).w = 0, "non-positive size"); }
    @Test void uncoveredTerrainRejected() throws Exception { assertMapRejected(m -> m.terrain.remove(0), "Terrain does not cover cell"); }
    @Test void asymmetricTerrainRejected() throws Exception { assertMapRejected(m -> m.terrain.get(1).x += 1, "Terrain not 180-symmetric"); }
    @Test void missingTerrainRejected() throws Exception { assertMapRejected(m -> m.terrain = null, "Map must define terrain"); }

    // ---------------------------------------------------------------- reachability
    @Test void blockedMapRejected() throws Exception {
        // a symmetric rock wall (rows 79-80) across the whole map separates the two players
        assertMapRejectedWithConfig(m -> m.terrain.add(area("rock", 0, 79, 160, 2, false, false)), "No walkable path");
    }
    @Test void bridgeKeepsPathOpen() throws Exception {
        // same wall with a symmetric 2-cell gap in the middle: still connected
        assertDoesNotThrow(() -> {
            GameConfig c = TestSupport.cfg();
            MapConfig m = TestSupport.map();
            m.terrain.add(area("rock", 0, 79, 160, 2, false, false));
            m.terrain.add(area("bridge", 79, 79, 2, 2, true, false));
            ConfigLoader.validateAll(c, m);
        });
    }
    @Test void enclosedResourceRejected() throws Exception {
        // surround the wood node (24,12) and its mirror (135,147) with rock: unreachable resource
        assertMapRejectedWithConfig(m -> {
            int[][] spots = {{24, 12}, {135, 147}};
            for (int[] s : spots) {
                m.terrain.add(area("rock", s[0] - 1, s[1] - 1, 3, 1, false, false));
                m.terrain.add(area("rock", s[0] - 1, s[1] + 1, 3, 1, false, false));
                m.terrain.add(area("rock", s[0] - 1, s[1], 1, 1, false, false));
                m.terrain.add(area("rock", s[0] + 1, s[1], 1, 1, false, false));
            }
        }, "is unreachable");
    }
}
