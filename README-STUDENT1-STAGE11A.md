# Lords Of Kings — Student 1 Stage11A (2026-12-29)
## Cinematic menus, multiplayer lobby, loading and match results

Baseline: `feature/frontend` commit `eee05d808d16d7e4e14ffbcf7152ee7757dc5fec`. The leader reported the integrated develop Maven build passed. This is an additive delta, only client files and documentation.

### Delivered
- Main menu (FR-001): Create room, Join room, Settings (clearly labeled as a future update), and Exit game; visible connection status. Create/Join enter the actual TCP lobby with the appropriate instructions; no requests are sent before an explicit connection. Exit menu uses confirmation. Stage11B implements settings and audio; OS-window close/surrender handling is still a separate requirement.
- Original AI-assisted 1672×941 landscape background, with a slow reversible zoom while the main menu is attached. No imitation of an existing title's UI or assets. Both factions maintain their current art identity. The backdrop is menu-only at /ui/art/frontier.png, not part of the gameplay directional asset roster. Independent team provenance/rights review is pending.
- Lobby (FR-002/005/006–012): readable connection status and server feedback, six-digit numeric room field and working clipboard button, two faction cards using existing actual Keep art, host/guest slots and ready markers, existing local-test identity and offline preview. Only the host can start when the server reports READY; both players can select the same empire.
- Loading (FR-078): in-lobby modal overlay, using ROOM_UPDATE.loading and the existing validated GAME_LOADING callback, with indeterminate progress (no fake numerical percentage). Displays real local manifest acceptance/rejection, waiting for both players and actual rollback/error. Lobby controls are disabled while the overlay is shown; server loading deadline and protocol are unmodified. On GAME_STARTED only, the verified NetworkClient grant opens the existing LiveGameScreen.
- Dedicated result presentation: Victory, Defeat, Draw, or explicit Result unavailable for malformed authoritative data. The reason and elapsed match duration come from server resultReason/endTick; the client does not invent a winner, timer, or match statistic. The same outcome is displayed once even if received in both a final snapshot and GAME_OVER. Return to lobby or view the final battlefield. Gameplay commands stay blocked after the match ends. DEVELOPMENT manifest notice remains visible on the result screen.
- Resizable JavaFX layout, scrollable lobby for short desktop windows. CSS is isolated from game.css. NetworkClient, server, shared, map 2.2, pathfinding, gameplay sprites/animation, config and asset-manifest version remain unchanged.

### Install on Windows PowerShell 5.1
Close server, relay and all game clients. Ensure that the existing branch is clean and has commit eee05d8. Extract the ZIP outside the repository and run:
```powershell
cd D:\TwinFront
git switch feature/frontend
git status
Expand-Archive -Path "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage11A-Menu-and-Lobby.zip" -DestinationPath "D:\TwinFront-Stage11A" -Force
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Stage11A\Install-Stage11A.ps1" -ProjectRoot "D:\TwinFront"
mvn clean install
```
The installer verifies every file against the exact normalized baseline or already-installed final hash and backs up replaced files in a sibling directory. It aborts before changing anything if a conflict occurs; send the conflict list, do not force overwrite. No git commit/push runs automatically.

### Interactive test
Open server terminal:
```powershell
cd D:\TwinFront
$env:SERVER_ASSET_MANIFEST_VERSION = (Get-Content .\client\src\main\resources\assets\asset-manifest.version -Raw).Trim()
$env:SERVER_PORT = "7777"
java -jar .\server\target\twinfront-server-1.0.0-SNAPSHOT.jar
```
Run each client in a separate terminal:
```powershell
cd D:\TwinFront
$env:LOK_ALLOW_DEVELOPMENT_ASSETS = "1"
mvn -pl client javafx:run
```
1. Inspect title, backdrop zoom, Create/Join, Exit confirmation. Resize to the minimum size and maximize. Inspect the lobby scroll layout and faction card art.
2. Create a room with player 1, copy the displayed code and paste it into player 2's Join field. Player 2 uses temporary test identity. Confirm real connection and host/guest markers; only host Start becomes enabled after both select a faction and mark Ready. Check same-faction and different-faction games.
3. Inspect loading progress on both clients. Verify the existing development manifest notice, connection/ready state and 160×160 map V2.2. Loading may finish too quickly to see both phases on fast machines; do not artificially delay the network. Test command dispatch, movement and animation unchanged.
4. In a separate test, omit LOK_ALLOW_DEVELOPMENT_ASSETS for one client (start a new PowerShell terminal or remove the environment variable). Expect local failure, server cancellation and lobby rollback, with Ready cleared. Do not change the real manifest or map files to force failure.
5. In a match, confirm surrender for one player. Expect the surrendering player DEFEAT and the other VICTORY with the same server reason and duration. View battlefield, verify commands stay blocked, then Back to lobby. The DRAW screen can be exercised by a real authoritative draw (e.g. match time limit); unit tests cover all current draw reasons. Never fake server outcomes for evidence.
6. Re-test existing reconnect via the local relay from Stage09B. Record actual manual results, including screenshots. The code already interprets DRAW_MIXED_FORFEIT; no rule change.
7. When satisfied, stage and review changes:
```powershell
git status --short
git add client/src/main/java/com/twinfront/frontend/ui/
git add client/src/main/resources/css/menu.css client/src/main/resources/ui/art/frontier.png
git add client/src/test/java/com/twinfront/frontend/ui/
git add client/docs/stage11a-tests.txt client/docs/stage11a-art-provenance.md README-STUDENT1-STAGE11A.md
git diff --cached --stat
git commit -m "feat(frontend): redesign menus lobby loading and result screens"
git push origin feature/frontend
```

### Actual verification and remaining scope
12/12 JUnit Jupiter tests passed using Java 21 and real Jackson/JUnit dependencies; ten Java files successfully parsed using the Java compiler front end. No JavaFX runtime or Maven executable was available in this generation environment, so full JavaFX type/build verification, GUI layout and end-to-end acceptance must be done on Windows. The installer itself must be exercised on Windows. No cloud or FPS performance results asserted. No changes to network reliability or the official assets manifest. FR-004 settings implementation, audio, in-match HUD polish, in-match window-close confirmation and pending backend-dependent features remain separate.
