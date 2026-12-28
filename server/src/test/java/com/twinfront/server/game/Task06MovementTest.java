package com.twinfront.server.game;

import org.junit.jupiter.api.Test;

/** 专项 JUnit 5 验收。 */
class Task06MovementTest {
    @Test void shortestPathAgainstDijkstra() throws Exception {Task06MovementChecks.shortestPathAgainstDijkstra();}
    @Test void diagonalOpenGround() throws Exception {Task06MovementChecks.diagonalOpenGround();}
    @Test void cornerBlocking() throws Exception {Task06MovementChecks.cornerBlocking();}
    @Test void diagonalSpeedAndFacing() throws Exception {Task06MovementChecks.diagonalSpeedAndFacing();}
    @Test void isolatedGroupReturnsNoPath() throws Exception {Task06MovementChecks.isolatedGroupReturnsNoPath();}
    @Test void hundredUnitsNoOverlap() throws Exception {Task06MovementChecks.hundredUnitsNoOverlap();}
    @Test void noPathAndBoundary() throws Exception {Task06MovementChecks.noPathAndBoundary();}
    @Test void exactSpeedAndFacing() throws Exception {Task06MovementChecks.exactSpeedAndFacing();}
    @Test void dynamicBuildingReplan() throws Exception {Task06MovementChecks.dynamicBuildingReplan();}
    @Test void blockedDestinationWaitAndResume() throws Exception {Task06MovementChecks.blockedDestinationWaitAndResume();}
    @Test void reservationsAndStop() throws Exception {Task06MovementChecks.reservationsAndStop();}
    @Test void mixedOwnershipAndDeterminism() throws Exception {Task06MovementChecks.mixedOwnershipAndDeterminism();}
    @Test void closestOnBlockedCell() throws Exception {Task06MovementChecks.closestOnBlockedCell();}
    @Test void capAndInvalidTarget() throws Exception {Task06MovementChecks.capAndInvalidTarget();}
    @Test void fiftyUnitsNoOverlap() throws Exception {Task06MovementChecks.fiftyUnitsNoOverlap();}
    @Test void twoHundredUnitsNoOverlap() throws Exception {Task06MovementChecks.twoHundredUnitsNoOverlap();}
}
