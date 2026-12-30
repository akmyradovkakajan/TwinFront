package com.twinfront.server;
import org.junit.jupiter.api.Test;

/** Student3 FR-059、FR-066的TCP回归测试。 */
class Student3LifecycleTest {
    @Test void disconnectAndReconnectNotice()throws Exception{Student3LifecycleChecks.disconnectAndReconnectNotice();}
    @Test void heartbeatDisconnectNotice()throws Exception{Student3LifecycleChecks.heartbeatDisconnectNotice();}
    @Test void bothLeaveCleanup()throws Exception{Student3LifecycleChecks.bothLeaveCleanup();}
    @Test void automaticCleanup()throws Exception{Student3LifecycleChecks.automaticCleanup();}
    @Test void lobbyHostStillCloses()throws Exception{Student3LifecycleChecks.lobbyHostStillCloses();}
}
