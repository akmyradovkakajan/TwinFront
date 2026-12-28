package com.twinfront.shared.model;

import java.util.List;

public class MapConfig {
    public String id;
    public String version;
    public String name;
    public int width;
    public int height;
    public int tileSize;
    public int tileHeight;
    public String symmetry;
    public String coordinateRule;
    public List<SpawnPoint> spawnPoints;
    public List<InitialUnit> initialUnits;
    public List<InitialBuilding> initialBuildings;
    /** One free commander per player slot; its type (sultan/emperor) follows the faction chosen for that slot. */
    public List<InitialCommander> initialCommanders;
    public List<TerrainArea> terrain;
    public List<ResourceNode> resources;

    public static class SpawnPoint { public int slot; public int x; public int y; }
    public static class InitialUnit { public String type; public int ownerSlot; public int x; public int y; }
    public static class InitialCommander { public int ownerSlot; public int x; public int y; }
    public static class InitialBuilding { public String type; public int ownerSlot; public int x; public int y; }
    public static class TerrainArea { public String type; public int x; public int y; public int w; public int h; public boolean walkable; public boolean buildable; }
    public static class ResourceNode { public String type; public int x; public int y; public int amount; }
}
