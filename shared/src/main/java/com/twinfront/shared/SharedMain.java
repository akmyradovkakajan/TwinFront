package com.twinfront.shared;

import com.twinfront.shared.model.*;

public class SharedMain {
    public static void main(String[] args) throws Exception {
        GameConfig cfg = ConfigLoader.loadGameConfigFromResource("config/game-config.json");
        MapConfig map = ConfigLoader.loadMapFromResource("maps/default.json");
        System.out.println("TwinFront shared module OK");
        System.out.println("Config version: " + cfg.version + ", tickRate=" + cfg.tickRate + ", maxPop=" + cfg.maxPopulation);
        System.out.println("Factions: " + cfg.factions.keySet());
        System.out.println("Units: " + cfg.units.keySet());
        System.out.println("Buildings: " + cfg.buildings.keySet());
        System.out.println("Map: " + map.name + " (" + map.width + "x" + map.height + "), symmetry=" + map.symmetry);
        System.out.println("Spawn points: " + map.spawnPoints.size() + ", resources: " + map.resources.size());
        System.out.println("Public interfaces: FactionType, UnitType, BuildingType, ResourceType, UnitConfig, BuildingConfig, MapConfig, GridCell (grid coordinate)");
        ConfigLoader.validateAll(cfg, map);
        ConfigLoader.verifyMapDigest("maps/default.json", "maps/default.sha256");
        System.out.println("Map version: " + map.version + ", digest verified");
        System.out.println("Validation: OK");
    }
}
