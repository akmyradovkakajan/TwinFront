package com.twinfront.shared.model;

import org.junit.jupiter.api.Test;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import static com.twinfront.shared.model.TestSupport.assertConfigRejected;
import static org.junit.jupiter.api.Assertions.*;

/** Illegal game configurations must really be rejected (SRS V1.4, review item 5). */
class ConfigNegativeTest {

    @Test void validConfigIsAccepted() throws Exception {
        assertNotNull(TestSupport.cfg());
    }

    // ---- version, time and rates
    @Test void oldVersionRejected() throws Exception { assertConfigRejected(c -> c.version = "1.2", "config version must be 1.4"); }
    @Test void missingVersionRejected() throws Exception { assertConfigRejected(c -> c.version = null, "Missing config version"); }
    @Test void matchTimeMustBe30Minutes() throws Exception { assertConfigRejected(c -> c.maxMatchMinutes = 45, "maxMatchMinutes must be 30"); }
    @Test void matchTicksMustBe36000() throws Exception { assertConfigRejected(c -> c.maxMatchTicks = 54000, "maxMatchTicks must be 36000"); }
    @Test void victoryMatchTimeMustBe30() throws Exception { assertConfigRejected(c -> c.victory.maxMatchMinutes = 45, "victory.maxMatchMinutes must be 30"); }
    @Test void victoryMissingRejected() throws Exception { assertConfigRejected(c -> c.victory = null, "Missing victory config"); }
    @Test void tickRateMustBe20() throws Exception { assertConfigRejected(c -> c.tickRate = 30, "tickRate must be 20"); }
    @Test void snapshotRateMustBe10() throws Exception { assertConfigRejected(c -> c.snapshotHz = 20, "snapshotHz must be 10"); }
    @Test void reconnectWindowMustBe30() throws Exception { assertConfigRejected(c -> c.reconnectWindowSeconds = 45, "reconnectWindowSeconds must be 30"); }

    // ---- population and queue
    @Test void populationCapMustBe200() throws Exception { assertConfigRejected(c -> c.maxPopulation = 250, "maxPopulation must be 200"); }
    @Test void populationCapOldValueRejected() throws Exception { assertConfigRejected(c -> c.maxPopulation = 50, "maxPopulation must be 200"); }
    @Test void queueLimitMustBe5() throws Exception { assertConfigRejected(c -> c.maxTrainingQueue = 6, "maxTrainingQueue must be 5"); }
    @Test void everyUnitCostsOnePopulation() throws Exception { assertConfigRejected(c -> c.units.get("swordsman").populationCost = 2, "populationCost must be 1 for unit swordsman"); }
    @Test void commanderCostsOnePopulation() throws Exception { assertConfigRejected(c -> c.units.get("sultan").populationCost = 0, "populationCost must be 1 for unit sultan"); }

    // ---- starting resources
    @Test void missingStartingResourceRejected() throws Exception { assertConfigRejected(c -> c.startingResources.remove("gold"), "Missing starting resource: gold"); }
    @Test void unknownStartingResourceRejected() throws Exception { assertConfigRejected(c -> c.startingResources.put("mithril", 5), "Invalid starting resource type: mithril"); }
    @Test void negativeStartingResourceRejected() throws Exception { assertConfigRejected(c -> c.startingResources.put("wood", -1), "Negative starting resource: wood"); }
    @Test void startingResourceValueMustMatchSrs() throws Exception { assertConfigRejected(c -> c.startingResources.put("iron", 999), "startingResources.iron must be 200"); }

    // ---- illegal unit / building / resource types
    @Test void unknownUnitTypeRejected() throws Exception { assertConfigRejected(c -> c.units.put("dragon", TestSupport.copy(c.units.get("swordsman"))), "Invalid unit type: dragon"); }
    @Test void unknownBuildingTypeRejected() throws Exception { assertConfigRejected(c -> c.buildings.put("castle", TestSupport.copy(c.buildings.get("tower"))), "Invalid building type: castle"); }
    @Test void unknownResourceInUnitCostRejected() throws Exception { assertConfigRejected(c -> c.units.get("swordsman").cost.put("mithril", 5), "Invalid resource type in cost of unit swordsman"); }
    @Test void unknownResourceInBuildingCostRejected() throws Exception { assertConfigRejected(c -> c.buildings.get("barracks").cost.put("mithril", 5), "Invalid resource type in cost of building barracks"); }

    // ---- missing fields
    @Test void missingUnitRejected() throws Exception { assertConfigRejected(c -> c.units.remove("artillery"), "Missing unit: artillery"); }
    @Test void missingBuildingRejected() throws Exception { assertConfigRejected(c -> c.buildings.remove("tower"), "Missing building: tower"); }
    @Test void missingUnitCostRejected() throws Exception { assertConfigRejected(c -> c.units.get("archer").cost = null, "Missing cost for unit archer"); }
    @Test void missingBuildingCostRejected() throws Exception { assertConfigRejected(c -> c.buildings.get("stable").cost = null, "Missing cost for building stable"); }
    @Test void missingTrainingBuildingRejected() throws Exception { assertConfigRejected(c -> c.units.get("swordsman").trainingBuilding = null, "Missing trainingBuilding for swordsman"); }
    @Test void missingFactionsRejected() throws Exception { assertConfigRejected(c -> c.factions = null, "exactly 2 factions"); }
    @Test void missingUnitsRejected() throws Exception { assertConfigRejected(c -> c.units = null, "Missing units"); }

