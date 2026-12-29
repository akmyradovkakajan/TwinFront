package com.twinfront.server.lifecycle;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * In-memory post-match retention rule (SRS FR-066, AC-21): a finished room is released when BOTH
 * players have confirmed leaving, or 60 seconds after the match ended, whichever comes first.
 *
 * <p>The component only decides WHEN a room is due. It never touches rooms, sessions or game engines;
 * the caller (RoomService) closes the rooms returned by {@link #collectDue(long)}. Time is passed in as
 * {@code System.nanoTime()}-style values, so tests can use any number instead of waiting 60 seconds.
 * Rooms never share state: every entry is keyed by its own Room ID.
 */
public final class RoomRetention {
    public static final long DEFAULT_RETENTION_NANOS = Duration.ofSeconds(60).toNanos();

    private final long retentionNanos;
    private final Map<String, Entry> finished = new HashMap<>();

    private static final class Entry {
        final long deadline;
        final Set<String> players;
        final Set<String> left = new HashSet<>();
        Entry(long deadline, Set<String> players) { this.deadline = deadline; this.players = players; }
        boolean everyoneLeft() { return left.containsAll(players); }
    }

    public RoomRetention() { this(DEFAULT_RETENTION_NANOS); }

    public RoomRetention(long retentionNanos) {
        if (retentionNanos <= 0) throw new IllegalArgumentException("Retention must be positive");
        this.retentionNanos = retentionNanos;
    }

    /**
     * Registers a finished match. Calling it again for the same room is ignored, so the 60 s
     * period is never extended. Returns true only for the first registration.
     */
    public synchronized boolean markFinished(String roomId, Set<String> playerIds, long now) {
        requireRoomId(roomId);
        if (playerIds == null || playerIds.size() != 2 || playerIds.stream().anyMatch(Objects::isNull))
            throw new IllegalArgumentException("A match has exactly two distinct players");
        if (finished.containsKey(roomId)) return false;
        finished.put(roomId, new Entry(now + retentionNanos, Set.copyOf(playerIds)));
        return true;
    }

    /**
     * A player confirmed leaving the finished room. Returns true when this leave completes the pair
     * (both players left), so the caller can release the room immediately. Unknown rooms, unknown
     * players and repeated leaves are ignored and return false.
     */
    public synchronized boolean confirmLeave(String roomId, String playerId, long now) {
        Entry e = finished.get(roomId);
        if (e == null || playerId == null || !e.players.contains(playerId)) return false;
        if (!e.left.add(playerId)) return false;
        return e.everyoneLeft();
    }

    /**
     * Returns every room that is due (both players left, or the deadline passed) and removes it from
     * the registry, so a room is reported exactly once.
     */
    public synchronized List<String> collectDue(long now) {
        List<String> due = new ArrayList<>();
        for (var it = finished.entrySet().iterator(); it.hasNext();) {
            var current = it.next();
            Entry e = current.getValue();
            if (e.everyoneLeft() || now - e.deadline >= 0) {
                due.add(current.getKey());
                it.remove();
            }
        }
        return List.copyOf(due);
    }

    /** Drops a room that was closed by another path (for example the host left). */
    public synchronized void forget(String roomId) { finished.remove(roomId); }

    public synchronized boolean tracks(String roomId) { return finished.containsKey(roomId); }

    public synchronized int size() { return finished.size(); }

    public synchronized boolean isEmpty() { return finished.isEmpty(); }

    private static void requireRoomId(String roomId) {
        if (roomId == null || !roomId.matches("[1-9][0-9]{5}")) throw new IllegalArgumentException("Invalid room ID");
    }
}
