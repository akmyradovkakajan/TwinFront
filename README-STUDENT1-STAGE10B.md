# Lords Of Kings — Stage10B: smooth authoritative movement (2026-12-29)

## Problem / Video
The supplied 21.9-second 30 fps screen recording shows a worker's selected HP marker moving about 55 pixels in one recorded frame (11.033–11.067 s) while the castle and terrain remain static. The same pattern occurs around 12.667 s. This is a visible position discontinuity, not simply a walk sprite frame change. Frame coordinates were estimated from the green HP bars; no server packet log was provided.

The Stage10A interpolation discards unfinished transitions when a new known adjacent edge arrives with more than 150 ms left in the previous edge, when two edges are pending, or when the current snapshot tick is more than four ticks ahead. With the 20 Hz server and 10 Hz snapshots these conditions can occur under ordinary delivery jitter. A repeatable regression test causes the old renderer to jump directly from x=10.2 to x=12.0 at the same wall-clock time.

## Changes
- Client-only: SnapshotMotion preserves the active displayed world position and queues confirmed adjacent steps in their actual order, including diagonals and corners. It no longer rejects an adjacent edge merely because a snapshot was missed or the next edge arrived early.
- Nominal duration is Euclidean distance / official moveSpeed. When the pending route is more than 150 ms behind, unfinished edges are retimed from their exact current position: cosmetic catch-up is at most 120% of nominal speed. No instant change of position. All prior confirmed turns remain intact.
- The existing eight-direction visual facing and distance-driven gait remain in use. No modification to Student 2's GameEngine, Pathfinder, simulation speed, Student 3's network, Student 4's Shared, or the asset manifest.
- Never interpolate across an unobserved nonadjacent route or force a unit through a wall. An actual reconnect explicitly clears interpolation and uses the new authoritative snapshot. A defensive queue limit of 64 edges protects against abnormal streams. Missing intermediate path data or a genuine authoritative relocation still requires resynchronization rather than inventing an unsafe route; brief pauses may remain during delayed delivery or UI frame drops.

## Install (Windows PowerShell 5.1)
Close all active game clients, relay and server. Keep all existing local changes. The installer validates every replacement against the exact Stage10A baseline before modifying anything; matching already-installed files are accepted. Any conflict must be reviewed, not overwritten.

```powershell
cd D:\TwinFront
git switch feature/frontend
Expand-Archive -Path "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage10B-SmoothMotion-Fix.zip" -DestinationPath "D:\TwinFront-Stage10B" -Force
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Stage10B\Install-Stage10B.ps1" -ProjectRoot "D:\TwinFront"
mvn clean install
```

## Multiplayer retest on target Windows PC
Server terminal:
```powershell
cd D:\TwinFront
$env:SERVER_ASSET_MANIFEST_VERSION = (Get-Content .\client\src\main\resources\assets\asset-manifest.version -Raw).Trim()
$env:SERVER_PORT = "7777"
java -jar .\server\target\twinfront-server-1.0.0-SNAPSHOT.jar
```
Run each client in its own terminal (temporary identity only for second client):
```powershell
cd D:\TwinFront
$env:LOK_ALLOW_DEVELOPMENT_ASSETS = "1"
mvn -pl client javafx:run
```
1. Start one match. Select the two workers and commander as in the recording.
2. Move them left/right several times, issuing new orders before all units arrive. Then move diagonally and through turns around the castle. Observe HP bars/selection rings, not only sprite poses. Verify no one-frame jump for normal adjacent movement.
3. Test individual worker, cavalry and cannon (nominal speeds 2/3/1 tiles per second). Actual formation positions may differ, since the server handles unit collision and pathfinding. Verify the units reach their server destinations.
4. Rotate camera and test both faction clients. Verify reconnection and combat remain unchanged. A severe transport gap can still force authoritative resync.
5. Save actual results; do not mark GUI, 400-unit FPS or cloud acceptance complete until run.

## Commit after actual verification
```powershell
git add client/src/main/java/com/twinfront/frontend/rendering/SnapshotMotion.java client/src/test/java/com/twinfront/frontend/rendering/ContinuousMotionTest.java README-STUDENT1-STAGE10B.md client/docs/stage10b-tests.txt
git diff --cached --stat
git commit -m "fix(frontend): preserve unit motion across snapshot jitter"
git push origin feature/frontend
```
