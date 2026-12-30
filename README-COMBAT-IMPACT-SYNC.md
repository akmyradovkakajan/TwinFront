# Combat impact synchronization — December 30, 2026

Incremental patch on develop after WallGate-AutoCombat-Fix. Rebuild all three
modules (shared, server, client) and restart both clients and server.

## Cause and solution
Previously a snapshot already contained reduced HP, then the client detected
cooldown reset and began the attack animation. Cannonballs and arrows arrived
well after the visible HP change; fatal targets could disappear before release.

The server now broadcasts additive GAME_EVENT / COMBAT_HITS notifications,
before the corresponding snapshot and death events. Each strike contains the
source/target IDs, source type, owners, confirmed grid coordinates, cooldown
ticks and effective damage (overkill clipped). Batches are at most 64 strikes.
The existing snapshot, game rules, attack range, cadence, pathfinding,
selection, population, HP authority and win/lose rules are unchanged.

The client queues the notification until the matching authoritative snapshot is
accepted. A single presentation timeline drives attack pose, release sound,
projectile flight, HP bar/selected living unit HP, hit flash, impact particles,
and the start of death/collapse. Confirmed simultaneous hits are presented
individually and lethal entities retained solely as non-interactive visuals
until their last effective impact. Neither pending damage nor retained visuals
may be used to send orders or decide victory. A keep's final collapse gets
additional presentation time before the result overlay.

Default visual impact after confirmation snapshot:
- melee/Sultan/Emperor: 425 ms (release/contact);
- Archer/Horse Archer/Tower: 900 ms (600 ms release + 300 ms flight);
- cannon: 1580 ms (1200 ms release + 380 ms flight).
The duration is bounded by the unit's cooldown. These are presentation timings,
not delays in the server. The health/selection authority stays immediate.
Older servers lacking COMBAT_HITS retain the old cooldown-detection fallback;
this synchronization fix requires the updated server and both updated clients.
Reconnect resets all pending presentation. No asset file or manifest changed.

## Integration
Student 2, Student 3 and Student 4 should retain the additive COMBAT_HITS
contract when merging their modules. Existing event data and wire version 2
remain unchanged for all prior event types. The new event has a hits array.

The controlled Java/JUnit tests and real TCP tests are recorded in the
delivery's TEST-RESULTS.txt. Full JavaFX/Maven build, official asset package
and manual multiplayer visual QA remain required on Windows; the 400-unit
ten-minute multiplayer run was not repeated for the new event stream.
