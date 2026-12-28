package com.twinfront.server;

import org.junit.jupiter.api.Test;

/** Maven / JUnit 5 入口：与离线 Java runner 共享真实测试逻辑。 */
class Student3NetworkTest {
    @Test void frameCodec() throws Exception { NetworkChecks.frameCodec(); }
    @Test void fragmentedAndCoalesced() throws Exception { NetworkChecks.fragmentedAndCoalesced(); }
    @Test void invalidFramesDisconnect() throws Exception { NetworkChecks.invalidFramesDisconnect(); }
    @Test void handshakeAndEnvelope() throws Exception { NetworkChecks.handshakeAndEnvelope(); }
    @Test void roomCodeAndCapacity() throws Exception { NetworkChecks.roomCodeAndCapacity(); }
    @Test void sameFactionReadyAndReset() throws Exception { NetworkChecks.sameFactionReadyAndReset(); }
    @Test void roomIsolationAndOwnership() throws Exception { NetworkChecks.roomIsolationAndOwnership(); }
    @Test void deduplicateRequests() throws Exception { NetworkChecks.deduplicateRequests(); }
    @Test void leaveAndDisconnect() throws Exception { NetworkChecks.leaveAndDisconnect(); }
    @Test void roomIdNonReuse() throws Exception { NetworkChecks.roomIdNonReuse(); }
    @Test void requestRateAndValidation() throws Exception { NetworkChecks.requestRateAndValidation(); }
}
