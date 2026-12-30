# Stage16: congestion/pathfinding performance correction

## Observed Windows failure (stage16-01)
Each client sustained 400 live ground units throughout 600 seconds; mean Canvas
submission rate 45.39/45.47 FPS. Both recorded approx. 9.14 snapshots/s and
18.28 ticks/s, plus at least one >1-second stale gap. The server log has
accepted movement commands around the common slowdown. Player2 also has a
separate 17.54-second aborted attempt. Preserve these failed/aborted reports.

The local source investigation reproduced a CPU bottleneck on dense group
movement/replanning. This does not establish that every Windows stall has that
cause; actual TCP performance must be remeasured on the target PC.

## Changes (server only)
- Per-search cache for walkability/occupancy; discarded immediately after each
  synchronous path search. Actual movement still checks current occupancy.
- Bounded reverse cardinal reachability check identifies small disconnected
  target components. If the component is too large, ordinary A* runs.
- Group fallback finds the nearest reachable eligible destination with a
  cardinal flood fill (legal diagonals never add new connectivity because both
  orthogonal sides must be traversable). It then uses the original weighted
  zero-heuristic search to the same destination, preserving shortest costs and
  ordering. This retains the original distance and row-major tie-break.
- Replanning snapshots reserved destinations in a set and considers only
  targets strictly closer to the original group anchor, as required by the
  existing acceptance rule.
- No tick frequency, population, costs, speed, collision, combat, wire
  protocol, asset manifest, or acceptance threshold changes.

## Optional unpaced CPU diagnostic (after rebuilding)
    java -cp ".\server\target\test-classes;.\server\target\twinfront-server-1.0.0-SNAPSHOT.jar" com.twinfront.server.game.Stage16MovementProbe 199 1200

This test-only diagnostic uses 400 units and two 199-worker MOVE groups. It
records 1200 engine ticks plus snapshot JSON generation, checks unchanged
population/no overlapping positions, and hashes the chronological wire
snapshots. It is not a 600-second TCP, GPU, production-economy or cloud test.

## Required real Windows retest
Close existing clients and test/production servers. Run:
    mvn clean install
    python client/tools/check_official_package.py

Use a fresh RunId (stage16-02) in three terminals; don't remove old evidence.
    powershell -NoProfile -ExecutionPolicy Bypass -File .\client\tools\Run-Stage16-TcpBenchmark.ps1 -Role Server -RunId stage16-02
    powershell -NoProfile -ExecutionPolicy Bypass -File .\client\tools\Run-Stage16-TcpBenchmark.ps1 -Role Player1 -RunId stage16-02
    powershell -NoProfile -ExecutionPolicy Bypass -File .\client\tools\Run-Stage16-TcpBenchmark.ps1 -Role Player2 -RunId stage16-02

Connect to 127.0.0.1:7788. Player1 creates; Player2 uses temporary local
identity and joins. Ready/start. Once Ground 200+200 appears, press F8 once
per client, within 10 seconds of each other. Both stay open and unminimized.
As before, exercise camera/minimap and movement on each side without reducing
ground population. Do not surrender/reconnect/stop early. After both finish:
    powershell -NoProfile -ExecutionPolicy Bypass -File .\client\tools\Run-Stage16-TcpBenchmark.ps1 -Role Verify -RunId stage16-02

A pass requires a genuine PASS_CONTROLLED_TCP_PAIR in the new pair-summary.json.
If failure recurs, inspect both fps.csv, summaries, hardware and server console.
Repeat the production two-room probe (Stage17) after changing backend code.

## Development-host checks (Linux Java 21, not Windows acceptance)
- JUnit server suite: 216 passed, 0 failed, 0 skipped, including four new
  pathfinding tests, group movement with 50/100/200 units, real TCP, combat,
  garrisoning, retention, and the Stage16 peer smoke test.
- Independent initial 1200-tick engine + JSON diagnostic, 398 units ordered
  to move: p95 178.67 ms before / 5.67 ms after; 318 / 3 ticks above 50 ms.
- Repeat with the included Stage16MovementProbe: before p95 132.35 ms,
  after p95 5.88 ms; 301 / 4 ticks above 50 ms. Baseline and optimized
  output contain the identical SHA-256 of all 600 chronological wire
  snapshots: 36465861e659da52eca8f7ee204ba99b7daef0872341969ca3ded3d0553b0956.
  Timing varies with JVM warm-up and machine load. This is not a system-wide
  guarantee or substitute for the Windows TCP retest.
