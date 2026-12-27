package com.twinfront.server;
import org.junit.jupiter.api.Test;
/** Maven与独立测试共享真实TCP断言。 */
class Student3MatchTest {
    @Test void loadingAndCommands()throws Exception{Student3MatchChecks.loadingAndCommands();}
    @Test void loadingFailureAndStaleAttempt()throws Exception{Student3MatchChecks.loadingFailureAndStaleAttempt();}
    @Test void timeoutAndDisconnectDuringLoading()throws Exception{Student3MatchChecks.timeoutAndDisconnectDuringLoading();}
    @Test void reconnectAndReplay()throws Exception{Student3MatchChecks.reconnectAndReplay();}
    @Test void splitLargeSnapshot()throws Exception{Student3MatchChecks.splitLargeSnapshot();}
    @Test void twoRoomsIsolation()throws Exception{Student3MatchChecks.twoRoomsIsolation();}
    @Test void disconnectTimeout()throws Exception{Student3MatchChecks.disconnectTimeout();}
}
