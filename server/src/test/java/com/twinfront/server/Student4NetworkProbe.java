package com.twinfront.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Test-only multi-room TCP probe (Student 4, tasks 9 and 10).
 *
 * <p>It plays real two-client matches against a running server (the real {@code ServerMain}, locally or on a
 * cloud host) and records what a client can observe: Tick/s per room, complete snapshots per second, the largest
 * gap between snapshots, the acknowledgement time of legal MOVE requests (P50/P95/P99/max) and whether a match
 * ends and its room is released. Used for SRS NFR-002, NFR-003, NFR-004, NFR-006 and AC-13, AC-14, AC-21.
 *
 * <p>It does NOT measure client FPS, server CPU or memory (read those from the operating system of the server
 * host) and it never changes production code or configuration. A run against 127.0.0.1 is a development
 * measurement, not the cloud acceptance.
 *
 * <pre>
 * java -cp server\target\test-classes;server\target\classes;shared\target\classes;DEPS \
 *      com.twinfront.server.Student4NetworkProbe --host 127.0.0.1 --port 7777 --rooms 2 --seconds 60 --moves 100
 * </pre>
 * Options: --host, --port, --rooms (1..4), --seconds (10..600), --moves (10..600 per player), --factionA, --factionB
 * (OTTOMAN or BYZANTINE for slot 1 / slot 2) and --csv FILE.
 *
 * <p>With {@code --scenario lifecycle} (about 65 s) it does not measure load. It checks the match lifecycle against
 * the real server clock (SRS FR-060, FR-066, AC-21; item P-07 of the acceptance sheet): RECONNECT {@code --reconnectAfter}
 * seconds (5..29, default 28) after a drop, the end of the match 30 s after a longer absence, release of a finished
 * room 60 s after the end when nobody confirms leaving, and one player leaving while the other keeps the result.
 */
public final class Student4NetworkProbe {
    /** Faction of the room creator (slot 1) and of the joining player (slot 2); set from --factionA / --factionB. */
    private static volatile String factionA = "OTTOMAN", factionB = "BYZANTINE";

    private record Timed(ObjectNode node, long nanos) {}
    private record Snap(long nanos, long serverTick) {}

    /** One TCP client. A reader thread answers PING and routes responses, events and snapshots. */
    static final class Conn implements AutoCloseable {
        final String id;
        final Socket socket = new Socket();
        final DataInputStream in;
        final DataOutputStream out;
        final ConcurrentHashMap<String, CompletableFuture<Timed>> waiting = new ConcurrentHashMap<>();
        final BlockingQueue<ObjectNode> events = new LinkedBlockingQueue<>();
        final List<Snap> snaps = Collections.synchronizedList(new ArrayList<>());
        volatile ObjectNode lastSnapshot;
        volatile String room;
        volatile String readerFailure;
        /** First arrival (System.nanoTime) of each event type, and of "ROOM_UPDATE:<state>" for room updates. */
        final ConcurrentHashMap<String, Long> seenAt = new ConcurrentHashMap<>();

        Conn(String host, int port) throws IOException {
            this(host, port, UUID.randomUUID().toString());
        }

        /** A connection that claims an existing player identity, as a client does when it reconnects. */
        Conn(String host, int port, String playerId) throws IOException {
            id = playerId;
            socket.connect(new InetSocketAddress(host, port), 5000);
            socket.setTcpNoDelay(true);
            in = new DataInputStream(socket.getInputStream());
            out = new DataOutputStream(socket.getOutputStream());
            Thread.ofPlatform().daemon().name("probe-reader-" + id.substring(0, 4)).start(this::readLoop);
        }

        private void readLoop() {
            try {
                while (true) {
                    ObjectNode m = Frames.read(in);
                    long now = System.nanoTime();
                    String type = m.path("type").asText();
                    if (type.equals("PING")) {
                        synchronized (out) {
                            Frames.write(out, Frames.message("PONG").put("playerId", id)
                                    .put("requestId", m.path("requestId").asText()));
                        }
                        continue;
                    }
                    String requestId = m.path("requestId").asText("");
                    CompletableFuture<Timed> pending = requestId.isEmpty() ? null : waiting.remove(requestId);
                    if (pending != null) { pending.complete(new Timed(m, now)); continue; }
                    if (type.equals("STATE_SNAPSHOT")) {
                        lastSnapshot = m;
                        long tick = m.has("serverTick") ? m.path("serverTick").asLong()
                                : m.path("payload").path("matchTick").asLong();
                        snaps.add(new Snap(now, tick));
                    } else {
                        seenAt.putIfAbsent(type, now);
                        if (type.equals("ROOM_UPDATE")) seenAt.putIfAbsent("ROOM_UPDATE:" + m.path("payload").path("state").asText(), now);
                        events.add(m);
                    }
                }
            } catch (IOException e) {
                readerFailure = e.getClass().getSimpleName() + ": " + e.getMessage();
                waiting.values().forEach(f -> f.completeExceptionally(e));
            }
        }

