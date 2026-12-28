package com.twinfront.shared.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.function.Consumer;
import static org.junit.jupiter.api.Assertions.*;

/** Shared helpers for the configuration and map validation tests. */
final class TestSupport {
    static final ObjectMapper MAPPER = new ObjectMapper();

    private TestSupport() {}

    static GameConfig cfg() throws IOException {
        return ConfigLoader.loadGameConfigFromResource("config/game-config.json");
    }

    static MapConfig map() throws IOException {
        return ConfigLoader.loadMapFromResource("maps/default.json");
    }

    static UnitConfig copy(UnitConfig u) {
        return MAPPER.convertValue(u, UnitConfig.class);
    }

    static BuildingConfig copy(BuildingConfig b) {
        return MAPPER.convertValue(b, BuildingConfig.class);
    }

    /** Mutates a valid config, serializes it, and expects the loader to reject it with the given message part. */
    static void assertConfigRejected(Consumer<GameConfig> mutation, String messagePart) throws Exception {
        GameConfig c = cfg();
        mutation.accept(c);
        byte[] bytes = MAPPER.writeValueAsBytes(c);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> ConfigLoader.loadGameConfig(new ByteArrayInputStream(bytes)));
        assertTrue(ex.getMessage().contains(messagePart),
                "Expected message containing '" + messagePart + "' but got: " + ex.getMessage());
    }

    /** Map-only checks: the map is rejected as soon as it is loaded. */
    static void assertMapRejected(Consumer<MapConfig> mutation, String messagePart) throws Exception {
        MapConfig m = map();
        mutation.accept(m);
        byte[] bytes = MAPPER.writeValueAsBytes(m);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> ConfigLoader.loadMap(new ByteArrayInputStream(bytes)));
        assertTrue(ex.getMessage().contains(messagePart),
                "Expected message containing '" + messagePart + "' but got: " + ex.getMessage());
    }

    /** Map and config together (footprints, reachability): validateAll must reject the mutated map. */
    static void assertMapRejectedWithConfig(Consumer<MapConfig> mutation, String messagePart) throws Exception {
        GameConfig c = cfg();
        MapConfig m = map();
        mutation.accept(m);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> ConfigLoader.validateAll(c, m));
        assertTrue(ex.getMessage().contains(messagePart),
                "Expected message containing '" + messagePart + "' but got: " + ex.getMessage());
    }

    static void assertCost(java.util.Map<String, Integer> cost, int wood, int stone, int food, int gold, int iron) {
        assertEquals(wood, cost.getOrDefault("wood", 0), "wood");
        assertEquals(stone, cost.getOrDefault("stone", 0), "stone");
        assertEquals(food, cost.getOrDefault("food", 0), "food");
        assertEquals(gold, cost.getOrDefault("gold", 0), "gold");
        assertEquals(iron, cost.getOrDefault("iron", 0), "iron");
    }
}
