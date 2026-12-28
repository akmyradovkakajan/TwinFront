package com.twinfront.shared.model;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ValidationExtraTest {
    @Test void invalidResourceTypeRejected() throws Exception {
        MapConfig map = ConfigLoader.loadMapFromResource("maps/default.json");
        map.resources.get(0).type = "unobtainium";
        byte[] bytes = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsBytes(map);
        assertThrows(IllegalArgumentException.class, () -> ConfigLoader.loadMap(new java.io.ByteArrayInputStream(bytes)));
    }

    @Test void initialBuildingFootprintOutOfBoundsRejected() throws Exception {
        GameConfig cfg = ConfigLoader.loadGameConfigFromResource("config/game-config.json");
        MapConfig map = ConfigLoader.loadMapFromResource("maps/default.json");
        map.initialBuildings.get(0).x = map.width - 1;
        map.initialBuildings.get(0).y = map.height - 1;
        assertThrows(IllegalArgumentException.class, () -> ConfigLoader.validateAll(cfg, map));
    }

    @Test void invalidFactionTrainingMappingRejected() throws Exception {
        GameConfig cfg = ConfigLoader.loadGameConfigFromResource("config/game-config.json");
        cfg.units.get("horseArcher").trainingBuilding = "barracks";
        byte[] bytes = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsBytes(cfg);
        assertThrows(IllegalArgumentException.class, () -> ConfigLoader.loadGameConfig(new java.io.ByteArrayInputStream(bytes)));
    }

    @Test void duplicateUnitIdRejected() throws Exception {
        String json = "{\"version\":\"1.4\",\"tickRate\":20,\"maxPopulation\":200,\"maxTrainingQueue\":5,\"commanderMaxAliveOrQueued\":1,\"workerGatherIntervalSeconds\":5,\"workerGatherAmount\":10,\"startingResources\":{\"wood\":300,\"stone\":200,\"food\":300,\"gold\":200,\"iron\":200},\"units\":{\"worker\":{\"faction\":\"BOTH\",\"hp\":60,\"attack\":0,\"attackRange\":0,\"attackCooldownMs\":0,\"moveSpeed\":2,\"trainingTimeSeconds\":6,\"trainingBuilding\":\"keep\",\"populationCost\":1,\"cost\":{}},\"worker\":{\"faction\":\"BOTH\",\"hp\":60,\"attack\":0,\"attackRange\":0,\"attackCooldownMs\":0,\"moveSpeed\":2,\"trainingTimeSeconds\":6,\"trainingBuilding\":\"keep\",\"populationCost\":1,\"cost\":{}}},\"buildings\":{\"keep\":{\"hp\":2000,\"footprintW\":3,\"footprintH\":3,\"maxPerPlayer\":1,\"buildTimeSeconds\":0,\"trains\":[],\"cost\":{}},\"barracks\":{\"hp\":800,\"footprintW\":2,\"footprintH\":2,\"maxPerPlayer\":2,\"buildTimeSeconds\":10,\"trains\":[],\"cost\":{}},\"wall\":{\"hp\":500,\"footprintW\":1,\"footprintH\":1,\"maxPerPlayer\":-1,\"buildTimeSeconds\":3,\"trains\":[],\"cost\":{}},\"tower\":{\"hp\":700,\"footprintW\":1,\"footprintH\":1,\"maxPerPlayer\":4,\"buildTimeSeconds\":8,\"trains\":[],\"attack\":25,\"attackRange\":6,\"attackCooldownMs\":1500,\"cost\":{}},\"stable\":{\"hp\":700,\"footprintW\":2,\"footprintH\":2,\"maxPerPlayer\":2,\"buildTimeSeconds\":8,\"trains\":[],\"cost\":{}},\"siegeWorkshop\":{\"hp\":900,\"footprintW\":2,\"footprintH\":2,\"maxPerPlayer\":2,\"buildTimeSeconds\":12,\"trains\":[],\"cost\":{}},\"mosque\":{\"hp\":700,\"footprintW\":2,\"footprintH\":2,\"maxPerPlayer\":1,\"buildTimeSeconds\":8,\"trains\":[],\"cost\":{}},\"church\":{\"hp\":700,\"footprintW\":2,\"footprintH\":2,\"maxPerPlayer\":1,\"buildTimeSeconds\":8,\"trains\":[],\"cost\":{}},\"blacksmith\":{\"hp\":600,\"footprintW\":2,\"footprintH\":2,\"maxPerPlayer\":1,\"buildTimeSeconds\":8,\"trains\":[],\"cost\":{}},\"marketplace\":{\"hp\":600,\"footprintW\":2,\"footprintH\":2,\"maxPerPlayer\":1,\"buildTimeSeconds\":8,\"trains\":[],\"cost\":{}},\"residentialHouse\":{\"hp\":400,\"footprintW\":1,\"footprintH\":1,\"maxPerPlayer\":-1,\"buildTimeSeconds\":5,\"trains\":[],\"cost\":{}},\"gate\":{\"hp\":600,\"footprintW\":1,\"footprintH\":1,\"maxPerPlayer\":-1,\"buildTimeSeconds\":6,\"trains\":[],\"cost\":{}}},\"victory\":{\"conditions\":[],\"commanderDeathLoses\":false,\"drawOnSameTickDoubleEnd\":true,\"maxMatchMinutes\":30}}";
        Exception ex = assertThrows(Exception.class, () -> ConfigLoader.loadGameConfig(new java.io.ByteArrayInputStream(json.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        assertTrue(ex.getMessage().toLowerCase().contains("duplicate") || ex.getCause() != null && ex.getCause().getMessage() != null && ex.getCause().getMessage().toLowerCase().contains("duplicate"), "Expected duplicate-key error, got: " + ex.getMessage());
    }
}
