package com.twinfront.shared.model;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Loads and validates the game balance config and the map (Lords Of Kings SRS V1.4).
 * Every validation failure is reported as an {@link IllegalArgumentException}.
 */
public class ConfigLoader {
    public static final String BASELINE_VERSION = "1.4";

    private static final ObjectMapper MAPPER = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);

    private static final Set<String> COMMANDERS = Set.of("sultan", "emperor");

    /** terrain type -> {walkable, buildable}. */
    private static final Map<String, boolean[]> TERRAIN_RULES = Map.of(
            "grass", new boolean[]{true, true},
            "farm", new boolean[]{true, true},
            "forest", new boolean[]{false, false},
            "rock", new boolean[]{false, false},
            "water", new boolean[]{false, false},
            "bridge", new boolean[]{true, false},
            "goldMine", new boolean[]{false, false},
            "ironMine", new boolean[]{false, false});

    // ------------------------------------------------------------------ loading

    public static GameConfig loadGameConfig(InputStream in) throws IOException {
        GameConfig cfg = MAPPER.readValue(in, GameConfig.class);
        validateConfig(cfg);
        return cfg;
    }

    public static MapConfig loadMap(InputStream in) throws IOException {
        MapConfig map = MAPPER.readValue(in, MapConfig.class);
        validateMap(map);
        return map;
    }

    public static GameConfig loadGameConfigFromResource(String resourcePath) throws IOException {
        try (InputStream in = ConfigLoader.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (in == null) throw new IOException("Resource not found: " + resourcePath);
            return loadGameConfig(in);
        }
    }

    public static MapConfig loadMapFromResource(String resourcePath) throws IOException {
        try (InputStream in = ConfigLoader.class.getClassLoader().getResourceAsStream(resourcePath)) {
            if (in == null) throw new IOException("Resource not found: " + resourcePath);
            return loadMap(in);
        }
    }

    // ------------------------------------------------------------------ digests

    /** SHA-256 of raw bytes (hex). */
    public static String sha256(InputStream in) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        byte[] buf = new byte[8192]; int r;
        while ((r = in.read(buf)) != -1) md.update(buf, 0, r);
        return HexFormat.of().formatHex(md.digest());
    }

    /**
     * SHA-256 (hex) of the map's canonical JSON: object keys sorted, no whitespace.
     * Independent of line endings, indentation and UTF-8 BOM, so the digest is the same
     * on every machine (a raw-byte hash would change with git autocrlf).
     */
    public static String mapContentSha256(InputStream in) throws IOException {
        JsonNode root = MAPPER.readTree(in);
        if (root == null || !root.isObject()) throw new IllegalArgumentException("Map JSON must be an object");
        StringBuilder sb = new StringBuilder();
        canonical(root, sb);
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(sb.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Checks that the map resource still matches the digest published next to it. */
    public static void verifyMapDigest(String mapResource, String digestResource) throws IOException {
        String expected;
        try (InputStream in = ConfigLoader.class.getClassLoader().getResourceAsStream(digestResource)) {
            if (in == null) throw new IOException("Resource not found: " + digestResource);
            expected = new String(in.readAllBytes(), StandardCharsets.UTF_8).trim().toLowerCase();
        }
        if (!expected.matches("[0-9a-f]{64}")) throw new IllegalArgumentException("Map digest file is not a SHA-256 hex string");
        String actual;
        try (InputStream in = ConfigLoader.class.getClassLoader().getResourceAsStream(mapResource)) {
            if (in == null) throw new IOException("Resource not found: " + mapResource);
            actual = mapContentSha256(in);
        }
        if (!expected.equals(actual)) throw new IllegalArgumentException("Map digest mismatch: expected " + expected + ", actual " + actual);
    }

    private static void canonical(JsonNode n, StringBuilder sb) {
        if (n.isObject()) {
            List<String> keys = new ArrayList<>();
            n.fieldNames().forEachRemaining(keys::add);
            Collections.sort(keys);
            sb.append('{');
            boolean first = true;
            for (String k : keys) {
                if (!first) sb.append(',');
                first = false;
                quote(k, sb);
                sb.append(':');
                canonical(n.get(k), sb);
            }
            sb.append('}');
        } else if (n.isArray()) {
            sb.append('[');
            for (int i = 0; i < n.size(); i++) {
                if (i > 0) sb.append(',');
                canonical(n.get(i), sb);
            }
            sb.append(']');
        } else if (n.isTextual()) {
            quote(n.asText(), sb);
        } else {
            sb.append(n.toString());
        }
    }

    private static void quote(String s, StringBuilder sb) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                default -> {
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
                }
            }
        }
        sb.append('"');
    }

    // ------------------------------------------------------------------ small helpers

    private static void require(boolean ok, String msg) {
        if (!ok) throw new IllegalArgumentException(msg);
    }

    private static void requireValue(String name, int actual, int expected) {
        if (actual != expected) throw new IllegalArgumentException(name + " must be " + expected + ", was " + actual);
    }

    private static Set<String> resourceNames() {
        Set<String> s = new HashSet<>();
        for (ResourceType t : ResourceType.values()) s.add(t.json());
        return s;
    }

    private static Set<String> unitIds() {
        Set<String> s = new HashSet<>();
        for (UnitType t : UnitType.values()) s.add(t.json());
        return s;
    }

    private static Set<String> buildingIds() {
        Set<String> s = new HashSet<>();
        for (BuildingType t : BuildingType.values()) s.add(t.json());
        return s;
    }

    private static void validateCost(String owner, Map<String, Integer> cost, Set<String> resources) {
        require(cost != null, "Missing cost for " + owner);
        for (var c : cost.entrySet()) {
            require(resources.contains(c.getKey()), "Invalid resource type in cost of " + owner + ": " + c.getKey());
            require(c.getValue() != null && c.getValue() >= 0, "Negative cost for " + owner);
        }
    }

    // ------------------------------------------------------------------ game config

    private static void validateConfig(GameConfig cfg) {
        require(cfg != null, "GameConfig is null");
        require(cfg.version != null && !cfg.version.isBlank(), "Missing config version");
        require(BASELINE_VERSION.equals(cfg.version), "config version must be " + BASELINE_VERSION + ", was " + cfg.version);

        // time, rates, limits (SRS V1.4 section 7.3 global configuration)
        requireValue("tickRate", cfg.tickRate, 20);
        requireValue("tickMs", cfg.tickMs, 50);
        requireValue("snapshotHz", cfg.snapshotHz, 10);
        requireValue("snapshotEveryTicks", cfg.snapshotEveryTicks, 2);
        requireValue("reconnectWindowSeconds", cfg.reconnectWindowSeconds, 30);
        requireValue("maxMatchTicks", cfg.maxMatchTicks, 36000);
        requireValue("maxMatchMinutes", cfg.maxMatchMinutes, 30);
        requireValue("maxPopulation", cfg.maxPopulation, 200);
        requireValue("maxTrainingQueue", cfg.maxTrainingQueue, 5);
        requireValue("commanderMaxAliveOrQueued", cfg.commanderMaxAliveOrQueued, 1);
        requireValue("workerGatherIntervalSeconds", cfg.workerGatherIntervalSeconds, 5);
        requireValue("workerGatherAmount", cfg.workerGatherAmount, 10);
        requireValue("roomIdLength", cfg.roomIdLength, 6);
        requireValue("commanderAutoExitRange", cfg.commanderAutoExitRange, 6);
        require(cfg.roomIdNumeric, "roomIdNumeric must be true");
        require(cfg.sameFactionAllowed, "sameFactionAllowed must be true");
        require(cfg.commanderInitial, "commanderInitial must be true");
        require(!cfg.commanderTrainable, "commanderTrainable must be false");
        require(cfg.commanderGarrison, "commanderGarrison must be true");
        require(cfg.keepTrainsOnlyWorker, "keepTrainsOnlyWorker must be true");

        require(cfg.victory != null, "Missing victory config");
        requireValue("victory.maxMatchMinutes", cfg.victory.maxMatchMinutes, 30);
        require(!cfg.victory.commanderDeathLoses, "victory.commanderDeathLoses must be false");
        require(cfg.victory.drawOnSameTickDoubleEnd, "victory.drawOnSameTickDoubleEnd must be true");

        Set<String> resources = resourceNames();
        require(cfg.startingResources != null, "Missing startingResources");
        for (String key : cfg.startingResources.keySet())
            require(resources.contains(key), "Invalid starting resource type: " + key);
        int[] startValues = {300, 200, 300, 200, 200};
        ResourceType[] order = {ResourceType.WOOD, ResourceType.STONE, ResourceType.FOOD, ResourceType.GOLD, ResourceType.IRON};
        for (int i = 0; i < order.length; i++) {
            String key = order[i].json();
            Integer v = cfg.startingResources.get(key);
            require(v != null, "Missing starting resource: " + key);
            require(v >= 0, "Negative starting resource: " + key);
            requireValue("startingResources." + key, v, startValues[i]);
        }

        validateUnits(cfg, resources);
        validateBuildings(cfg, resources);
        validateFactions(cfg);
        validateKnownStats(cfg);
    }

    private static void validateUnits(GameConfig cfg, Set<String> resources) {
        require(cfg.units != null && !cfg.units.isEmpty(), "Missing units");
        require(cfg.buildings != null && !cfg.buildings.isEmpty(), "Missing buildings");
        Set<String> known = unitIds();
        for (String id : known) require(cfg.units.containsKey(id), "Missing unit: " + id);
        for (var e : cfg.units.entrySet()) {
            String id = e.getKey();
            UnitConfig u = e.getValue();
            require(known.contains(id), "Invalid unit type: " + id);
            require(u != null, "Unit config is null: " + id);
            require("OTTOMAN".equals(u.faction) || "BYZANTINE".equals(u.faction) || "BOTH".equals(u.faction), "Invalid faction for unit " + id);
            require(u.hp > 0, "Invalid hp for unit " + id);
            require(u.attack >= 0, "Invalid attack for unit " + id);
            require(u.attackRange >= 0, "Invalid attackRange for unit " + id);
            require(u.attackCooldownMs >= 0, "Invalid attackCooldownMs for unit " + id);
            require(u.moveSpeed >= 0, "Invalid moveSpeed for unit " + id);
            require(u.trainingTimeSeconds >= 0, "Invalid trainingTimeSeconds for unit " + id);
            require(u.populationCost == 1, "populationCost must be 1 for unit " + id + ", was " + u.populationCost);
            if (u.attack > 0) {
                require(u.attackRange > 0, "attackRange must be > 0 for " + id);
                require(u.attackCooldownMs > 0, "attackCooldownMs must be > 0 for " + id);
            }
            validateCost("unit " + id, u.cost, resources);

            if (COMMANDERS.contains(id)) {
                // commanders: free at match start, never trained
                require(!u.trainable, "Commander " + id + " must have trainable=false");
                require(u.trainingBuilding == null || u.trainingBuilding.isBlank(), "Commander " + id + " must not have a training building");
                require(u.trainingTimeSeconds == 0, "Commander " + id + " must have no training time");
                for (int c : u.cost.values()) require(c == 0, "Commander " + id + " must have no training cost");
            } else {
                require(u.trainable, "Unit " + id + " must be trainable");
                require(u.trainingBuilding != null && !u.trainingBuilding.isBlank(), "Missing trainingBuilding for " + id);
                require(cfg.buildings.containsKey(u.trainingBuilding), "Unknown trainingBuilding for " + id + ": " + u.trainingBuilding);
                require(u.trainingTimeSeconds > 0, "trainingTimeSeconds must be > 0 for " + id);
            }
        }
        require(cfg.units.get("worker").attack == 0, "Worker attack must be 0");
        require("OTTOMAN".equals(cfg.units.get("sultan").faction), "sultan must be OTTOMAN");
        require("BYZANTINE".equals(cfg.units.get("emperor").faction), "emperor must be BYZANTINE");
        require("OTTOMAN".equals(cfg.units.get("horseArcher").faction), "horseArcher must be OTTOMAN");
        require("BYZANTINE".equals(cfg.units.get("archer").faction), "archer must be BYZANTINE");

        String[][] mapping = {
            {"worker", "keep"}, {"swordsman", "barracks"}, {"archer", "barracks"},
            {"horseArcher", "stable"}, {"artillery", "siegeWorkshop"},
        };
        for (String[] m : mapping)
            require(m[1].equals(cfg.units.get(m[0]).trainingBuilding),
                    "Unit " + m[0] + " must be trained at " + m[1] + ", was " + cfg.units.get(m[0]).trainingBuilding);
    }

    private static void validateBuildings(GameConfig cfg, Set<String> resources) {
        Set<String> known = buildingIds();
        for (String id : known) require(cfg.buildings.containsKey(id), "Missing building: " + id);
        for (var e : cfg.buildings.entrySet()) {
            String id = e.getKey();
            BuildingConfig b = e.getValue();
            require(known.contains(id), "Invalid building type: " + id);
            require(b != null, "Building config is null: " + id);
            require(b.hp > 0, "Invalid hp for building " + id);
            require(b.footprintW > 0 && b.footprintH > 0, "Invalid footprint for building " + id);
            require(b.buildTimeSeconds >= 0, "Invalid buildTimeSeconds for building " + id);
            require(b.maxPerPlayer == -1 || b.maxPerPlayer >= 1, "Invalid maxPerPlayer for building " + id);
            require(b.attack >= 0 && b.attackRange >= 0 && b.attackCooldownMs >= 0, "Invalid attack values for building " + id);
            require(b.faction == null || "OTTOMAN".equals(b.faction) || "BYZANTINE".equals(b.faction), "Invalid faction for building " + id);
            // SRS V1.4 section 7.3: each side has 11 building types. The Mosque belongs to the Ottomans, the Church
            // to the Byzantines, every other building can be built by both sides (so it has no faction at all).
            if ("mosque".equals(id)) require("OTTOMAN".equals(b.faction), "mosque must be OTTOMAN, was " + b.faction);
            else if ("church".equals(id)) require("BYZANTINE".equals(b.faction), "church must be BYZANTINE, was " + b.faction);
            else require(b.faction == null, "Building " + id + " must be available to both factions, was " + b.faction);
            validateCost("building " + id, b.cost, resources);
            if (b.trains != null) {
                for (String t : b.trains) {
                    require(cfg.units.containsKey(t), "Building " + id + " trains unknown unit: " + t);
                    require(!COMMANDERS.contains(t), "Building " + id + " must not train a commander: " + t);
                    require(id.equals(cfg.units.get(t).trainingBuilding),
                            "Building " + id + " trains " + t + " but the unit is trained at " + cfg.units.get(t).trainingBuilding);
                }
            }
        }
        // every trainable unit appears in the trains list of its own building
        for (var e : cfg.units.entrySet()) {
            UnitConfig u = e.getValue();
            if (!u.trainable) continue;
            BuildingConfig b = cfg.buildings.get(u.trainingBuilding);
            require(b.trains != null && b.trains.contains(e.getKey()),
                    "Building " + u.trainingBuilding + " does not list " + e.getKey() + " in trains");
        }
        BuildingConfig keep = cfg.buildings.get("keep");
        require(keep.trains != null && keep.trains.size() == 1 && "worker".equals(keep.trains.get(0)), "Keep must train only worker");
        for (int c : keep.cost.values()) require(c == 0, "Keep must be free");
    }

    private static void validateFactions(GameConfig cfg) {
        require(cfg.factions != null && cfg.factions.size() == 2, "Config must define exactly 2 factions");
        String[][] expected = {{"OTTOMAN", "sultan"}, {"BYZANTINE", "emperor"}};
        for (String[] f : expected) {
            GameConfig.FactionConfig fc = cfg.factions.get(f[0]);
            require(fc != null, "Missing faction: " + f[0]);
            require(f[1].equals(fc.commander), "Faction " + f[0] + " must use commander " + f[1]);
            require(fc.units != null, "Missing unit list for faction " + f[0]);
            for (String u : fc.units) require(cfg.units.containsKey(u), "Unknown unit " + u + " in faction " + f[0]);
            require(fc.units.contains("worker") && fc.units.contains(f[1]), "Faction " + f[0] + " must list worker and its commander");
        }
        require(!cfg.factions.get("OTTOMAN").units.contains("archer"), "OTTOMAN must not list archer");
        require(!cfg.factions.get("BYZANTINE").units.contains("horseArcher"), "BYZANTINE must not list horseArcher");
    }

    /** Baseline stats that existed before V1.4 and must never drift. */
    private static void validateKnownStats(GameConfig cfg) {
        requireValue("keep", cfg.buildings.get("keep").hp, 2000);
        requireValue("barracks", cfg.buildings.get("barracks").hp, 800);
        requireValue("wall", cfg.buildings.get("wall").hp, 500);
        requireValue("tower", cfg.buildings.get("tower").hp, 700);
        requireValue("tower.attack", cfg.buildings.get("tower").attack, 25);
        requireValue("tower.attackRange", cfg.buildings.get("tower").attackRange, 6);
        requireValue("tower.attackCooldownMs", cfg.buildings.get("tower").attackCooldownMs, 1500);
        requireValue("residentialHouse.footprintW", cfg.buildings.get("residentialHouse").footprintW, 1);
        requireValue("residentialHouse.footprintH", cfg.buildings.get("residentialHouse").footprintH, 1);
        requireValue("gate.footprintW", cfg.buildings.get("gate").footprintW, 1);
        requireValue("gate.footprintH", cfg.buildings.get("gate").footprintH, 1);
        requireValue("worker.hp", cfg.units.get("worker").hp, 60);
        requireValue("worker.moveSpeed", cfg.units.get("worker").moveSpeed, 2);
        requireValue("worker.trainingTimeSeconds", cfg.units.get("worker").trainingTimeSeconds, 6);
        requireValue("swordsman.hp", cfg.units.get("swordsman").hp, 150);
        requireValue("swordsman.attack", cfg.units.get("swordsman").attack, 20);
        requireValue("swordsman.attackRange", cfg.units.get("swordsman").attackRange, 1);
        requireValue("swordsman.attackCooldownMs", cfg.units.get("swordsman").attackCooldownMs, 1000);
        requireValue("swordsman.trainingTimeSeconds", cfg.units.get("swordsman").trainingTimeSeconds, 8);
        requireValue("archer.hp", cfg.units.get("archer").hp, 90);
        requireValue("archer.attack", cfg.units.get("archer").attack, 15);
        requireValue("archer.attackRange", cfg.units.get("archer").attackRange, 5);
        requireValue("archer.attackCooldownMs", cfg.units.get("archer").attackCooldownMs, 1500);
        requireValue("archer.trainingTimeSeconds", cfg.units.get("archer").trainingTimeSeconds, 10);
    }

    // ------------------------------------------------------------------ map (no game config needed)

    /** Effective terrain per cell after applying all terrain areas in order (later areas override). */
    private static final class Grid {
        final int w, h;
        final String[][] type;
        final boolean[][] walk, build;
        Grid(int w, int h) { this.w = w; this.h = h; type = new String[w][h]; walk = new boolean[w][h]; build = new boolean[w][h]; }
    }

    private static Grid buildGrid(MapConfig map) {
        require(map.terrain != null && !map.terrain.isEmpty(), "Map must define terrain");
        Grid g = new Grid(map.width, map.height);
        for (MapConfig.TerrainArea t : map.terrain) {
            require(t != null && t.type != null && !t.type.isBlank(), "Terrain area without type");
            boolean[] rule = TERRAIN_RULES.get(t.type);
            require(rule != null, "Unknown terrain type: " + t.type);
            require(t.w > 0 && t.h > 0, "Terrain area has non-positive size: " + t.type + " at " + t.x + "," + t.y);
            require(t.x >= 0 && t.y >= 0 && t.w <= map.width && t.h <= map.height
                    && t.x <= map.width - t.w && t.y <= map.height - t.h,
                    "Terrain area out of bounds: " + t.type + " at " + t.x + "," + t.y);
            require(t.walkable == rule[0] && t.buildable == rule[1],
                    "Terrain " + t.type + " must have walkable=" + rule[0] + " and buildable=" + rule[1]);
            for (int x = t.x; x < t.x + t.w; x++)
                for (int y = t.y; y < t.y + t.h; y++) {
                    g.type[x][y] = t.type;
                    g.walk[x][y] = rule[0];
                    g.build[x][y] = rule[1];
                }
        }
        for (int x = 0; x < g.w; x++)
            for (int y = 0; y < g.h; y++)
                require(g.type[x][y] != null, "Terrain does not cover cell " + x + "," + y);
        return g;
    }

    private static void checkBounds(MapConfig map, int x, int y, String what) {
        if (x < 0 || y < 0 || x >= map.width || y >= map.height)
            throw new IllegalArgumentException(what + " out of bounds: (" + x + "," + y + ")");
    }

    private static String key(int x, int y) { return x + "," + y; }

    private static void validateMap(MapConfig map) {
        require(map != null, "MapConfig is null");
        require(map.id != null && !map.id.isBlank(), "Missing map id");
        require(map.version != null && !map.version.isBlank(), "Missing map version");
        require(map.width == 160 && map.height == 160, "Map must be 160x160");
        require(map.tileSize == 64 && map.tileHeight == 32, "Tile size must be 64x32");
        require("180".equals(map.symmetry), "Map symmetry must be 180");
        final int W = map.width, H = map.height;

        // terrain: known types, bounds, walkable/buildable flags, full coverage, 180-degree symmetry
        Grid g = buildGrid(map);
        for (int x = 0; x < W; x++)
            for (int y = 0; y < H; y++)
                require(g.type[x][y].equals(g.type[W - 1 - x][H - 1 - y]),
                        "Terrain not 180-symmetric at " + x + "," + y + " (" + g.type[x][y] + " vs " + g.type[W - 1 - x][H - 1 - y] + ")");

        // spawn points: slots 1 and 2
        require(map.spawnPoints != null && map.spawnPoints.size() == 2, "Map must have exactly 2 spawn points");
        Set<Integer> spawnSlots = new HashSet<>();
        for (MapConfig.SpawnPoint sp : map.spawnPoints) {
            checkBounds(map, sp.x, sp.y, "spawnPoint");
            require(sp.slot == 1 || sp.slot == 2, "Invalid spawn slot: " + sp.slot);
            require(spawnSlots.add(sp.slot), "Duplicate spawn slot: " + sp.slot);
        }

        // initial keeps: exactly one per slot
        require(map.initialBuildings != null && map.initialBuildings.size() == 2, "Map must have exactly 2 initial buildings (one Keep per slot)");
        Set<Integer> keepSlots = new HashSet<>();
        for (MapConfig.InitialBuilding b : map.initialBuildings) {
            require("keep".equals(b.type), "Initial building must be keep, was " + b.type);
            require(b.ownerSlot == 1 || b.ownerSlot == 2, "Invalid keep ownerSlot: " + b.ownerSlot);
            require(keepSlots.add(b.ownerSlot), "Duplicate keep for slot " + b.ownerSlot);
            checkBounds(map, b.x, b.y, "initialBuilding");
        }

        // points occupied by units, commanders and resource nodes
        Set<String> occupied = new HashSet<>();

        require(map.initialUnits != null && map.initialUnits.size() == 4, "Map must have exactly 4 initial workers (2 per slot)");
        int[] workersPerSlot = new int[3];
        for (MapConfig.InitialUnit u : map.initialUnits) {
            require("worker".equals(u.type), "Initial unit must be worker, was " + u.type);
            require(u.ownerSlot == 1 || u.ownerSlot == 2, "Invalid worker ownerSlot: " + u.ownerSlot);
            checkBounds(map, u.x, u.y, "initialUnit");
            require(g.walk[u.x][u.y], "Worker at " + u.x + "," + u.y + " is on non-walkable terrain");
            require(occupied.add(key(u.x, u.y)), "Initial objects overlap at " + u.x + "," + u.y);
            workersPerSlot[u.ownerSlot]++;
        }
        require(workersPerSlot[1] == 2 && workersPerSlot[2] == 2, "Each slot needs exactly 2 initial workers");

        require(map.initialCommanders != null && map.initialCommanders.size() == 2, "Map must have exactly 2 initial commanders (one per slot)");
        Set<Integer> commanderSlots = new HashSet<>();
        for (MapConfig.InitialCommander c : map.initialCommanders) {
            require(c.ownerSlot == 1 || c.ownerSlot == 2, "Invalid commander ownerSlot: " + c.ownerSlot);
            require(commanderSlots.add(c.ownerSlot), "Duplicate commander for slot " + c.ownerSlot);
            checkBounds(map, c.x, c.y, "initialCommander");
            require(g.walk[c.x][c.y], "Commander at " + c.x + "," + c.y + " is on non-walkable terrain");
            require(occupied.add(key(c.x, c.y)), "Initial objects overlap at " + c.x + "," + c.y);
        }

        // mirror symmetry of workers and commanders (slot 1 <-> slot 2, 180-degree point mirror)
        Set<String> slot1Mirrored = new HashSet<>(), slot2Direct = new HashSet<>();
        for (MapConfig.InitialUnit u : map.initialUnits) {
            if (u.ownerSlot == 1) slot1Mirrored.add(key(W - 1 - u.x, H - 1 - u.y));
            else slot2Direct.add(key(u.x, u.y));
        }
        require(slot1Mirrored.equals(slot2Direct), "Initial workers are not 180-symmetric between the two slots");
        MapConfig.InitialCommander c1 = null, c2 = null;
        for (MapConfig.InitialCommander c : map.initialCommanders) { if (c.ownerSlot == 1) c1 = c; else c2 = c; }
        require(c1.x == W - 1 - c2.x && c1.y == H - 1 - c2.y, "Initial commanders are not 180-symmetric");

        // resource nodes
        require(map.resources != null && !map.resources.isEmpty(), "Map must have resource nodes");
        Map<String, MapConfig.ResourceNode> nodes = new HashMap<>();
        Set<String> typesPresent = new HashSet<>();
        Set<String> valid = resourceNames();
        for (MapConfig.ResourceNode r : map.resources) {
            require(r.type != null && !r.type.isBlank(), "Missing resource type at " + r.x + "," + r.y);
            require(valid.contains(r.type), "Invalid resource type: " + r.type);
            checkBounds(map, r.x, r.y, "resource");
            // a node in the water can never be gathered; forest, rock and the mine terrains stay allowed because
            // the SRS does not say where the map maker may put a node (only the neighbour-reachability rule applies)
            require(!"water".equals(g.type[r.x][r.y]), "Resource " + r.type + " at " + r.x + "," + r.y + " is on water");
            require(r.amount > 0, "Invalid resource amount at " + r.x + "," + r.y);
            String k = key(r.x, r.y);
            require(nodes.put(k, r) == null, "Resource overlap at " + k);
            require(occupied.add(k), "Resource at " + k + " overlaps a unit or commander");
            typesPresent.add(r.type);
        }
        for (String t : valid) require(typesPresent.contains(t), "Map has no resource node of type " + t);
        for (MapConfig.ResourceNode r : map.resources) {
            MapConfig.ResourceNode m = nodes.get(key(W - 1 - r.x, H - 1 - r.y));
            require(m != null && m.type.equals(r.type) && m.amount == r.amount,
                    "Resource node " + r.type + " at " + r.x + "," + r.y + " has no matching mirror node (same type and amount)");
        }
    }

    // ------------------------------------------------------------------ map + config together

    public static void validateAll(GameConfig cfg, MapConfig map) {
        validateConfig(cfg);
        validateMap(map);
        final int W = map.width, H = map.height;
        Grid g = buildGrid(map);
        BuildingConfig keep = cfg.buildings.get("keep");

        for (MapConfig.InitialBuilding ib : map.initialBuildings) {
            BuildingConfig bc = cfg.buildings.get(ib.type);
            require(bc != null, "Unknown initial building type: " + ib.type);
            require(ib.x + bc.footprintW <= W && ib.y + bc.footprintH <= H,
                    "Initial building footprint out of bounds: " + ib.type + " at " + ib.x + "," + ib.y);
            for (int x = ib.x; x < ib.x + bc.footprintW; x++)
                for (int y = ib.y; y < ib.y + bc.footprintH; y++)
                    require(g.build[x][y], "Keep footprint covers non-buildable terrain at " + x + "," + y);
        }
        for (MapConfig.InitialUnit iu : map.initialUnits)
            require(cfg.units.containsKey(iu.type), "Unknown initial unit type: " + iu.type);

        // keeps: 180-degree symmetric anchors, no overlap, spawn point equals keep anchor
        MapConfig.InitialBuilding k1 = null, k2 = null;
        for (MapConfig.InitialBuilding b : map.initialBuildings) { if (b.ownerSlot == 1) k1 = b; else k2 = b; }
        require(k2.x == W - k1.x - keep.footprintW && k2.y == H - k1.y - keep.footprintH,
                "Initial building not 180-symmetric: keep at " + k1.x + "," + k1.y);
        for (MapConfig.SpawnPoint sp : map.spawnPoints) {
            MapConfig.InitialBuilding k = sp.slot == 1 ? k1 : k2;
            require(sp.x == k.x && sp.y == k.y, "Spawn point of slot " + sp.slot + " must equal its Keep anchor");
        }
        require(k1.x + keep.footprintW <= k2.x || k2.x + keep.footprintW <= k1.x
                || k1.y + keep.footprintH <= k2.y || k2.y + keep.footprintH <= k1.y, "Keeps overlap");

        // units, commanders and resources must not sit inside a keep footprint
        for (MapConfig.InitialBuilding b : map.initialBuildings) {
            for (MapConfig.InitialUnit u : map.initialUnits)
                require(!inside(u.x, u.y, b.x, b.y, keep), "Worker at " + u.x + "," + u.y + " overlaps building " + b.type + " at " + b.x + "," + b.y);
            for (MapConfig.InitialCommander c : map.initialCommanders)
                require(!inside(c.x, c.y, b.x, b.y, keep), "Commander at " + c.x + "," + c.y + " overlaps building " + b.type + " at " + b.x + "," + b.y);
            for (MapConfig.ResourceNode r : map.resources)
                require(!inside(r.x, r.y, b.x, b.y, keep), "Resource at " + r.x + "," + r.y + " overlaps building " + b.type);
        }

        // reachability over 4-neighbour moves; keeps and resource nodes block movement
        boolean[][] blocked = new boolean[W][H];
        for (int x = 0; x < W; x++) for (int y = 0; y < H; y++) blocked[x][y] = !g.walk[x][y];
        for (MapConfig.InitialBuilding b : map.initialBuildings)
            for (int x = b.x; x < b.x + keep.footprintW; x++) for (int y = b.y; y < b.y + keep.footprintH; y++) blocked[x][y] = true;
        for (MapConfig.ResourceNode r : map.resources) blocked[r.x][r.y] = true;

        boolean[][] seen = new boolean[W][H];
        ArrayDeque<int[]> queue = new ArrayDeque<>();
        for (MapConfig.InitialUnit u : map.initialUnits)
            if (u.ownerSlot == 1) { seen[u.x][u.y] = true; queue.add(new int[]{u.x, u.y}); }
        for (MapConfig.InitialCommander c : map.initialCommanders)
            if (c.ownerSlot == 1) { seen[c.x][c.y] = true; queue.add(new int[]{c.x, c.y}); }
        int[] dx = {1, -1, 0, 0}, dy = {0, 0, 1, -1};
        while (!queue.isEmpty()) {
            int[] p = queue.poll();
            for (int d = 0; d < 4; d++) {
                int nx = p[0] + dx[d], ny = p[1] + dy[d];
                if (nx < 0 || ny < 0 || nx >= W || ny >= H || seen[nx][ny] || blocked[nx][ny]) continue;
                seen[nx][ny] = true;
                queue.add(new int[]{nx, ny});
            }
        }
        for (MapConfig.InitialUnit u : map.initialUnits)
            require(seen[u.x][u.y], "No walkable path between the two players: worker of slot " + u.ownerSlot + " at " + u.x + "," + u.y + " is unreachable");
        for (MapConfig.InitialCommander c : map.initialCommanders)
            require(seen[c.x][c.y], "No walkable path between the two players: commander of slot " + c.ownerSlot + " is unreachable");
        for (MapConfig.InitialBuilding b : map.initialBuildings)
            require(adjacentReached(seen, b.x, b.y, keep.footprintW, keep.footprintH, W, H), "Keep of slot " + b.ownerSlot + " has no reachable adjacent cell");
        for (MapConfig.ResourceNode r : map.resources)
            require(adjacentReached(seen, r.x, r.y, 1, 1, W, H), "Resource " + r.type + " at " + r.x + "," + r.y + " is unreachable");
    }

    private static boolean inside(int px, int py, int bx, int by, BuildingConfig bc) {
        return px >= bx && px < bx + bc.footprintW && py >= by && py < by + bc.footprintH;
    }

    /** True if some cell edge-adjacent to the w x h rectangle at (x,y) was reached. */
    private static boolean adjacentReached(boolean[][] seen, int x, int y, int w, int h, int W, int H) {
        for (int i = x; i < x + w; i++) {
            if (y - 1 >= 0 && seen[i][y - 1]) return true;
            if (y + h < H && seen[i][y + h]) return true;
        }
        for (int j = y; j < y + h; j++) {
            if (x - 1 >= 0 && seen[x - 1][j]) return true;
            if (x + w < W && seen[x + w][j]) return true;
        }
        return false;
    }
}