        /** Sends a request and returns the matching response plus the time it took (send to receive). */
        Timed call(String type, Consumer<ObjectNode> payload) throws Exception {
            ObjectNode m = Frames.message(type).put("requestId", UUID.randomUUID().toString()).put("playerId", id);
            if (room != null) m.put("roomId", room);
            if (payload != null) payload.accept(m.withObject("/payload"));
            var future = new CompletableFuture<Timed>();
            waiting.put(m.path("requestId").asText(), future);
            long start = System.nanoTime();
            synchronized (out) { Frames.write(out, m); }
            Timed response = future.get(10, TimeUnit.SECONDS);
            return new Timed(response.node(), response.nanos() - start);
        }

        ObjectNode ok(String type, Consumer<ObjectNode> payload) throws Exception {
            ObjectNode r = call(type, payload).node();
            if (!r.path("payload").path("accepted").asBoolean(true) && !type.equals("HELLO"))
                throw new IllegalStateException(type + " rejected: " + r.path("payload"));
            return r;
        }

        ObjectNode await(String type, long millis) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
            while (true) {
                long left = deadline - System.nanoTime();
                if (left <= 0) throw new IllegalStateException("Timed out waiting for " + type
                        + (readerFailure == null ? "" : " (" + readerFailure + ")"));
                ObjectNode m = events.poll(left, TimeUnit.NANOSECONDS);
                if (m != null && type.equals(m.path("type").asText())) return m;
            }
        }

