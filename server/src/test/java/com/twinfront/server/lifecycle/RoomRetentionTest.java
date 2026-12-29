package com.twinfront.server.lifecycle;

import org.junit.jupiter.api.Test;

/** Maven / JUnit 5 entry; shares the real assertions with the standalone runner. */
class RoomRetentionTest {
    @Test void sixtySecondRule() { RoomRetentionChecks.sixtySecondRule(); }
    @Test void defaultIsSixtySeconds() { RoomRetentionChecks.defaultIsSixtySeconds(); }
    @Test void reportedOnlyOnce() { RoomRetentionChecks.reportedOnlyOnce(); }
    @Test void bothLeaveReleasesEarly() { RoomRetentionChecks.bothLeaveReleasesEarly(); }
    @Test void singleLeaveKeepsRoom() { RoomRetentionChecks.singleLeaveKeepsRoom(); }
    @Test void repeatedLeaveIsIgnored() { RoomRetentionChecks.repeatedLeaveIsIgnored(); }
    @Test void unknownInputsAreIgnored() { RoomRetentionChecks.unknownInputsAreIgnored(); }
    @Test void markFinishedDoesNotExtend() { RoomRetentionChecks.markFinishedDoesNotExtend(); }
    @Test void roomsAreIsolated() { RoomRetentionChecks.roomsAreIsolated(); }
    @Test void forgetRemovesRoom() { RoomRetentionChecks.forgetRemovesRoom(); }
    @Test void invalidInputsRejected() { RoomRetentionChecks.invalidInputsRejected(); }
    @Test void nanoTimeWraparound() { RoomRetentionChecks.nanoTimeWraparound(); }
    @Test void concurrentLeaves() throws Exception { RoomRetentionChecks.concurrentLeaves(); }
    @Test void repeatedSecondLeaveDoesNotSignalAgain() {
        var r=new RoomRetention();
        r.markFinished("123456",java.util.Set.of("a","b"),0);
        org.junit.jupiter.api.Assertions.assertFalse(r.confirmLeave("123456","a",1));
        org.junit.jupiter.api.Assertions.assertTrue(r.confirmLeave("123456","b",2));
        org.junit.jupiter.api.Assertions.assertFalse(r.confirmLeave("123456","b",3));
        org.junit.jupiter.api.Assertions.assertEquals(java.util.List.of("123456"),r.collectDue(4));
    }
}
