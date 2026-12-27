package com.twinfront.shared.model;

import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class MapSymmetryTest {
    @Test void keepsAre180SymmetricWithFootprint() throws Exception {
        GameConfig cfg = ConfigLoader.loadGameConfigFromResource("config/game-config.json");
        MapConfig map = ConfigLoader.loadMapFromResource("maps/default.json");
        BuildingConfig keep = cfg.buildings.get("keep");
        assertEquals(2, map.initialBuildings.size());
        MapConfig.InitialBuilding a = map.initialBuildings.get(0);
        MapConfig.InitialBuilding b = map.initialBuildings.get(1);
        assertEquals(map.width - a.x - keep.footprintW, b.x);
        assertEquals(map.height - a.y - keep.footprintH, b.y);
    }

    @Test void resourcesHaveNoOverlap() throws Exception {
        MapConfig map = ConfigLoader.loadMapFromResource("maps/default.json");
        assertFalse(map.resources.isEmpty());
        Set<String> seen = new HashSet<>();
        for (MapConfig.ResourceNode r : map.resources) {
            String k = r.x + "," + r.y;
            assertTrue(seen.add(k), "Overlap at " + k);
        }
    }

    @Test void terrainIs180Symmetric() throws Exception {
        MapConfig map = ConfigLoader.loadMapFromResource("maps/default.json");
        Set<String> areas = new HashSet<>();
        for (MapConfig.TerrainArea t : map.terrain) areas.add(t.type + ":" + t.x + "," + t.y + "," + t.w + "," + t.h);
        for (MapConfig.TerrainArea t : map.terrain) {
            if ("grass".equals(t.type) && t.w == map.width && t.h == map.height) continue;
            int sx = map.width - t.x - t.w;
            int sy = map.height - t.y - t.h;
            String sym = t.type + ":" + sx + "," + sy + "," + t.w + "," + t.h;
            assertTrue(areas.contains(sym), "Missing symmetric terrain for " + t.type + " at " + t.x + "," + t.y);
        }
    }

    @Test void initialWorkersDoNotOverlapKeepFootprint() throws Exception {
        GameConfig cfg = ConfigLoader.loadGameConfigFromResource("config/game-config.json");
        MapConfig map = ConfigLoader.loadMapFromResource("maps/default.json");
        BuildingConfig keep = cfg.buildings.get("keep");
        for (MapConfig.InitialBuilding b : map.initialBuildings) {
            if (!"keep".equals(b.type)) continue;
            int kx = b.x, ky = b.y, kw = keep.footprintW, kh = keep.footprintH;
            for (MapConfig.InitialUnit u : map.initialUnits) {
                if (u.ownerSlot != b.ownerSlot) continue;
                boolean inside = u.x >= kx && u.x < kx + kw && u.y >= ky && u.y < ky + kh;
                assertFalse(inside, "Worker at " + u.x + "," + u.y + " overlaps Keep footprint");
            }
        }
    }

    @Test void factionUnitMappingIsConsistent() throws Exception {
        GameConfig cfg = ConfigLoader.loadGameConfigFromResource("config/game-config.json");
        for (var e : cfg.factions.entrySet()) {
            String faction = e.getKey();
            for (String u : e.getValue().units) {
                assertTrue(cfg.units.containsKey(u), "Unknown unit " + u + " in faction " + faction);
            }
        }
        assertEquals("OTTOMAN", cfg.units.get("horseArcher").faction);
        assertEquals("BYZANTINE", cfg.units.get("archer").faction);
        assertEquals("OTTOMAN", cfg.units.get("sultan").faction);
        assertEquals("BYZANTINE", cfg.units.get("emperor").faction);
        assertEquals("stable", cfg.units.get("horseArcher").trainingBuilding);
        assertEquals("barracks", cfg.units.get("archer").trainingBuilding);
        assertNull(cfg.units.get("sultan").trainingBuilding);      // commanders are never trained
        assertNull(cfg.units.get("emperor").trainingBuilding);
        assertFalse(cfg.units.get("sultan").trainable);
        assertFalse(cfg.units.get("emperor").trainable);
    }
}
