package com.twinfront.server.game;

import org.junit.jupiter.api.Test;

/** 第4项 JUnit 验收入口。 */
class Task04UnitTrainingTest {
    @Test void baselineAttributes() throws Exception {Task04UnitTrainingChecks.baselineAttributes();}
    @Test void initialFactionAndCommander() throws Exception {Task04UnitTrainingChecks.initialFactionAndCommander();}
    @Test void allLegalTrainingAndExactTicks() throws Exception {Task04UnitTrainingChecks.allLegalTrainingAndExactTicks();}
    @Test void invalidFactionAndTrainingSource() throws Exception {Task04UnitTrainingChecks.invalidFactionAndTrainingSource();}
    @Test void fifoAndQueueSnapshot() throws Exception {Task04UnitTrainingChecks.fifoAndQueueSnapshot();}
    @Test void fivePerBuildingAndParallelQueues() throws Exception {Task04UnitTrainingChecks.fivePerBuildingAndParallelQueues();}
    @Test void exactCostAndOneShort() throws Exception {Task04UnitTrainingChecks.exactCostAndOneShort();}
    @Test void ownershipAndUnfinished() throws Exception {Task04UnitTrainingChecks.ownershipAndUnfinished();}
    @Test void concurrentQueueRequests() throws Exception {Task04UnitTrainingChecks.concurrentQueueRequests();}
    @Test void capAcrossTrainingBuildings() throws Exception {Task04UnitTrainingChecks.capAcrossTrainingBuildings();}
    @Test void blockedSpawnKeepsFifoAndCost() throws Exception {Task04UnitTrainingChecks.blockedSpawnKeepsFifoAndCost();}
    @Test void openGateIsNotFreeSpawnCell() throws Exception {Task04UnitTrainingChecks.openGateIsNotFreeSpawnCell();}
    @Test void deathReleasesPopulationAndDestroyedQueue() throws Exception {Task04UnitTrainingChecks.deathReleasesPopulationAndDestroyedQueue();}
    @Test void commanderNeverTrainable() throws Exception {Task04UnitTrainingChecks.commanderNeverTrainable();}
    @Test void configIsolationAndInvalidTrainingDuration() throws Exception {Task04UnitTrainingChecks.configIsolationAndInvalidTrainingDuration();}
    @Test void matchEndReleasesReservations() throws Exception {Task04UnitTrainingChecks.matchEndReleasesReservations();}
}
