package com.twinfront.server.game;

import org.junit.jupiter.api.Test;

/** 独立的 JUnit 5 回归测试用例，也可通过独立检查程序运行。 */
class GameEngineTest {
    @Test void initial() throws Exception { GameLogicChecks.initial(); }
    @Test void terrainAndPath() throws Exception { GameLogicChecks.terrainAndPath(); }
    @Test void movement() throws Exception { GameLogicChecks.movement(); }
    @Test void gather() throws Exception { GameLogicChecks.gather(); }
    @Test void construction() throws Exception { GameLogicChecks.construction(); }
    @Test void training() throws Exception { GameLogicChecks.training(); }
    @Test void combat() throws Exception { GameLogicChecks.combat(); }
    @Test void drawAndTimeout() throws Exception { GameLogicChecks.drawAndTimeout(); }
    @Test void simultaneousKeep() throws Exception { GameLogicChecks.simultaneousKeep(); }
    @Test void factionsAndGate() throws Exception { GameLogicChecks.factionsAndGate(); }
    @Test void populationAndBlockedSpawn() throws Exception { GameLogicChecks.populationAndBlockedSpawn(); }
    @Test void towerAndDeath() throws Exception { GameLogicChecks.towerAndDeath(); }
    @Test void rejectionAtomicity() throws Exception { GameLogicChecks.rejectionAtomicity(); }
    @Test void isolatedNoPath() throws Exception { GameLogicChecks.isolatedNoPath(); }
    @Test void sharedDepletion() throws Exception { GameLogicChecks.sharedDepletion(); }
    @Test void jsonAndDeterminism() throws Exception { GameLogicChecks.jsonAndDeterminism(); }
    @Test void keepPriorityAndMixedForfeit() throws Exception { GameLogicChecks.keepPriorityAndMixedForfeit(); }
    @Test void destroyedQueueAndCommander() throws Exception { GameLogicChecks.destroyedQueueAndCommander(); }
    @Test void dynamicBlockAndResume() throws Exception { GameLogicChecks.dynamicBlockAndResume(); }
    @Test void rangeAndArtillery() throws Exception { GameLogicChecks.rangeAndArtillery(); }
    @Test void resumeContract() throws Exception { GameLogicChecks.resumeContract(); }
    @Test void resumeUnreachable() throws Exception { GameLogicChecks.resumeUnreachable(); }
    @Test void configAndMapContract() throws Exception { GameLogicChecks.configAndMapContract(); }
    @Test void mixedForfeitOrder() throws Exception { GameLogicChecks.mixedForfeitOrder(); }
    @Test void sameFaction() throws Exception { GameLogicChecks.sameFaction(); }
}
