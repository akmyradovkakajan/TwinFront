package com.twinfront.server;
import org.junit.jupiter.api.Test;
/** JUnit入口与独立检查共享相同断言。 */
class Student3RecoveryTest {
    @Test void heartbeatBoundaries(){Student3RecoveryChecks.heartbeatBoundaries();}
    @Test void heartbeatReplay(){Student3RecoveryChecks.heartbeatReplay();}
    @Test void tokenBindingAndRotation(){Student3RecoveryChecks.tokenBindingAndRotation();}
    @Test void tokenExpiryAndIsolation(){Student3RecoveryChecks.tokenExpiryAndIsolation();}
    @Test void concurrentTokenRedeem()throws Exception{Student3RecoveryChecks.concurrentTokenRedeem();}
    @Test void realHeartbeatAndTimeout()throws Exception{Student3RecoveryChecks.realHeartbeatAndTimeout();}
    @Test void heartbeatFloodCloses()throws Exception{Student3RecoveryChecks.heartbeatFloodCloses();}
}
