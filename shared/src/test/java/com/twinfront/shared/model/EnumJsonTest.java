package com.twinfront.shared.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class EnumJsonTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void unitTypeRoundTrip() throws Exception {
        assertEquals("horseArcher", mapper.convertValue(UnitType.HORSE_ARCHER, String.class));
        assertEquals(UnitType.HORSE_ARCHER, mapper.readValue("\"horseArcher\"", UnitType.class));
    }

    @Test void buildingTypeRoundTrip() throws Exception {
        assertEquals("siegeWorkshop", mapper.convertValue(BuildingType.SIEGE_WORKSHOP, String.class));
        assertEquals(BuildingType.SIEGE_WORKSHOP, mapper.readValue("\"siegeWorkshop\"", BuildingType.class));
    }

    @Test void resourceTypeRoundTrip() throws Exception {
        assertEquals("wood", mapper.convertValue(ResourceType.WOOD, String.class));
        assertEquals(ResourceType.WOOD, mapper.readValue("\"wood\"", ResourceType.class));
    }

    @Test void factionTypeRoundTrip() throws Exception {
        assertEquals("OTTOMAN", mapper.convertValue(FactionType.OTTOMAN, String.class));
        assertEquals(FactionType.OTTOMAN, mapper.readValue("\"OTTOMAN\"", FactionType.class));
    }
}