    // ---- negative / illegal numbers
    @Test void negativeUnitCostRejected() throws Exception { assertConfigRejected(c -> c.units.get("archer").cost.put("wood", -1), "Negative cost for unit archer"); }
    @Test void negativeBuildingCostRejected() throws Exception { assertConfigRejected(c -> c.buildings.get("wall").cost.put("stone", -10), "Negative cost for building wall"); }
    @Test void negativeUnitHpRejected() throws Exception { assertConfigRejected(c -> c.units.get("swordsman").hp = -5, "Invalid hp for unit swordsman"); }
    @Test void zeroBuildingHpRejected() throws Exception { assertConfigRejected(c -> c.buildings.get("barracks").hp = 0, "Invalid hp for building barracks"); }
    @Test void negativeAttackRejected() throws Exception { assertConfigRejected(c -> c.units.get("archer").attack = -1, "Invalid attack for unit archer"); }
    @Test void negativeMoveSpeedRejected() throws Exception { assertConfigRejected(c -> c.units.get("worker").moveSpeed = -2, "Invalid moveSpeed for unit worker"); }
    @Test void negativeCooldownRejected() throws Exception { assertConfigRejected(c -> c.units.get("archer").attackCooldownMs = -1, "Invalid attackCooldownMs for unit archer"); }
    @Test void attackerWithoutRangeRejected() throws Exception { assertConfigRejected(c -> c.units.get("swordsman").attackRange = 0, "attackRange must be > 0 for swordsman"); }
    @Test void attackerWithoutCooldownRejected() throws Exception { assertConfigRejected(c -> c.units.get("swordsman").attackCooldownMs = 0, "attackCooldownMs must be > 0 for swordsman"); }
    @Test void invalidFootprintRejected() throws Exception { assertConfigRejected(c -> c.buildings.get("stable").footprintW = 0, "Invalid footprint for building stable"); }
    @Test void negativeBuildTimeRejected() throws Exception { assertConfigRejected(c -> c.buildings.get("stable").buildTimeSeconds = -1, "Invalid buildTimeSeconds for building stable"); }
    @Test void workerCannotAttack() throws Exception { assertConfigRejected(c -> { c.units.get("worker").attack = 5; c.units.get("worker").attackRange = 1; c.units.get("worker").attackCooldownMs = 1000; }, "Worker attack must be 0"); }
    @Test void zeroTrainingTimeForTrainableUnitRejected() throws Exception { assertConfigRejected(c -> c.units.get("archer").trainingTimeSeconds = 0, "trainingTimeSeconds must be > 0 for archer"); }

    // ---- faction / training building mapping
    @Test void horseArcherMustBeTrainedAtStable() throws Exception { assertConfigRejected(c -> c.units.get("horseArcher").trainingBuilding = "barracks", "Unit horseArcher must be trained at stable"); }
    @Test void unknownTrainingBuildingRejected() throws Exception { assertConfigRejected(c -> c.units.get("swordsman").trainingBuilding = "castle", "Unknown trainingBuilding for swordsman: castle"); }
    @Test void horseArcherMustBeOttoman() throws Exception { assertConfigRejected(c -> c.units.get("horseArcher").faction = "BYZANTINE", "horseArcher must be OTTOMAN"); }
    @Test void archerMustBeByzantine() throws Exception { assertConfigRejected(c -> c.units.get("archer").faction = "OTTOMAN", "archer must be BYZANTINE"); }
    @Test void invalidUnitFactionRejected() throws Exception { assertConfigRejected(c -> c.units.get("swordsman").faction = "MARS", "Invalid faction for unit swordsman"); }
    @Test void invalidBuildingFactionRejected() throws Exception { assertConfigRejected(c -> c.buildings.get("mosque").faction = "MARS", "Invalid faction for building mosque"); }
    // SRS V1.4 section 7.3: Mosque = Ottoman, Church = Byzantine, the other ten buildings are common
    @Test void mosqueMustBeOttoman() throws Exception { assertConfigRejected(c -> c.buildings.get("mosque").faction = "BYZANTINE", "mosque must be OTTOMAN"); }
    @Test void mosqueWithoutFactionRejected() throws Exception { assertConfigRejected(c -> c.buildings.get("mosque").faction = null, "mosque must be OTTOMAN"); }
    @Test void churchMustBeByzantine() throws Exception { assertConfigRejected(c -> c.buildings.get("church").faction = "OTTOMAN", "church must be BYZANTINE"); }
    @Test void commonBuildingsMustBeAvailableToBothFactions() throws Exception {
        for (String b : new String[]{"keep", "barracks", "wall", "tower", "stable", "siegeWorkshop", "blacksmith", "marketplace", "residentialHouse", "gate"}) {
            assertConfigRejected(c -> c.buildings.get(b).faction = "OTTOMAN", "Building " + b + " must be available to both factions");
            assertConfigRejected(c -> c.buildings.get(b).faction = "BYZANTINE", "Building " + b + " must be available to both factions");
        }
    }
    @Test void shippedBuildingFactionsFollowTheSrs() throws Exception {
        GameConfig c = TestSupport.cfg();
        assertEquals("OTTOMAN", c.buildings.get("mosque").faction);
        assertEquals("BYZANTINE", c.buildings.get("church").faction);
        c.buildings.forEach((id, b) -> { if (!id.equals("mosque") && !id.equals("church")) assertNull(b.faction, id); });
    }
    @Test void wrongFactionCommanderRejected() throws Exception { assertConfigRejected(c -> c.factions.get("OTTOMAN").commander = "emperor", "Faction OTTOMAN must use commander sultan"); }
    @Test void byzantineMustNotListHorseArcher() throws Exception { assertConfigRejected(c -> c.factions.get("BYZANTINE").units.add("horseArcher"), "BYZANTINE must not list horseArcher"); }
    @Test void buildingTrainsUnitOfAnotherBuildingRejected() throws Exception { assertConfigRejected(c -> c.buildings.get("barracks").trains.add("artillery"), "Building barracks trains artillery"); }
    @Test void buildingMustListItsUnits() throws Exception { assertConfigRejected(c -> c.buildings.get("stable").trains = new ArrayList<>(), "does not list horseArcher"); }

