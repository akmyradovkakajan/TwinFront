# Lords Of Kings — Student 1 Stage 04: terrain art and continuous motion

Client-only overlay for the Stage03-Interaction version. No changes to server, shared, SRS values, network messages, room logic, map coordinates or collision. No new branch needed.

## Build and run (Windows PowerShell)

Close both JavaFX game windows and stop the old server with Ctrl+C first. Extract and copy over the current D:\TwinFront (feature/frontend):

```powershell
cd D:\TwinFront
$stage = "D:\TwinFront-Stage04"
Expand-Archive -Path "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage04-Graphics-Motion.zip" -DestinationPath $stage -Force
robocopy "$stage\client" ".\client" /E
Copy-Item "$stage\README-STUDENT1-STAGE04.md" .
mvn clean install
```

After BUILD SUCCESS, run the server in one terminal:
```powershell
java -jar .\server\target\twinfront-server-1.0.0-SNAPSHOT.jar
```
Run `mvn -pl client javafx:run` in two other terminals. The second client uses the temporary local test identity.

## Rendering changes

- Movement interpolation now uses the authoritative configured speed (worker/most infantry/commanders: 2 cells/sec; horseArcher: 3; artillery: 1). The old 100 ms interpolation made a 500 ms worker step look like a jump followed by a pause. The client now fills the whole step interval with continuous motion.
- Adjacent known segments only, bounded jitter handling, direction follows the displayed movement. No prediction, no diagonal shortcut, no change to pathfinding. Lost snapshot/correction can snap to authority. Visual movement trails up to roughly one known cell step; selection uses the displayed location.
- Rendering targets up to 60 fps on JavaFX pulse, not a guaranteed benchmark. Early viewport culling avoids sorting invisible objects. Smooth sprite filtering.
- World-space terrain texture patterns repeat across both axes (edge-matched mirrored texture tiles). Pan, zoom, rotation preserve the logical 160 x 160 map and the 64 x 32 tile projection. No visible checkerboard.
- 6 active terrain materials (grass, forest, rock, water, bridge, farm); one spare soil texture for a future approved map design.
- Transparent original resource art (tree/wood, stone/boulder, gold, iron, food).
- New neutral Ottoman and Byzantine keep, worker, sultan/emperor sprites. Historic-themed red and blue silhouettes. Older Byzantine keep preserved as keep-legacy.png; original church untouched.
- Correct sprite scaling and ground anchor; subtle visual walking bob for the new neutral unit sprites. Player ownership ring remains separate from faction styling, important for same-faction matches.

## Art limitations / provenance

These are newly generated original illustrative game assets, using image generation and packaged with transparent cutouts, not assets copied from another title. Art direction is historical-inspired, not a guarantee of exact period accuracy.
Terrain images use 768x768 repeat textures assembled from generated terrain material images. Neutral unit and building sprites are ONE view. They are not substitutes for the 88 directional P0 files or real walk/attack/gather/death animation frames. Four-direction camera and directional file lookup still work: later directional frames automatically override neutral fallback. Other unit/building types still use the existing placeholders until their sprites are delivered. See client/docs/asset-checklist-p0.csv and client/docs/art-production-guide.md.

## Checks

Headless Java execution: 16 assertions groups passed (5 visual regression, 5 continuous motion, 2 asset checks, 4 interaction regression). Assets decoded and alpha verified; all 7 terrain textures match opposite edges. Server/shared directories confirmed byte-identical to Stage03. Full JavaFX GUI/Maven build and two-window FPS must be checked on Windows; no JavaFX toolkit installed in the artifact preparation environment.

Manual checks:
1. Move a worker across open ground: motion should not jump and pause every tile.
2. Move at 90 degree turns: correct display and no diagonal shortcut through obstacles.
3. Compare the two clients; same authoritative positions and resource counts eventually.
4. Rotate Q/E through four angles, zoom 75–150%; textures follow camera and no tile lines.
5. Check both faction bases, resources and worker/commander cutouts are visible; same-faction matches distinguish owner rings.
6. Repeat previous Stage03 build, train, gathering, selection, HP, construction and placement actions.
7. Observe FPS in both windows; if rendering stutters, report hardware and scenario for next performance pass.

## Dependencies on other contributors

Student 2: actual routes, diagonal vs four-neighbor movement, configured speed/balance and combat/garrison implementation. Student 3: protocol, network latency/reconnect, server deployment. Student 4: official map/config changes and validation. None changed here.

