# Lords Of Kings - Student 1 / Stage 01 (2026-12-27)

## Purpose and scope
A separate candidate integration tree, not a replacement for the team's Git history.
Student 1 source was migrated to client/src/main/java/com/twinfront/frontend, preserving the original Main and menu navigation. This candidate contains Student 3's 2026-12-27 final submitted baseline with Student 2's 2026-12-26 Task04 GameEngine and tests overlaid as in the earlier integration check. Shared and server sources are unchanged relative to that combined candidate. The older Student 4 client settings classes are retained unchanged. The parent/client dependency setup follows the team's multi-module Maven structure. The JavaFX plugin in client targets com.twinfront.Main. No fresh Git commit or push has been made.

## Run on Windows (extract to a different directory from D:\TwinFront)
From the directory containing parent pom.xml:
```powershell
mvn clean install
mvn -pl client javafx:run
```
Select START GAME > FRONTEND PREVIEW. This is **OFFLINE PREVIEW**, not a local match or live connection. The existing Create/Join buttons explicitly remain unconnected. After verification, merge the candidate into a dedicated integration branch from the committed frontend. Do not overwrite the existing .git directory.

## Changes
- Official 160x160 map version 2.1 with canonical digest validated via OfficialMatchMetadata; official balance version 1.4. Removed the duplicated frontend-preview JSON inputs from the candidate. Shared remains the source of truth.
- Initial keeps, four workers and two commanders, resource nodes, terrain layers and bridge overlay. For this visual-only preview, slot 1 Ottoman and slot 2 Byzantine. Same-faction matches remain a live-server option and will not be inferred from the slot in the real client.
- Camera uses 160 grid, four rotations; Base 1 / Base 2; visible terrain coordinate bounds. Q/E, WASD, scroll, R and tile selection.
- AssetManager wired to terrain and entity renderers; PNGs override shape placeholders when matching files are supplied. The two original WebP source references are preserved but not used as final directional assets. No official four-direction asset manifest is claimed.
- Preview HUD shows five configured initial resources, initial population 3/200, initial time 30:00 and selected tile/object info. Time is intentionally static. No simulation, command API, or server connection is implied.
- Original project title corrected in UI.

## Graphics contract (candidate; agree on orientation and manifest before final P0 acceptance)
Asset paths are relative to client/src/main/resources/assets:
- terrain/grass.png, terrain/forest.png, terrain/rock.png, terrain/water.png, terrain/bridge.png, terrain/farm.png 
- resources/tree_0.png, resources/wood_0.png, resources/boulder_0.png, resources/stone_0.png, resources/food_0.png, resources/gold_0.png, resources/iron_0.png
- buildings/ottoman/keep_0.png, buildings/byzantine/keep_0.png
- units/ottoman/worker_0.png, units/byzantine/worker_0.png, units/ottoman/sultan_0.png, units/byzantine/emperor_0.png
- For each directional object provide _0, _90, _180, _270.png for the four camera views; check view orientation against Q/E in game. Single non-directional PNG is preview fallback only, not P0 four-direction acceptance.
- Terrain images are 2:1 diamond PNG; larger source resolution is fine. Object PNGs should be cropped, transparent and aligned at bottom-center anchor; nominal building scale width=(footprintW+footprintH)*32 and unit/resource width=64 logical pixels. Adjust anchor/scale per object when integrating the final manifest. Previous V2 pack has a different path and per-image anchor convention and must be adapted before importing.
- Dedicated check for 88 P0 directional images and final real assetManifestVersion remains pending.

## Validation
- Headless PreviewMapChecks: 6/6, compiled and executed using Java 21 with the existing team dependency jars.
- Added JUnit tests for map and projection/camera. Projection tests and full JavaFX/Maven runtime could not be executed in this environment (JavaFX libraries and Maven unavailable). Run Windows commands above and report output. No 87/87 combined team regression is claimed for the newly modified JavaFX client; the server/shared code is byte-identical to the previously verified combined baseline.
- Next: live TCP client and lobby, official asset loading confirmation, snapshot-driven scene/HUD, input command routing, reconnect/result UI, final art, full cloud and frontend tests.
