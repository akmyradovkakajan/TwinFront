package com.twinfront.server;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.List;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import com.twinfront.server.game.GameEngine;
import com.twinfront.shared.protocol.GameWireAdapter;

/** 双人大厅，slot 1 为 Host，slot 2 为 Guest。RoomService 负责同步。 */
class Room {
    final String id;
    final List<ClientSession> players = new ArrayList<>(2);

    String loadingId;
    String workerId;
    long loadDeadline;
    final Set<String> loaded = new HashSet<>();
    GameEngine engine;
    long tick;
    boolean finished;
    long nextTick;
    final ArrayDeque<PendingCommand> commands = new ArrayDeque<>();
    record PendingCommand(String playerId, ObjectNode request, GameWireAdapter.Decoded decoded) {}

    Room(String id) { this.id = id; }

    String state() {
        if (engine != null) return finished ? "FINISHED" : "IN_GAME";
        if (loadingId != null) return "READY";
        return players.size() == 2 && players.stream().allMatch(p -> p.faction != null && p.ready)
                ? "READY" : "WAITING";
    }

    void putState(ObjectNode payload, String state) {
        payload.put("state", state);
        payload.put("hostId", players.isEmpty() ? null : players.getFirst().playerId);
        payload.put("loading", loadingId != null);
        ArrayNode list = payload.putArray("players");
        for (int i = 0; i < players.size(); i++) {
            ClientSession p = players.get(i);
            if (p.room != this) continue; // 终局已离开者不再显示，保留原槽位编号。
            list.addObject().put("playerId", p.playerId).put("slot", i + 1)
                    .put("factionId", p.faction).put("ready", p.ready).put("connected", !p.isClosed());
        }
    }

    void broadcast(ObjectNode event) { players.forEach(p -> { if (p.room == this) p.send(event); }); }
}
