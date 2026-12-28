# Lords Of Kings — Stage10A: 8-direction movement and art integration (2026-12-29)

## Scope and baseline
- Install only on the integrated `feature/frontend` branch after Stage09C (and Stage08C original artwork). Student 2's supplied review-fixed ZIP is reported by Student 2 as commit 61c20fd; the included GameEngine.java and Pathfinder.java bytes match the supplied package. Preserve all Student 3 network/server entry points and Student 4 Shared/map/balance. The 7 Student 2 tests and 3 source documents retain their origin. Do not replace the entire repository with Student 2's older full ZIP.
- 8-neighbour authoritative A*, octile distance, diagonal cost √2, no corner cutting, consistent actual speed, updated attack Facing and individual group NO_PATH results. Student 2's original changes are imported without rewriting their logic.
- The network still uses NORTH/EAST/SOUTH/WEST (X-axis ties); client presentation independently derives eight headings from known adjacent snapshot steps and target coordinates. Initial/reconnect/large corrections use wire Facing when diagonal history is not available. Neither the UI nor animation changes server game state.
- Existing 4-camera-direction geometry, map footprint, resources, game duration, population and numerical balance remain unchanged. Every heading/camera combination maps to a unit sprite angle (0, 45, 90, 135, 180, 225, 270, 315). Attack visuals use the nearest target footprint edge, preserve cooldown timing, interpolate movement using Euclidean length, and show each group response summary. No weapon stats altered. Additional atlases are loaded on first use to avoid doubling the initial atlas preload; profile first-use and 400-unit performance on the target PC.
- Keep original realistic Stage08C PNGs and atlases, including cannon crews. Add 40 separately generated new 45/135/225/315 unit views and 40 matching 16-frame atlases (640 new animation frames). Combined with the unchanged original views, this gives 80 bases and 80 atlases (1,280 animation frames). New missing exact assets safely fall back to an existing direction; exact base without atlas uses a small continuous visual bob without inventing frames. True death atlas is not part of this update; existing death fade retained.
- Stage09C asset verification is retained and schema upgraded to 2 (4 building/camera directions; 8 unit directions). Independent required roster: 80 unit + 48 P0 building views = 128 P0. This is the leader's new visual extension, to be reflected in the formal SRS/SDD. It does not change the Shared Facing enum. Strict mode checks the complete roster, actual hashes, PNG and rights review. DEVELOPMENT is explicit, not official release; all clients and the server must agree on the new manifest version.

## Install Windows PowerShell 5.1
Close the game clients, relay and server Java processes. Keep local work; installer aborts on unexpected hashes before copying anything and accepts already-imported identical files. It checks original art as well as new code/assets and creates a backup of replaced files. If Stage09C is missing, install that package first. If any conflict remains, send the conflict list instead of forcing an overwrite.

```powershell
cd D:\TwinFront
git switch feature/frontend
git status
Expand-Archive -Path "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage10A-EightDirection-Integration.zip" -DestinationPath "D:\TwinFront-Stage10A" -Force
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Stage10A\Install-Stage10A.ps1" -ProjectRoot "D:\TwinFront"
python client/tools/generate_asset_manifest.py --check
mvn clean install
```

## Local real multiplayer smoke test
Server terminal:
```powershell
cd D:\TwinFront
$env:SERVER_ASSET_MANIFEST_VERSION = (Get-Content .\client\src\main\resources\assets\asset-manifest.version -Raw).Trim()
$env:SERVER_PORT = "7777"
java -jar .\server\target\twinfront-server-1.0.0-SNAPSHOT.jar
```
Client A and B (separate terminals; second player selects temporary identity):
```powershell
cd D:\TwinFront
$env:LOK_ALLOW_DEVELOPMENT_ASSETS = "1"
mvn -pl client javafx:run
```
Connect 127.0.0.1:7777, create/join room, choose factions, both READY then START MATCH. Test:
1. Move an Ottoman worker and Byzantine worker in the eight world headings. Verify both clients agree on position and the unit turns to the correct sprite. Rotate Q/E through four camera rotations while moving. Test free diagonal, walls and blocked corners.
2. Inspect the five distinct units per faction (commanders exist at start and are not trainable; train the four other types where allowed). Verify individual and group walking. Test mixed reachable/blocked group; expect accepted count and NO_PATH count. Verify no movement teleport.
3. Test close and ranged attacks where supported by the current backend. Facing points at the target, no accelerated movement or attack loop; cannon still has crew. Check attack phase, construction and gathering.
4. Test reconnect and existing commands. Validate no missing-art exception, no animation stalls, no large scale shifts, no changes to official map/config. Perform 400-unit 10-minute FPS acceptance separately on the target PC; do not label this passed based on headless checks.

## Commit after actual verification
Commit your client implementation/assets/tests separately from the imported Student 2 source. Do not edit Student 2's feature/game-logic branch or overwrite other members' work.
```powershell
git add client README-STUDENT1-STAGE10A.md
git commit -m "feat(frontend): support eight-direction movement and animation"
git add server/src/main/java/com/twinfront/server/game/GameEngine.java server/src/main/java/com/twinfront/server/game/Pathfinder.java
git add server/src/test/java/com/twinfront/server/game/Task05BuildingChecks.java server/src/test/java/com/twinfront/server/game/Task05BuildingTest.java server/src/test/java/com/twinfront/server/game/Task06AttackFacingChecks.java server/src/test/java/com/twinfront/server/game/Task06AttackFacingTest.java server/src/test/java/com/twinfront/server/game/Task06MovementChecks.java server/src/test/java/com/twinfront/server/game/Task06MovementTest.java server/src/test/java/com/twinfront/server/game/Task56Support.java
git add docs/12_Student2_Task06_Pathfinding.md docs/13_Student2_Task06_Route_Fix.md "docs/14_SRS_V1.4_移动寻路变更.md"
git commit -m "chore(integration): import Student 2 task 05-06 revision 61c20fd"
git push origin feature/frontend
git log -1 --oneline
```
If the project already contains those exact Student 2 files as committed changes, the second commit may be unnecessary. See git status and staged diff. Send the latest commit ID and `client/docs/Student2-Stage10A-Handoff.zh.md` to Student 2, Student 3 and Student 4. If needed, export just the complete client after committing:
```powershell
git archive --format=zip --output D:\LordsOfKings-Student1-Stage10A-Client.zip HEAD client
```

## Artwork and release acceptance
The original source sheets and actual packed image files are kept in the package. AI-assisted artwork is visually inspected for primary orientation and file structure; independent team review of fine visual alignment, copyright/license/provenance and final acceptance remains pending. Do not set rightsReviewed or directionReviewed merely because a SHA-256 check passes. The 48 P0 building directional views are separate unfinished work, so the final strict OFFICIAL release remains blocked.

See client/docs/stage10a-tests.txt for actual headless and local TCP results, client/docs/stage10a-art-qa.csv for packed frames, and client/docs/stage10a-all-eight-unit-views.jpg for the complete static roster.
