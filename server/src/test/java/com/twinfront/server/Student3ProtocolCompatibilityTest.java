package com.twinfront.server;

import org.junit.jupiter.api.Test;

/** Maven/JUnit 入口：验证正式Shared及GameCommand/GameSnapshot适配候选实现。 */
class Student3ProtocolCompatibilityTest {
    @Test void officialMetadata() throws Exception { ProtocolCompatibilityChecks.officialMetadata(); }
    @Test void digestRejection() throws Exception { ProtocolCompatibilityChecks.digestRejection(); }
    @Test void entityIds() throws Exception { ProtocolCompatibilityChecks.entityIds(); }
    @Test void commandMappings() throws Exception { ProtocolCompatibilityChecks.commandMappings(); }
    @Test void invalidCommandData() throws Exception { ProtocolCompatibilityChecks.invalidCommandData(); }
    @Test void snapshotProjection() throws Exception { ProtocolCompatibilityChecks.snapshotProjection(); }
    @Test void commandResultAndMixedForfeit() throws Exception { ProtocolCompatibilityChecks.commandResultAndMixedForfeit(); }
}