    // ---- commanders: free at start, never trainable
    @Test void commanderTrainableFlagRejected() throws Exception { assertConfigRejected(c -> c.commanderTrainable = true, "commanderTrainable must be false"); }
    @Test void sultanMustNotBeTrainable() throws Exception { assertConfigRejected(c -> c.units.get("sultan").trainable = true, "Commander sultan must have trainable=false"); }
    @Test void emperorMustNotHaveTrainingBuilding() throws Exception { assertConfigRejected(c -> c.units.get("emperor").trainingBuilding = "keep", "Commander emperor must not have a training building"); }
    @Test void commanderMustNotHaveTrainingTime() throws Exception { assertConfigRejected(c -> c.units.get("sultan").trainingTimeSeconds = 20, "Commander sultan must have no training time"); }
    @Test void commanderMustNotHaveTrainingCost() throws Exception { assertConfigRejected(c -> c.units.get("sultan").cost.put("food", 100), "Commander sultan must have no training cost"); }
    @Test void keepMustNotTrainSultan() throws Exception { assertConfigRejected(c -> c.buildings.get("keep").trains.add("sultan"), "Building keep must not train a commander: sultan"); }
    @Test void keepMustNotTrainEmperor() throws Exception { assertConfigRejected(c -> c.buildings.get("keep").trains.add("emperor"), "Building keep must not train a commander: emperor"); }
    @Test void noBuildingMayTrainACommander() throws Exception {
        for (String b : new String[]{"barracks", "stable", "siegeWorkshop", "tower", "wall", "mosque", "gate"}) {
            assertConfigRejected(c -> c.buildings.get(b).trains.add("emperor"), "must not train a commander");
        }
    }
    @Test void keepMustTrainOnlyWorker() throws Exception { assertConfigRejected(c -> c.buildings.get("keep").trains = new ArrayList<>(List.of("worker", "swordsman")), "Building keep trains swordsman"); }
    @Test void keepWithoutWorkerRejected() throws Exception { assertConfigRejected(c -> c.buildings.get("keep").trains = new ArrayList<>(), "does not list worker"); }
    @Test void keepTrainsOnlyWorkerFlagRequired() throws Exception { assertConfigRejected(c -> c.keepTrainsOnlyWorker = false, "keepTrainsOnlyWorker must be true"); }
    @Test void keepMustBeFree() throws Exception { assertConfigRejected(c -> c.buildings.get("keep").cost.put("wood", 10), "Keep must be free"); }
    @Test void commanderDeathMustNotLose() throws Exception { assertConfigRejected(c -> c.victory.commanderDeathLoses = true, "victory.commanderDeathLoses must be false"); }

    // ---- duplicate ids (the JSON parser rejects repeated keys)
    @Test void duplicateBuildingIdRejected() throws Exception {
        String text = new String(getClass().getClassLoader().getResourceAsStream("config/game-config.json").readAllBytes(), StandardCharsets.UTF_8);
        String broken = text.replace("\"buildings\": {", "\"buildings\": {\"keep\": {\"hp\": 1},");
        assertNotEquals(text, broken);
        IOException ex = assertThrows(IOException.class, () -> ConfigLoader.loadGameConfig(new ByteArrayInputStream(broken.getBytes(StandardCharsets.UTF_8))));
        assertTrue(ex.getMessage().toLowerCase().contains("duplicate"), ex.getMessage());
    }

    @Test void brokenJsonRejected() {
        assertThrows(IOException.class, () -> ConfigLoader.loadGameConfig(new ByteArrayInputStream("{ not json".getBytes(StandardCharsets.UTF_8))));
    }
}
