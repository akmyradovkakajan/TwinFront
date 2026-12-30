package com.twinfront.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.server.Student3MatchChecks.Harness;
import com.twinfront.server.Student3MatchChecks.Peer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * SRS V1.4 AC-26 (and the commander part of AC-28): a player who reconnects keeps the same Player ID, slot and
 * faction, still owns the same units and buildings, and still cannot command the enemy. Real loopback TCP against the
 * real RoomService, using the network harness of Student 3 (one restore with the reconnect token, 29 s window).
 *
 * Student 4, edition 13. It only reads what a client can see in the STATE_SNAPSHOT after RECONNECT.
 */
class ReconnectKeepsFactionTest {

    @Test void differentFactionsKeepFactionSlotAndCommanderAfterReconnect() throws Exception {
        reconnectKeeps("OTTOMAN", "BYZANTINE", "sultan", "emperor");
    }

    @Test void sameFactionKeepsOwnershipAfterReconnect() throws Exception {
        reconnectKeeps("BYZANTINE", "BYZANTINE", "emperor", "emperor");
    }

    private static void reconnectKeeps(String factionA, String factionB, String commanderA, String commanderB) throws Exception {
        try (Harness h = new Harness(30000)) {
            Peer a = h.peer(), b = h.peer();
            a.create();
            b.join(a.room);
            select(a, factionA);
            select(b, factionB);
            a.ready();
            b.ready();
            accepted(a.call(a.msg("START_GAME")));
            accepted(a.call(a.load(a.event("GAME_LOADING"), true)));
            accepted(b.call(b.load(b.event("GAME_LOADING"), true)));
            String token = a.event("GAME_STARTED").path("payload").path("reconnectToken").asText();
            b.event("GAME_STARTED");

            JsonNode before = snapshot(a, 0).path("payload");
            assertPlayer(before, a.id, 1, factionA);
            assertPlayer(before, b.id, 2, factionB);
            assertEquals(commanderA, commanderOf(before, a.id), "commander of the host before the disconnect");
            assertEquals(commanderB, commanderOf(before, b.id), "commander of the guest before the disconnect");
            String ownUnit = firstUnitOf(before, a.id, "worker");
            String enemyUnit = firstUnitOf(before, b.id, "worker");

            // the host loses the connection and comes back with the private token
            String id = a.id, room = a.room;
            a.close();
            Thread.sleep(200);
            Peer restored = h.peer(id);
            restored.room = room;
            ObjectNode reconnect = restored.msg("RECONNECT");
            payload(reconnect).put("reconnectToken", token);
            ObjectNode granted = restored.call(reconnect);
            accepted(granted);
            assertEquals(1, granted.path("payload").path("slot").asInt(), "slot announced in the RECONNECT answer");

            JsonNode after = snapshot(restored, 1).path("payload");
            assertPlayer(after, id, 1, factionA);          // same slot, same faction
            assertPlayer(after, b.id, 2, factionB);        // the opponent is untouched
            assertEquals(commanderA, commanderOf(after, id), "commander of the host after RECONNECT");
            assertEquals(commanderB, commanderOf(after, b.id), "commander of the guest after RECONNECT");
            assertEquals(count(before, "units", id), count(after, "units", id), "the host kept all of its units");
            assertEquals(count(before, "buildings", id), count(after, "buildings", id), "the host kept its Keep");
            for (JsonNode u : after.path("units"))
                if (id.equals(u.path("ownerPlayerId").asText()))
                    assertEquals(factionA, u.path("factionId").asText(), "faction of a unit owned by the restored player");

            // identity is still the same: own units obey, the enemy's do not (same faction is still hostile)
            ObjectNode own = restored.msg("STOP");
            payload(own).put("unitId", ownUnit);
            accepted(restored.call(own));
            ObjectNode enemy = restored.msg("STOP");
            payload(enemy).put("unitId", enemyUnit);
            ObjectNode refused = restored.call(enemy);
            assertEquals("NOT_OWNER", refused.path("payload").path("code").asText(), "enemy unit after RECONNECT");
        }
    }

    // ------------------------------------------------------------------ helpers
    private static ObjectNode payload(ObjectNode m) { return m.withObject("/payload"); }

    private static void accepted(ObjectNode response) {
        assertTrue(response.path("payload").path("accepted").asBoolean(),
                "expected accepted, got " + response.path("type").asText() + " " + response.path("payload"));
    }

    private static void select(Peer p, String faction) throws Exception {
        ObjectNode m = p.msg("SELECT_FACTION");
        payload(m).put("factionId", faction);
        accepted(p.call(m));
    }

    private static ObjectNode snapshot(Peer p, long minTick) throws Exception {
        return p.waitFor("STATE_SNAPSHOT", m -> m.path("payload").path("matchTick").asLong() >= minTick);
    }

    private static void assertPlayer(JsonNode snapshot, String playerId, int slot, String faction) {
        for (JsonNode row : snapshot.path("players")) {
            if (playerId.equals(row.path("playerId").asText())) {
                assertEquals(slot, row.path("slot").asInt(), "slot of " + playerId);
                assertEquals(faction, row.path("factionId").asText(), "faction of " + playerId);
                return;
            }
        }
        fail("player " + playerId + " is missing in the snapshot");
    }

    private static String commanderOf(JsonNode snapshot, String playerId) {
        for (JsonNode u : snapshot.path("units")) {
            String type = u.path("type").asText();
            if (playerId.equals(u.path("ownerPlayerId").asText()) && (type.equals("sultan") || type.equals("emperor"))) return type;
        }
        return "none";
    }

    private static String firstUnitOf(JsonNode snapshot, String playerId, String type) {
        for (JsonNode u : snapshot.path("units"))
            if (playerId.equals(u.path("ownerPlayerId").asText()) && type.equals(u.path("type").asText()))
                return u.path("unitId").asText();
        throw new AssertionError("no " + type + " of " + playerId + " in the snapshot");
    }

    private static int count(JsonNode snapshot, String array, String playerId) {
        int n = 0;
        for (JsonNode e : snapshot.path(array)) if (playerId.equals(e.path("ownerPlayerId").asText())) n++;
        return n;
    }
}
