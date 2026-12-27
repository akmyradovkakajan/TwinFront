# Lords Of Kings — Student 1 Stage 02: Live multiplayer UI

**Base:** LordsOfKings-Student1-Stage01-Integration, SRS V1.4 / current team protocols.
This is a client-only overlay, not a replacement project. Copy the included client folder
into your existing integrated TwinFront directory. Leave server, shared, root pom, assets,
and other team files intact. Continue feature/frontend; no new branch required.

## Local Windows smoke test

From the integrated project root:

```powershell
mvn clean install
```

Terminal A (keep running):
```powershell
$env:SERVER_BIND = "127.0.0.1"
$env:SERVER_PORT = "7777"
java -jar .\server\target\twinfront-server-1.0.0-SNAPSHOT.jar
```
Terminal B and C, separately, from the root:
```powershell
mvn -pl client javafx:run
```

- Both: START GAME, address 127.0.0.1, port 7777, CONNECT.
- The second window on the same PC must tick "Temporary local test identity (second window)"
  before connecting, so it does not reuse the saved UUID. No new permanent player record.
- B: CREATE ROOM. C: enter its six-digit code, JOIN ROOM.
- Both select faction (same or different); both READY. Only host START MATCH.
- TEST_ONLY asset metadata is accepted solely for this integration stage; official map,
  balance versions and hash are checked.
- First server snapshot focuses the player's own Keep. The HUD comes from server snapshots.
- Left click selects an entity; right click issues move, worker gather on a resource node,
  or attack on an opponent entity. Only the owner can command a unit.
- Select your own Keep; TRAIN WORKER. Resource/queue/population changes must come from
  the server, never simulated locally. STOP stops a selected owned unit. 
- Q/E camera rotate, WASD/arrow keys camera pan, mouse wheel zoom, R reset, MY BASE.
- SURRENDER -> confirm. Both must receive the authoritative result; BACK TO LOBBY after result
  or disconnection. OFFLINE PREVIEW remains available independently.
- If server reports an error, use that message to diagnose instead of assuming success.

## Verification

The actual Stage01 server was launched on loopback with two Java NetworkClient peers.
The included NetworkSmokeCheck (manual main, not an automatic JUnit test) was compiled
and run with Java 21 against the team's server/shared classes. PASS: HELLO/WELCOME,
six-digit create/join, both same-faction players ready, map loading, independent owner slots,
real snapshots, worker train, move, heartbeat interval, surrender and opponent victory.
See stage02-network-smoke.txt for the observed log.

JavaFX SDK/Maven are not installed in the generation environment. The new GUI has
not been compiled or run there; the Windows build and two-window UI test above are
required before committing this overlay. No claim of final P0 acceptance.

## Scope

- New JavaFX lobby and live map/HUD, immutable snapshot projection, background socket
  IO, bounded outgoing queue, heartbeat and snapshot reassembly from Student 3's reference.
- No changes to server/shared rules, official config or static preview map.
- Still pending: complete build/train UI, multi-unit selection, reconnect UI, all commander
  actions, animation/official asset manifest, settings integration and cloud deployment.
  Disconnected sessions do not automatically reconnect. The user must not use this stage
  as a final multiplayer acceptance result.
- Port 7777 matches Student 3's server; Student 4's existing local settings default is 9000.
  The UI deliberately shows the server port explicitly rather than changing the shared baseline.
- Keep this TCP service on loopback for now. Huawei Cloud remote deployment, access restrictions,
  network security and two-room testing must be reviewed separately by Student 3.
