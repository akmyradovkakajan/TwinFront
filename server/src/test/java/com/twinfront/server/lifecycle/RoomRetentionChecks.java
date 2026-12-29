package com.twinfront.server.lifecycle;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/** Task 7 checks for the post-match retention rule. Shared by JUnit and the standalone runner. */
public final class RoomRetentionChecks {
    private static final long SEC = Duration.ofSeconds(1).toNanos();
    private static final String ROOM_A = "123456", ROOM_B = "654321";
    private static final String P1 = "00000000-0000-4000-8000-000000000001";
    private static final String P2 = "00000000-0000-4000-8000-000000000002";
    private static final String P3 = "00000000-0000-4000-8000-000000000003";
    private static final String P4 = "00000000-0000-4000-8000-000000000004";

    private static void require(boolean ok, String msg) { if (!ok) throw new AssertionError(msg); }
    private static void eq(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) throw new AssertionError("expected=" + expected + " actual=" + actual);
    }
    private static void rejects(Runnable r, String what) {
        try { r.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Must reject: " + what);
    }

    /** LC-13: nothing is released before 60 s; the boundary itself is due. */
    static void sixtySecondRule() {
        var r = new RoomRetention();
        require(r.markFinished(ROOM_A, Set.of(P1, P2), 0), "first registration");
        eq(List.of(), r.collectDue(59 * SEC + 999_999_999L));
        require(r.tracks(ROOM_A), "still tracked before 60 s");
        eq(List.of(ROOM_A), r.collectDue(60 * SEC));
    }

    static void defaultIsSixtySeconds() {
        eq(60L * SEC, RoomRetention.DEFAULT_RETENTION_NANOS);
        rejects(() -> new RoomRetention(0), "zero retention");
        rejects(() -> new RoomRetention(-1), "negative retention");
    }

    /** A due room is reported exactly once and then forgotten. */
    static void reportedOnlyOnce() {
        var r = new RoomRetention();
        r.markFinished(ROOM_A, Set.of(P1, P2), 0);
        eq(List.of(ROOM_A), r.collectDue(61 * SEC));
        eq(List.of(), r.collectDue(120 * SEC));
        eq(0, r.size());
        require(r.isEmpty() && !r.tracks(ROOM_A), "registry empty after release");
    }

    /** Both players confirm leaving: released at once, long before 60 s. */
    static void bothLeaveReleasesEarly() {
        var r = new RoomRetention();
        r.markFinished(ROOM_A, Set.of(P1, P2), 0);
        require(!r.confirmLeave(ROOM_A, P1, 5 * SEC), "one leave is not enough");
        require(r.confirmLeave(ROOM_A, P2, 6 * SEC), "second leave completes the pair");
        eq(List.of(ROOM_A), r.collectDue(6 * SEC));
    }

    /** One player leaving must NOT release the room: the other still reads the result screen. */
    static void singleLeaveKeepsRoom() {
        var r = new RoomRetention();
        r.markFinished(ROOM_A, Set.of(P1, P2), 0);
        r.confirmLeave(ROOM_A, P1, 10 * SEC);
        eq(List.of(), r.collectDue(30 * SEC));
        eq(List.of(ROOM_A), r.collectDue(60 * SEC));
    }

    static void repeatedLeaveIsIgnored() {
        var r = new RoomRetention();
        r.markFinished(ROOM_A, Set.of(P1, P2), 0);
        require(!r.confirmLeave(ROOM_A, P1, SEC), "first leave");
        require(!r.confirmLeave(ROOM_A, P1, 2 * SEC), "same player twice must not count as both");
        eq(List.of(), r.collectDue(3 * SEC));
    }

    static void unknownInputsAreIgnored() {
        var r = new RoomRetention();
        r.markFinished(ROOM_A, Set.of(P1, P2), 0);
        require(!r.confirmLeave("999999", P1, SEC), "unknown room");
        require(!r.confirmLeave(ROOM_A, P3, SEC), "player not in this match");
        require(!r.confirmLeave(ROOM_A, null, SEC), "null player");
        require(!r.confirmLeave(null, P1, SEC), "null room");
        eq(List.of(), r.collectDue(2 * SEC));
        require(r.tracks(ROOM_A), "room untouched by bad input");
    }

    /** Registering the same finished match again must never push the deadline back. */
    static void markFinishedDoesNotExtend() {
        var r = new RoomRetention();
        require(r.markFinished(ROOM_A, Set.of(P1, P2), 0), "first");
        require(!r.markFinished(ROOM_A, Set.of(P1, P2), 30 * SEC), "second registration ignored");
        eq(List.of(ROOM_A), r.collectDue(60 * SEC));
    }

    /** FR-066 / AC-21: two rooms never influence each other. */
    static void roomsAreIsolated() {
        var r = new RoomRetention();
        r.markFinished(ROOM_A, Set.of(P1, P2), 0);
        r.markFinished(ROOM_B, Set.of(P3, P4), 20 * SEC);
        r.confirmLeave(ROOM_A, P1, SEC);
        r.confirmLeave(ROOM_A, P2, SEC);
        eq(List.of(ROOM_A), r.collectDue(SEC));
        require(r.tracks(ROOM_B), "room B unaffected by room A release");
        eq(List.of(), r.collectDue(79 * SEC));
        eq(List.of(ROOM_B), r.collectDue(80 * SEC));
    }

    static void forgetRemovesRoom() {
        var r = new RoomRetention();
        r.markFinished(ROOM_A, Set.of(P1, P2), 0);
        r.forget(ROOM_A);
        r.forget("999999");
        eq(List.of(), r.collectDue(1000 * SEC));
        eq(0, r.size());
    }

    static void invalidInputsRejected() {
        var r = new RoomRetention();
        rejects(() -> r.markFinished(null, Set.of(P1, P2), 0), "null room");
        rejects(() -> r.markFinished("012345", Set.of(P1, P2), 0), "leading zero");
        rejects(() -> r.markFinished("12345", Set.of(P1, P2), 0), "five digits");
        rejects(() -> r.markFinished("12345a", Set.of(P1, P2), 0), "letter");
        rejects(() -> r.markFinished(ROOM_A, null, 0), "null players");
        rejects(() -> r.markFinished(ROOM_A, Set.of(P1), 0), "one player");
        rejects(() -> r.markFinished(ROOM_A, Set.of(P1, P2, P3), 0), "three players");
        Set<String> withNull = new HashSet<>(); withNull.add(P1); withNull.add(null);
        rejects(() -> r.markFinished(ROOM_A, withNull, 0), "null element");
        eq(0, r.size());
    }

    /** System.nanoTime() may be negative or wrap; the comparison uses subtraction like ReconnectRegistry. */
    static void nanoTimeWraparound() {
        var r = new RoomRetention();
        long start = Long.MAX_VALUE - 10 * SEC;
        r.markFinished(ROOM_A, Set.of(P1, P2), start);
        eq(List.of(), r.collectDue(start + 59 * SEC));
        eq(List.of(ROOM_A), r.collectDue(start + 60 * SEC));
        var n = new RoomRetention();
        n.markFinished(ROOM_B, Set.of(P3, P4), -100 * SEC);
        eq(List.of(), n.collectDue(-41 * SEC));
        eq(List.of(ROOM_B), n.collectDue(-40 * SEC));
    }

    /** Two threads leave the same finished rooms at the same time: each room completes exactly once. */
    static void concurrentLeaves() throws Exception {
        var r = new RoomRetention();
        int rooms = 200;
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < rooms; i++) {
            String id = Integer.toString(100000 + i);
            ids.add(id);
            r.markFinished(id, Set.of(P1, P2), 0);
        }
        AtomicInteger completions = new AtomicInteger();
        CountDownLatch go = new CountDownLatch(1);
        Thread t1 = new Thread(() -> leaveAll(r, ids, P1, go, completions));
        Thread t2 = new Thread(() -> leaveAll(r, ids, P2, go, completions));
        t1.start(); t2.start(); go.countDown(); t1.join(); t2.join();
        eq(rooms, completions.get());
        var due = r.collectDue(SEC);
        eq(rooms, due.size());
        eq(rooms, new HashSet<>(due).size());
        eq(0, r.size());
    }

    private static void leaveAll(RoomRetention r, List<String> ids, String player, CountDownLatch go, AtomicInteger done) {
        try { go.await(); } catch (InterruptedException e) { throw new IllegalStateException(e); }
        for (String id : ids) if (r.confirmLeave(id, player, SEC)) done.incrementAndGet();
    }

    interface Check { void run() throws Exception; }
    private static int passed, failed;
    private static void run(String name, Check c) {
        try { c.run(); passed++; System.out.println("PASS " + name); }
        catch (Throwable t) { failed++; System.out.println("FAIL " + name + ": " + t); }
    }

    public static void main(String[] args) {
        run("LC-13 sixty second rule", RoomRetentionChecks::sixtySecondRule);
        run("default is 60 s and bad retention rejected", RoomRetentionChecks::defaultIsSixtySeconds);
        run("due room reported only once", RoomRetentionChecks::reportedOnlyOnce);
        run("both players leaving releases early", RoomRetentionChecks::bothLeaveReleasesEarly);
        run("one player leaving keeps the room", RoomRetentionChecks::singleLeaveKeepsRoom);
        run("repeated leave is ignored", RoomRetentionChecks::repeatedLeaveIsIgnored);
        run("unknown room/player/null ignored", RoomRetentionChecks::unknownInputsAreIgnored);
        run("registering twice never extends the deadline", RoomRetentionChecks::markFinishedDoesNotExtend);
        run("two rooms are isolated", RoomRetentionChecks::roomsAreIsolated);
        run("forget removes a room", RoomRetentionChecks::forgetRemovesRoom);
        run("invalid inputs rejected", RoomRetentionChecks::invalidInputsRejected);
        run("nanoTime wraparound / negative", RoomRetentionChecks::nanoTimeWraparound);
        run("concurrent leaves complete each room once", RoomRetentionChecks::concurrentLeaves);
        System.out.println("TOTAL: " + passed + " PASSED, " + failed + " FAILED");
        if (failed > 0) System.exit(1);
    }
}
