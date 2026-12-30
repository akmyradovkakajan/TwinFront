package com.twinfront.server.game;

import org.junit.jupiter.api.Test;

/** Maven / JUnit 5 entry; shares the real assertions with the standalone runner. */
class AcceptanceCriteriaTest {
    @Test void ac06_startingResources() throws Exception { AcceptanceCriteriaChecks.ac06_startingResources(); }
    @Test void ac05_initialObjectsAndSymmetry() throws Exception { AcceptanceCriteriaChecks.ac05_initialObjectsAndSymmetry(); }
    @Test void ac05_allResourceNodesReachableByBothPlayers() throws Exception { AcceptanceCriteriaChecks.ac05_allResourceNodesReachableByBothPlayers(); }
    @Test void ac19_officialVersionsAndHash() throws Exception { AcceptanceCriteriaChecks.ac19_officialVersionsAndHash(); }
    @Test void ac26_ac28_sameFactionHasOneCommanderEach() throws Exception { AcceptanceCriteriaChecks.ac26_ac28_sameFactionHasOneCommanderEach(); }
    @Test void ac28_commanderNeverTrainable() throws Exception { AcceptanceCriteriaChecks.ac28_commanderNeverTrainable(); }
    @Test void ac17_keepTrainsOnlyWorker() throws Exception { AcceptanceCriteriaChecks.ac17_keepTrainsOnlyWorker(); }
    @Test void ac17_queueLimitFiveAndStockNeverNegative() throws Exception { AcceptanceCriteriaChecks.ac17_queueLimitFiveAndStockNeverNegative(); }
    @Test void ac07_buildingPlacement() throws Exception { AcceptanceCriteriaChecks.ac07_buildingPlacement(); }
    @Test void ac27_ac29_catalogueCounts() throws Exception { AcceptanceCriteriaChecks.ac27_ac29_catalogueCounts(); }
    @Test void ac11_cannotCommandEnemy() throws Exception { AcceptanceCriteriaChecks.ac11_cannotCommandEnemy(); }
    @Test void ac18_surrender() throws Exception { AcceptanceCriteriaChecks.ac18_surrender(); }
    @Test void ac12_surrenderOneTickBeforeTimeout() throws Exception { AcceptanceCriteriaChecks.ac12_surrenderOneTickBeforeTimeout(); }
    @Test void ac12_timeoutOneTickBeforeSurrender() throws Exception { AcceptanceCriteriaChecks.ac12_timeoutOneTickBeforeSurrender(); }
    @Test void ac07_resumeBuildsOnlyRemainingTime() throws Exception { AcceptanceCriteriaChecks.ac07_resumeBuildsOnlyRemainingTime(); }
    @Test void ac18_thirtyMinuteDraw() throws Exception { AcceptanceCriteriaChecks.ac18_thirtyMinuteDraw(); }
}