        /** Like await(), but for an event that must also satisfy a condition (for example a ROOM_UPDATE with state CLOSED). */
        ObjectNode awaitWhere(java.util.function.Predicate<ObjectNode> wanted, long millis, String what) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
            while (true) {
                long left = deadline - System.nanoTime();
                if (left <= 0) throw new IllegalStateException("Timed out waiting for " + what
                        + (readerFailure == null ? "" : " (" + readerFailure + ")"));
                ObjectNode m = events.poll(left, TimeUnit.NANOSECONDS);
                if (m != null && wanted.test(m)) return m;
            }
        }

        ObjectNode firstSnapshot(long millis) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(millis);
            while (lastSnapshot == null) {
                if (System.nanoTime() > deadline) throw new IllegalStateException("No STATE_SNAPSHOT received");
                Thread.sleep(10);
            }
            return lastSnapshot;
        }

        @Override public void close() throws IOException { socket.close(); }
    }

    /** Result of one room (two players). */
    static final class RoomResult {
        int room;
        String roomId = "";
        double windowSeconds, ticksPerSecond, snapshotsPerSecond, maxGapMillis;
        long snapshotCount, firstTick, lastTick;
        int moveSent, moveAccepted, moveRejected;
        double p50, p95, p99, max;
        boolean gameOverBoth, released;
        String failure = "";
    }

    private static double percentile(double[] sorted, double p) {
        if (sorted.length == 0) return Double.NaN;
        return sorted[Math.max(0, (int) Math.ceil(sorted.length * p) - 1)];
    }

    private static RoomResult runRoom(int index, String host, int port, int seconds, int moves, CyclicBarrier barrier) {
        RoomResult result = new RoomResult();
        result.room = index;
        try (Conn a = new Conn(host, port); Conn b = new Conn(host, port)) {
            for (Conn c : List.of(a, b))
                c.call("HELLO", p -> p.put("clientVersion", Frames.APP_VERSION));
            ObjectNode created = a.call("CREATE_ROOM", null).node();
            result.roomId = created.path("roomId").asText();
            a.room = b.room = result.roomId;
            b.ok("JOIN_ROOM", null);
            a.ok("SELECT_FACTION", p -> p.put("factionId", factionA));
            b.ok("SELECT_FACTION", p -> p.put("factionId", factionB));
            a.ok("SET_READY", p -> p.put("ready", true));
            b.ok("SET_READY", p -> p.put("ready", true));
            a.ok("START_GAME", null);
            ObjectNode loadingA = a.await("GAME_LOADING", 10_000), loadingB = b.await("GAME_LOADING", 10_000);
            a.ok("LOAD_READY", p -> { p.removeAll(); p.setAll((ObjectNode) loadingA.path("payload").deepCopy()); p.put("success", true); });
            b.ok("LOAD_READY", p -> { p.removeAll(); p.setAll((ObjectNode) loadingB.path("payload").deepCopy()); p.put("success", true); });
            a.await("GAME_STARTED", 15_000);
            b.await("GAME_STARTED", 15_000);
            ObjectNode snapA = a.firstSnapshot(10_000), snapB = b.firstSnapshot(10_000);
            // All rooms start their measuring window together.
            barrier.await(120, TimeUnit.SECONDS);

            long windowStart = System.nanoTime();
            int fromA = a.snaps.size(), fromB = b.snaps.size();
            List<Double> rtts = new ArrayList<>();
            String[] unit = {ownWorker(snapA, a.id), ownWorker(snapB, b.id)};
            int[][] origin = {ownCell(snapA, a.id), ownCell(snapB, b.id)};
            // The two players take turns: slot j belongs to player j % 2, so each player sends `moves` requests.
            // Every slot starts at a random 0-49 ms offset. The server answers commands on its 50 ms Tick, so a
            // request sent right after the previous acknowledgement would always meet the same point of the Tick and
            // hide the real spread of the acknowledgement time.
            int slots = moves * 2;
            long step = TimeUnit.SECONDS.toNanos(seconds) / slots;
            for (int j = 0; j < slots; j++) {
                long due = windowStart + j * step + TimeUnit.MILLISECONDS.toNanos(ThreadLocalRandom.current().nextInt(50));
                long wait = due - System.nanoTime();
                if (wait > 0) TimeUnit.NANOSECONDS.sleep(wait);
                int pi = j % 2;
                Conn c = pi == 0 ? a : b;
                int sx = origin[pi][0] < 80 ? 1 : -1, sy = origin[pi][1] < 80 ? 1 : -1;
                int tx = origin[pi][0] + 3 * sx, ty = origin[pi][1] + (((j / 2) % 2 == 0) ? 0 : 3 * sy);
                String id = unit[pi];
                Timed r = c.call("MOVE_UNIT", p -> p.put("unitId", id).put("targetX", tx).put("targetY", ty));
                result.moveSent++;
                if (r.node().path("payload").path("accepted").asBoolean()) result.moveAccepted++;
                else result.moveRejected++;
                rtts.add(r.nanos() / 1e6);
            }
            long remaining = windowStart + TimeUnit.SECONDS.toNanos(seconds) - System.nanoTime();
            if (remaining > 0) TimeUnit.NANOSECONDS.sleep(remaining);
            long windowEnd = System.nanoTime();

            List<Snap> mine;
            synchronized (a.snaps) { mine = new ArrayList<>(a.snaps.subList(fromA, a.snaps.size())); }
            mine.removeIf(s -> s.nanos() > windowEnd);
            if (mine.size() >= 2) {
                Snap first = mine.getFirst(), last = mine.getLast();
                result.windowSeconds = (last.nanos() - first.nanos()) / 1e9;
                result.snapshotCount = mine.size();
                result.firstTick = first.serverTick();
                result.lastTick = last.serverTick();
                result.ticksPerSecond = (last.serverTick() - first.serverTick()) / result.windowSeconds;
                result.snapshotsPerSecond = (mine.size() - 1) / result.windowSeconds;
                double gap = 0;
                for (int i = 1; i < mine.size(); i++) gap = Math.max(gap, (mine.get(i).nanos() - mine.get(i - 1).nanos()) / 1e6);
                result.maxGapMillis = gap;
            }
            double[] sorted = rtts.stream().mapToDouble(Double::doubleValue).sorted().toArray();
            result.p50 = percentile(sorted, .50);
            result.p95 = percentile(sorted, .95);
            result.p99 = percentile(sorted, .99);
            result.max = sorted.length == 0 ? Double.NaN : sorted[sorted.length - 1];

            // End the match and check that both clients learn the result and that the room is released.
            a.ok("SURRENDER", null);
            a.await("GAME_OVER", 10_000);
            b.await("GAME_OVER", 10_000);
            result.gameOverBoth = true;
            a.ok("LEAVE_ROOM", null);
            b.ok("LEAVE_ROOM", null);
            try (Conn c = new Conn(host, port)) {
                c.call("HELLO", p -> p.put("clientVersion", Frames.APP_VERSION));
                c.room = result.roomId;
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
                while (System.nanoTime() < deadline && !result.released) {
                    ObjectNode r = c.call("JOIN_ROOM", null).node();
                    result.released = "ROOM_NOT_FOUND".equals(r.path("payload").path("code").asText());
                    if (!result.released) Thread.sleep(100);
                }
            }
        } catch (Exception e) {
            result.failure = e.getClass().getSimpleName() + ": " + e.getMessage();
            barrier.reset();
        }
        return result;
    }

    // ---------------------------------------------------------------------------------------------------------
    // Scenario "lifecycle": checks of the match lifecycle with the REAL server clock (SRS FR-060, FR-066, AC-21;
    // acceptance sheet item P-07). The unit tests use shortened or simulated clocks; this scenario waits.
    // ---------------------------------------------------------------------------------------------------------

    /** Outcome of one lifecycle check. */
    static final class LifeResult {
        final String name, expected;
        double seconds = Double.NaN;
        boolean pass;
        String detail = "", failure = "";
        LifeResult(String name, String expected) { this.name = name; this.expected = expected; }
    }

    private record Started(String roomId, String tokenA, ObjectNode snapA, ObjectNode snapB) {}

    private static final java.util.function.Predicate<ObjectNode> CLOSED = m ->
            m.path("type").asText().equals("ROOM_UPDATE") && "CLOSED".equals(m.path("payload").path("state").asText());

    private static String code(ObjectNode answer) { return answer.path("payload").path("code").asText(); }

    private static boolean sixDigits(String roomId) { return roomId.matches("[1-9][0-9]{5}"); }

    /** Two clients create a room, choose factions, load and start a match (the same steps as runRoom). */
    private static Started startMatch(Conn a, Conn b) throws Exception {
        for (Conn c : List.of(a, b)) c.call("HELLO", p -> p.put("clientVersion", Frames.APP_VERSION));
        String roomId = a.call("CREATE_ROOM", null).node().path("roomId").asText();
        a.room = b.room = roomId;
        b.ok("JOIN_ROOM", null);
        a.ok("SELECT_FACTION", p -> p.put("factionId", factionA));
        b.ok("SELECT_FACTION", p -> p.put("factionId", factionB));
        a.ok("SET_READY", p -> p.put("ready", true));
        b.ok("SET_READY", p -> p.put("ready", true));
        a.ok("START_GAME", null);
        ObjectNode loadingA = a.await("GAME_LOADING", 10_000), loadingB = b.await("GAME_LOADING", 10_000);
        a.ok("LOAD_READY", p -> { p.removeAll(); p.setAll((ObjectNode) loadingA.path("payload").deepCopy()); p.put("success", true); });
        b.ok("LOAD_READY", p -> { p.removeAll(); p.setAll((ObjectNode) loadingB.path("payload").deepCopy()); p.put("success", true); });
        ObjectNode startedA = a.await("GAME_STARTED", 15_000);
        b.await("GAME_STARTED", 15_000);
        String token = startedA.path("payload").path("reconnectToken").asText();
        return new Started(roomId, token, a.firstSnapshot(10_000), b.firstSnapshot(10_000));
    }

    /** Nobody confirms leaving: the server must release the finished room by itself 60 s after the end (FR-066). */
    private static LifeResult retention(String host, int port) {
        LifeResult r = new LifeResult("room released 60 s after the end when nobody leaves", "ROOM_UPDATE CLOSED 59-62 s after GAME_OVER");
        try (Conn a = new Conn(host, port); Conn b = new Conn(host, port)) {
            Started s = startMatch(a, b);
            a.ok("SURRENDER", null);
            a.await("GAME_OVER", 10_000);
            b.await("GAME_OVER", 10_000);
            // Both stay connected (the reader threads answer PING) and neither sends LEAVE_ROOM.
            a.awaitWhere(CLOSED, 90_000, "ROOM_UPDATE CLOSED on player A");
            b.awaitWhere(CLOSED, 90_000, "ROOM_UPDATE CLOSED on player B");
            double secA = (a.seenAt.get("ROOM_UPDATE:CLOSED") - a.seenAt.get("GAME_OVER")) / 1e9;
            double secB = (b.seenAt.get("ROOM_UPDATE:CLOSED") - b.seenAt.get("GAME_OVER")) / 1e9;
            r.seconds = Math.max(secA, secB);
            String joinCode;
            try (Conn c = new Conn(host, port)) {
                c.call("HELLO", p -> p.put("clientVersion", Frames.APP_VERSION));
                c.room = s.roomId();
                joinCode = code(c.call("JOIN_ROOM", null).node());
            }
            a.room = null;
            b.room = null;
            boolean lobby = sixDigits(a.call("CREATE_ROOM", null).node().path("roomId").asText())
                    && sixDigits(b.call("CREATE_ROOM", null).node().path("roomId").asText());
            r.detail = String.format(Locale.ROOT, "CLOSED reached player A after %.3f s and player B after %.3f s; "
                    + "JOIN_ROOM on the old room -> %s; both players could open a new room: %s", secA, secB, joinCode, lobby);
            r.pass = Math.min(secA, secB) >= 59.0 && r.seconds <= 62.0 && "ROOM_NOT_FOUND".equals(joinCode) && lobby;
        } catch (Exception e) {
            r.failure = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        return r;
    }

    /** A player drops and comes back with the private token while the 30 s window is still open (FR-060). */
    private static LifeResult reconnectInWindow(String host, int port, double afterSeconds) {
        LifeResult r = new LifeResult("RECONNECT inside the 30 s window",
                String.format(Locale.ROOT, "accepted %.1f s after the drop; slot, faction and units kept; opponent not told GAME_OVER", afterSeconds));
        try (Conn a = new Conn(host, port); Conn b = new Conn(host, port)) {
            Started s = startMatch(a, b);
            String playerA = a.id;
            a.close();
            long dropped = System.nanoTime();
            long wait = dropped + (long) (afterSeconds * 1e9) - System.nanoTime();
            if (wait > 0) TimeUnit.NANOSECONDS.sleep(wait);
            try (Conn back = new Conn(host, port, playerA)) {
                back.call("HELLO", p -> p.put("clientVersion", Frames.APP_VERSION));
                back.room = s.roomId();
                ObjectNode answer = back.call("RECONNECT", p -> p.put("reconnectToken", s.tokenA())).node();
                r.seconds = (System.nanoTime() - dropped) / 1e9;
                boolean accepted = answer.path("payload").path("accepted").asBoolean();
                int slotAnswer = answer.path("payload").path("slot").asInt();
                ObjectNode snap = back.firstSnapshot(10_000);
                int slotSnapshot = 0;
                boolean factionKept = false;
                for (JsonNode row : snap.path("payload").path("players"))
                    if (playerA.equals(row.path("playerId").asText())) {
                        slotSnapshot = row.path("slot").asInt();
                        factionKept = factionA.equals(row.path("factionId").asText());
                    }
                boolean unitsKept = !ownWorker(snap, playerA).isEmpty();   // throws when the player lost its worker
                boolean opponentNotTold = !b.seenAt.containsKey("GAME_OVER");
                r.detail = String.format(Locale.ROOT, "RECONNECT answer accepted=%s code=%s after %.3f s; slot in answer=%d, slot in snapshot=%d; "
                        + "faction %s kept=%s; own worker still there=%s; opponent received GAME_OVER=%s",
                        accepted, code(answer), r.seconds, slotAnswer, slotSnapshot, factionA, factionKept, unitsKept, !opponentNotTold);
                r.pass = accepted && r.seconds < 30.0 && slotAnswer == 1 && slotSnapshot == 1 && factionKept && unitsKept && opponentNotTold;
                back.ok("SURRENDER", null);              // end the match cleanly
                back.await("GAME_OVER", 10_000);
                b.await("GAME_OVER", 10_000);
                back.ok("LEAVE_ROOM", null);
                b.ok("LEAVE_ROOM", null);
            }
        } catch (Exception e) {
            r.failure = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        return r;
    }

    /** A player stays away for more than 30 s: the match ends by DISCONNECT_TIMEOUT and the old token is dead (FR-060). */
    private static LifeResult expiry(String host, int port) {
        LifeResult r = new LifeResult("absence longer than the 30 s window",
                "GAME_OVER 29.5-31.5 s after the drop, winner = the player who stayed, late RECONNECT refused");
        try (Conn a = new Conn(host, port); Conn b = new Conn(host, port)) {
            Started s = startMatch(a, b);
            String playerA = a.id;
            a.close();
            long dropped = System.nanoTime();
            ObjectNode over = b.await("GAME_OVER", 60_000);
            r.seconds = (b.seenAt.get("GAME_OVER") - dropped) / 1e9;
            String winner = over.path("payload").path("winnerPlayerId").asText();
            String reason = over.path("payload").path("resultReason").asText();
            ObjectNode late;
            try (Conn back = new Conn(host, port, playerA)) {
                back.call("HELLO", p -> p.put("clientVersion", Frames.APP_VERSION));
                back.room = s.roomId();
                late = back.call("RECONNECT", p -> p.put("reconnectToken", s.tokenA())).node();
            }
            boolean lateAccepted = late.path("payload").path("accepted").asBoolean();
            r.detail = String.format(Locale.ROOT, "GAME_OVER reached the remaining player %.3f s after the drop; resultReason=%s; "
                    + "winner is the remaining player=%s; late RECONNECT accepted=%s code=%s",
                    r.seconds, reason, winner.equals(b.id), lateAccepted, code(late));
            r.pass = r.seconds >= 29.5 && r.seconds <= 31.5 && winner.equals(b.id) && !lateAccepted;
        } catch (Exception e) {
            r.failure = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        return r;
    }

    /** One player leaves the finished match explicitly: the other keeps the result screen, the leaver can open a new room (FR-066). */
    private static LifeResult singleLeave(String host, int port) {
        LifeResult r = new LifeResult("one player leaves after the end", "other player keeps the finished room; leaver opens a new room; both leave -> old room gone");
        try (Conn a = new Conn(host, port); Conn b = new Conn(host, port)) {
            Started s = startMatch(a, b);
            a.ok("SURRENDER", null);
            a.await("GAME_OVER", 10_000);
            b.await("GAME_OVER", 10_000);
            long start = System.nanoTime();
            a.ok("LEAVE_ROOM", null);
            a.room = null;
            String fresh = a.call("CREATE_ROOM", null).node().path("roomId").asText();
            String unit = ownWorker(s.snapB(), b.id);
            String stopCode = code(b.call("STOP", p -> p.put("unitId", unit)).node());
            TimeUnit.SECONDS.sleep(3);                    // B must not be told that the room is closed
            boolean bNotClosed = !b.seenAt.containsKey("ROOM_UPDATE:CLOSED");
            b.ok("LEAVE_ROOM", null);
            b.room = null;
            String oldJoin, freshJoin;
            try (Conn c = new Conn(host, port)) {
                c.call("HELLO", p -> p.put("clientVersion", Frames.APP_VERSION));
                c.room = s.roomId();
                oldJoin = code(c.call("JOIN_ROOM", null).node());
                c.room = fresh;
                freshJoin = code(c.call("JOIN_ROOM", null).node());
            }
            boolean bLobby = sixDigits(b.call("CREATE_ROOM", null).node().path("roomId").asText());
            r.seconds = (System.nanoTime() - start) / 1e9;
            r.detail = String.format(Locale.ROOT, "after A left: command of B -> %s (finished room kept); B was told CLOSED=%s; "
                    + "after B left: JOIN_ROOM old room -> %s, JOIN_ROOM A's new room -> %s; B could open a new room: %s",
                    stopCode, !bNotClosed, oldJoin, freshJoin, bLobby);
            r.pass = sixDigits(fresh) && "MATCH_ENDED".equals(stopCode) && bNotClosed && "ROOM_NOT_FOUND".equals(oldJoin)
                    && "OK".equals(freshJoin) && bLobby;
        } catch (Exception e) {
            r.failure = e.getClass().getSimpleName() + ": " + e.getMessage();
        }
        return r;
    }

    /** Runs the four lifecycle checks in parallel (each one in its own room) and prints one block per check. */
    private static int lifecycle(String host, int port, double reconnectAfter, String csv) throws Exception {
        System.out.printf(Locale.ROOT, "Student4NetworkProbe scenario=lifecycle host=%s port=%d reconnectAfter=%.1f s slot1=%s slot2=%s%n",
                host, port, reconnectAfter, factionA, factionB);
        System.out.printf("Probe JVM: Java %s, %d CPU threads, %s%n", System.getProperty("java.version"),
                Runtime.getRuntime().availableProcessors(), System.getProperty("os.name"));
        System.out.println("This run takes about 65 s because it waits for the real server clock (60 s retention, 30 s reconnect window).");
        List<java.util.function.Supplier<LifeResult>> jobs = List.of(
                () -> retention(host, port),
                () -> reconnectInWindow(host, port, reconnectAfter),
                () -> expiry(host, port),
                () -> singleLeave(host, port));
        LifeResult[] results = new LifeResult[jobs.size()];
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < jobs.size(); i++) {
            int index = i;
            threads.add(Thread.ofPlatform().name("probe-life-" + (i + 1)).start(() -> results[index] = jobs.get(index).get()));
        }
        for (Thread t : threads) t.join();

        boolean pass = true;
        StringBuilder rows = new StringBuilder("check,measuredSeconds,expected,result,detail,failure\n");
        for (LifeResult r : results) {
            boolean ok = r != null && r.failure.isEmpty() && r.pass;
            pass &= ok;
            if (r == null) continue;
            System.out.printf(Locale.ROOT, "[%s] %s: measured %s s (expected: %s)%n", ok ? "PASS" : "FAIL", r.name,
                    Double.isNaN(r.seconds) ? "n/a" : String.format(Locale.ROOT, "%.3f", r.seconds), r.expected);
            if (!r.detail.isEmpty()) System.out.println("        " + r.detail);
            if (!r.failure.isEmpty()) System.out.println("        FAILURE " + r.failure);
            rows.append(String.format(Locale.ROOT, "\"%s\",%s,\"%s\",%s,\"%s\",\"%s\"%n", r.name,
                    Double.isNaN(r.seconds) ? "" : String.format(Locale.ROOT, "%.3f", r.seconds), r.expected, ok ? "PASS" : "FAIL",
                    r.detail.replace("\"", "'"), r.failure.replace("\"", "'")));
        }
        System.out.println("Scope: what two real TCP clients can observe against the server that is running. Real clocks, no simulated time."
                + " It does not show the lobby of the JavaFX client; that part of P-07 needs a GUI match.");
        if (!csv.isEmpty()) Files.writeString(Path.of(csv), rows.toString(), StandardCharsets.UTF_8);
        System.out.println(pass ? "LIFECYCLE COMPLETED: all checks passed" : "LIFECYCLE FAILED: see lines above");
        return pass ? 0 : 1;
    }

    private static String ownWorker(ObjectNode snapshot, String playerId) {
        for (JsonNode u : snapshot.path("payload").path("units"))
            if (playerId.equals(u.path("ownerPlayerId").asText()) && "worker".equals(u.path("type").asText()))
                return u.path("unitId").asText();
        throw new IllegalStateException("Own worker not found in first snapshot");
    }

    private static int[] ownCell(ObjectNode snapshot, String playerId) {
        for (JsonNode u : snapshot.path("payload").path("units"))
            if (playerId.equals(u.path("ownerPlayerId").asText()) && "worker".equals(u.path("type").asText()))
                return new int[] {u.path("position").path("x").asInt(), u.path("position").path("y").asInt()};
        throw new IllegalStateException("Own worker not found in first snapshot");
    }

    private static String arg(String[] args, String name, String fallback) {
        for (int i = 0; i + 1 < args.length; i++) if (args[i].equals(name)) return args[i + 1];
        return fallback;
    }

    public static void main(String[] args) throws Exception {
        String host = arg(args, "--host", "127.0.0.1");
        int port = Integer.parseInt(arg(args, "--port", "7777"));
        int rooms = Integer.parseInt(arg(args, "--rooms", "2"));
        int seconds = Integer.parseInt(arg(args, "--seconds", "60"));
        int moves = Integer.parseInt(arg(args, "--moves", "100"));
        String csv = arg(args, "--csv", "");
        factionA = arg(args, "--factionA", "OTTOMAN");
        factionB = arg(args, "--factionB", "BYZANTINE");
        for (String f : List.of(factionA, factionB))
            if (!f.equals("OTTOMAN") && !f.equals("BYZANTINE")) throw new IllegalArgumentException("faction must be OTTOMAN or BYZANTINE");
        String scenario = arg(args, "--scenario", "load");
        double reconnectAfter = Double.parseDouble(arg(args, "--reconnectAfter", "28"));
        if (!scenario.equals("load") && !scenario.equals("lifecycle")) throw new IllegalArgumentException("--scenario must be load or lifecycle");
        if (reconnectAfter < 5 || reconnectAfter > 29) throw new IllegalArgumentException("--reconnectAfter must be 5..29 seconds");
        if (scenario.equals("lifecycle")) System.exit(lifecycle(host, port, reconnectAfter, csv));
        if (rooms < 1 || rooms > 4 || seconds < 10 || seconds > 600 || moves < 10 || moves > 600)
            throw new IllegalArgumentException("rooms 1..4, seconds 10..600, moves 10..600");
        System.out.printf(Locale.ROOT, "Student4NetworkProbe host=%s port=%d rooms=%d players=%d window=%d s MOVE requests per player=%d slot1=%s slot2=%s%n",
                host, port, rooms, rooms * 2, seconds, moves, factionA, factionB);
        System.out.printf("Probe JVM: Java %s, %d CPU threads, %s%n", System.getProperty("java.version"),
                Runtime.getRuntime().availableProcessors(), System.getProperty("os.name"));

        CyclicBarrier barrier = new CyclicBarrier(rooms);
        RoomResult[] results = new RoomResult[rooms];
        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < rooms; i++) {
            int index = i;
            threads.add(Thread.ofPlatform().name("probe-room-" + (i + 1)).start(
                    () -> results[index] = runRoom(index + 1, host, port, seconds, moves, barrier)));
        }
        for (Thread t : threads) t.join();

        boolean pass = true;
        StringBuilder rows = new StringBuilder("room,roomId,windowSeconds,firstTick,lastTick,ticksPerSecond,snapshots,snapshotsPerSecond,"
                + "maxSnapshotGapMs,moveSent,moveAccepted,moveRejected,rttP50Ms,rttP95Ms,rttP99Ms,rttMaxMs,gameOverBoth,roomReleased,failure\n");
        for (RoomResult r : results) {
            if (r == null) { pass = false; continue; }
            System.out.printf(Locale.ROOT,
                    "Room %d (id %s): window %.3f s; Tick %d..%d = %.3f Tick/s; snapshots %d = %.3f/s; max snapshot gap %.1f ms%n",
                    r.room, r.roomId, r.windowSeconds, r.firstTick, r.lastTick, r.ticksPerSecond, r.snapshotCount, r.snapshotsPerSecond, r.maxGapMillis);
            System.out.printf(Locale.ROOT,
                    "        MOVE requests sent=%d accepted=%d rejected=%d; ack time P50=%.3f ms P95=%.3f ms P99=%.3f ms max=%.3f ms%n",
                    r.moveSent, r.moveAccepted, r.moveRejected, r.p50, r.p95, r.p99, r.max);
            System.out.printf("        GAME_OVER on both clients=%s; room released after both left=%s%s%n",
                    r.gameOverBoth, r.released, r.failure.isEmpty() ? "" : "; FAILURE " + r.failure);
            rows.append(String.format(Locale.ROOT, "%d,%s,%.3f,%d,%d,%.3f,%d,%.3f,%.1f,%d,%d,%d,%.3f,%.3f,%.3f,%.3f,%s,%s,\"%s\"%n",
                    r.room, r.roomId, r.windowSeconds, r.firstTick, r.lastTick, r.ticksPerSecond, r.snapshotCount, r.snapshotsPerSecond,
                    r.maxGapMillis, r.moveSent, r.moveAccepted, r.moveRejected, r.p50, r.p95, r.p99, r.max, r.gameOverBoth, r.released,
                    r.failure.replace("\"", "'")));
            if (!r.failure.isEmpty() || !r.gameOverBoth || !r.released) pass = false;
        }
        System.out.println("Criteria shown for reference only (SRS V1.4): Tick/s 19-21 per room (NFR-002), snapshots 9-11/s (NFR-004), "
                + "MOVE ack P95 <= 200 ms on a development LAN and <= 500 ms on the cloud (NFR-003).");
        System.out.println("Scope: network behaviour seen by two real TCP clients per room. Not client FPS, not server CPU/memory, not a GUI match."
                + " Loopback/local results are development data; the acceptance run needs the cloud host.");
        if (!csv.isEmpty()) Files.writeString(Path.of(csv), rows.toString(), StandardCharsets.UTF_8);
        System.out.println(pass ? "PROBE COMPLETED: all rooms finished, GAME_OVER delivered, rooms released" : "PROBE FAILED: see lines above");
        System.exit(pass ? 0 : 1);
    }
}
