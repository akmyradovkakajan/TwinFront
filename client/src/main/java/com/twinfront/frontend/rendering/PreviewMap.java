package com.twinfront.frontend.rendering;

import com.twinfront.shared.model.ConfigLoader;
import com.twinfront.shared.model.GameConfig;
import com.twinfront.shared.model.MapConfig;
import com.twinfront.shared.protocol.OfficialMatchMetadata;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Read-only offline rendering preview. The server owns all live entities and values. */
public final class PreviewMap {
    public record MapObject(String type, int x, int y, int slot, int width, int height,
                            int amount, String category, String faction, int hp, int rotationDegrees, boolean gateOpen) {
        public MapObject(String type,int x,int y,int slot,int width,int height,int amount,String category,String faction,int hp) {
            this(type,x,y,slot,width,height,amount,category,faction,hp,0,false);
        }
        public boolean occupies(int gx, int gy) {
            return gx >= x && gx < x + width && gy >= y && gy < y + height;
        }
    }

    private final String[][] terrain;
    private final boolean[][] walkable, buildable;
    private final List<MapObject> objects;
    private final OfficialMatchMetadata metadata;
    private final Map<String, Integer> startingResources;
    private final Map<String, Double> movementSpeeds;
    private final int maxPopulation, maxMatchMinutes, tickRate;

    private PreviewMap(MapConfig map, GameConfig config, OfficialMatchMetadata metadata) {
        this.metadata = metadata;
        startingResources = Map.copyOf(config.startingResources);
        var speeds = new java.util.HashMap<String, Double>();
        config.units.forEach((type, unit) -> speeds.put(type, (double) unit.moveSpeed));
        movementSpeeds = Map.copyOf(speeds);
        maxPopulation = config.maxPopulation;
        maxMatchMinutes = config.maxMatchMinutes;
        tickRate = config.tickRate;
        terrain = new String[map.width][map.height];
        walkable = new boolean[map.width][map.height];
        buildable = new boolean[map.width][map.height];
        // Official terrain overlays are applied in source order, including bridge over water.
        for (var area : map.terrain) {
            for (int x = area.x; x < area.x + area.w; x++) {
                for (int y = area.y; y < area.y + area.h; y++) {
                    terrain[x][y] = area.type;
                    walkable[x][y] = area.walkable;
                    buildable[x][y] = area.buildable;
                }
            }
        }
        List<MapObject> list = new ArrayList<>();
        for (int x = 0; x < map.width; x++) {
            for (int y = 0; y < map.height; y++) {
                // Deterministic visual density; never changes authoritative walkability.
                if ("forest".equals(terrain[x][y]) && (x + 2 * y) % 3 == 0) {
                    list.add(new MapObject("tree", x, y, 0, 1, 1, 0, "resources", "", 0));
                } else if ("rock".equals(terrain[x][y]) && (x + y) % 2 == 0) {
                    list.add(new MapObject("boulder", x, y, 0, 1, 1, 0, "resources", "", 0));
                }
            }
        }
        for (var node : map.resources) {
            list.add(new MapObject(node.type, node.x, node.y, 0, 1, 1, node.amount, "resources", "", 0));
        }
        for (var building : map.initialBuildings) {
            var definition = config.buildings.get(building.type);
            list.add(new MapObject(building.type, building.x, building.y, building.ownerSlot,
                    definition.footprintW, definition.footprintH, 0, "buildings",
                    previewFaction(building.ownerSlot), definition.hp));
        }
        for (var unit : map.initialUnits) {
            list.add(unit(config, unit.type, unit.x, unit.y, unit.ownerSlot));
        }
        for (var commander : map.initialCommanders) {
            var faction = previewFaction(commander.ownerSlot);
            list.add(unit(config, config.factions.get(faction.toUpperCase(java.util.Locale.ROOT)).commander,
                    commander.x, commander.y, commander.ownerSlot));
        }
        objects = List.copyOf(list);
    }

    private static String previewFaction(int slot) {
        // Only for this offline visual preview! Live matches may choose the same faction.
        return slot == 1 ? "ottoman" : "byzantine";
    }

    private static MapObject unit(GameConfig config, String type, int x, int y, int slot) {
        return new MapObject(type, x, y, slot, 1, 1, 0, "units",
                previewFaction(slot), config.units.get(type).hp);
    }

    public static PreviewMap load() {
        try {
            OfficialMatchMetadata metadata = OfficialMatchMetadata.loadDefault();
            MapConfig map = ConfigLoader.loadMapFromResource(OfficialMatchMetadata.MAP_RESOURCE);
            GameConfig config = ConfigLoader.loadGameConfigFromResource(OfficialMatchMetadata.BALANCE_RESOURCE);
            return new PreviewMap(map, config, metadata);
        } catch (IOException | RuntimeException ex) {
            throw new IllegalStateException("Official map/config failed validation", ex);
        }
    }

    public String getTerrain(int x, int y) { return terrain[x][y]; }
    public boolean isWalkable(int x, int y) { return walkable[x][y]; }
    public boolean isBuildable(int x, int y) { return buildable[x][y]; }
    public List<MapObject> getObjects() { return objects; }
    public int width() { return terrain.length; }
    public int height() { return terrain[0].length; }
    public OfficialMatchMetadata metadata() { return metadata; }
    public Map<String, Integer> startingResources() { return startingResources; }
    public int maxPopulation() { return maxPopulation; }
    public int tickRate() { return tickRate; }
    /** Client visual timing only; the server still owns movement. */
    public double moveSpeed(String type) { return movementSpeeds.getOrDefault(type, 0.0); }
    public int maxMatchMinutes() { return maxMatchMinutes; }
}
