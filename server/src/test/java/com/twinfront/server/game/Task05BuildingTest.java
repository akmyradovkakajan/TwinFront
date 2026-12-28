package com.twinfront.server.game;

import org.junit.jupiter.api.Test;

/** 专项 JUnit 5 验收。 */
class Task05BuildingTest {
    @Test void attributesAndBothFactions() throws Exception {Task05BuildingChecks.attributesAndBothFactions();}
    @Test void previewAndInvalidFootprint() throws Exception {Task05BuildingChecks.previewAndInvalidFootprint();}
    @Test void insufficientAndOwnership() throws Exception {Task05BuildingChecks.insufficientAndOwnership();}
    @Test void arrivalAndNoEarlyFunction() throws Exception {Task05BuildingChecks.arrivalAndNoEarlyFunction();}
    @Test void pauseResumeWithoutCharge() throws Exception {Task05BuildingChecks.pauseResumeWithoutCharge();}
    @Test void countIncludesUnfinished() throws Exception {Task05BuildingChecks.countIncludesUnfinished();}
    @Test void concurrentOverlap() throws Exception {Task05BuildingChecks.concurrentOverlap();}
    @Test void gateOwnershipAndOccupancy() throws Exception {Task05BuildingChecks.gateOwnershipAndOccupancy();}
    @Test void invalidBuildingConfiguration() throws Exception {Task05BuildingChecks.invalidBuildingConfiguration();}
    @Test void workerDeathAndDestruction() throws Exception {Task05BuildingChecks.workerDeathAndDestruction();}
}
