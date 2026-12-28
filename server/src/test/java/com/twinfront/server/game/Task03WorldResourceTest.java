package com.twinfront.server.game;

import org.junit.jupiter.api.Test;

/** 第3项的JUnit入口；断言逻辑与独立检查程序一致。 */
class Task03WorldResourceTest {
    @Test void fixedMapAndInitialization() throws Exception {Task03WorldResourceChecks.fixedMapAndInitialization();}
    @Test void mapBoundsTerrainAndOccupancy() throws Exception {Task03WorldResourceChecks.mapBoundsTerrainAndOccupancy();}
    @Test void symmetryOfTerrainAndInitialEntities() throws Exception {Task03WorldResourceChecks.symmetryOfTerrainAndInitialEntities();}
    @Test void connectivityAndResourceReachability() throws Exception {Task03WorldResourceChecks.connectivityAndResourceReachability();}
    @Test void resourceLayoutVariableAndInvalid() throws Exception {Task03WorldResourceChecks.resourceLayoutVariableAndInvalid();}
    @Test void allFiveResourcesIndependent() throws Exception {Task03WorldResourceChecks.allFiveResourcesIndependent();}
    @Test void continuousGatherAndRemainder() throws Exception {Task03WorldResourceChecks.continuousGatherAndRemainder();}
    @Test void concurrentGatherConservesStock() throws Exception {Task03WorldResourceChecks.concurrentGatherConservesStock();}
    @Test void invalidGatherAndUnreachable() throws Exception {Task03WorldResourceChecks.invalidGatherAndUnreachable();}
    @Test void atomicCostsAndBadConfiguration() throws Exception {Task03WorldResourceChecks.atomicCostsAndBadConfiguration();}
    @Test void roomIsolationAndImmutableSnapshots() throws Exception {Task03WorldResourceChecks.roomIsolationAndImmutableSnapshots();}
    @Test void integerOverflowProtection() throws Exception {Task03WorldResourceChecks.integerOverflowProtection();}
    @Test void canonicalDigestAndTampering() throws Exception {Task03WorldResourceChecks.canonicalDigestAndTampering();}
    @Test void officialSharedMapAndCommanderSchema() throws Exception {Task03WorldResourceChecks.officialSharedMapAndCommanderSchema();}
}
