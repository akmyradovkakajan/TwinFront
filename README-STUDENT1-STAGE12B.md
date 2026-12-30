# Lords Of Kings — Stage12B — Frontend performance instrumentation
2026-12-29 · NFR-001 / AC-13 (client part)

## Scope
- Preserves Stage12A official 354-file asset manifest, all art, map/balance, animation atlases, audio, shared/server/network modules and game rules.
- Conservative rendering optimization: reuse the scalar rotated coordinates rather than allocating two Point2D objects for each entity projection; skip terrain rectangles wholly outside the conservatively expanded inverse-projected viewport. Same texture mapping, draw ordering, sprite bounds, zoom, smoothing and animations.
- F3 in a live battle toggles a diagnostic label (actual Canvas render-submission FPS, ground load by side, unit anchors visible and units submitted after culling). F8 starts/aborts a 600-second live recording. Click the battlefield first to focus the Canvas. Requires precisely 200 living ground units per side, including one on-map commander each, and a connected fresh snapshot. Hidden/garrisoned/dead units and reserved population do not count.
- A separate opt-in controlled renderer benchmark loads the official map and independently verifies the official manifest, finds a clear 22x22 area, renders 400 synthetic moving units (200 per side, all five unit types), plus real map scenery, with production GameRenderer/EntityRenderer, motion and animation. A synthetic 10Hz snapshot source moves the formation one cell per second around a loop; camera auto-rotates every 30s; zoom 0.75. This is a visual render stress test, not a server load test, actual multiplayer session, AI/pathfinding test or combat-effects worst-case.
- Timing uses monotonic actual completed Canvas render submissions, NOT AnimationTimer callbacks, fake timing or GPU present timestamps. CPU draw time is submission time, not GPU execution. Java heap sampling is not system RAM/VRAM. The full 600s average includes stalled intervals; every measurement bin is retained. Missing/stale snapshots, wrong load, fixture visibility loss, aborted/short runs cannot report a qualifying pass. The 15-second smoke is never acceptance.

## Install
Close both game clients and server, use clean feature/frontend after Stage12A:
```powershell
cd D:\TwinFront
git status
Expand-Archive -LiteralPath "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage12B-FPS-Benchmark.zip" -DestinationPath "D:\TwinFront-Stage12B" -Force
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Stage12B\Install-Stage12B.ps1" -ProjectRoot "D:\TwinFront"
mvn clean install
python client/tools/check_official_package.py
```
If an upstream checksum conflict appears, send the exact list. Do not overwrite local or teammate work.

## On the actual Windows PC
First quick smoke (10s warm-up + 15s measurement):
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ".\client\tools\Run-Stage12B-Benchmark.ps1" -ProjectRoot "D:\TwinFront" -Smoke
```
The actual 400-unit rendering screen should open automatically. Keep visible; close only after final text SMOKE_ONLY (or any failure). Full fixture (10s warm-up + 600s measurement):
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ".\client\tools\Run-Stage12B-Benchmark.ps1" -ProjectRoot "D:\TwinFront"
```
Leave the window visible, keep the display awake, use the default 1280x760 scene or maximize, and do not minimize. CPU/GPU/OS/RAM, Java version, Git HEAD, map/config SHA-256 and official manifest version are captured in hardware.txt. Report is summary.json and fps.csv in the printed evidence directory. The measurement ends automatically after 600 seconds, but the window stays open so the result can be read.
PASS_RENDER_FIXTURE means the local controlled workload reached >=30 mean render FPS at correct load, not completed end-to-end acceptance. INVALID_LOAD and FAIL_FPS are actual outcomes to investigate, not reasons to edit the data. Use a Windows 10/11 representative quad-core, 8GB RAM, integrated GPU machine for the original NFR-001 baseline, or disclose all hardware differences.

## Actual multiplayer
Start the Stage12A official local server as previously:
```powershell
$env:SERVER_ASSET_MANIFEST_VERSION = (Get-Content .\client\src\main\resources\assets\asset-manifest.version -Raw).Trim()
$env:SERVER_PORT = "7777"
java -jar .\server\target\twinfront-server-1.0.0-SNAPSHOT.jar
```
Then use two separate client terminals, each with the live-launch option to collect its own hardware record:
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File ".\client\tools\Run-Stage12B-Benchmark.ps1" -ProjectRoot "D:\TwinFront" -Live
```
Use 127.0.0.1:7777, separate identities, create/join, choose factions, Ready, Start Match. Confirm OFFICIAL loading and normal movement/attack/selection/UI. F3 displays diagnostics even with normal initial 3+3 units (not NFR load); F8 must refuse a recording at 3+3.
To execute actual NFR-001 multiplayer workload, coordinate with Student 2/3 for a test-only server fixture or legally train the complete armies; do not increase the production resource balance or bypass validation. Wait for 200+200 living ground units, both commanders on map. Click battlefield, press F8, keep visible for ten minutes, use movement/camera and maintain full load (do not kill units). A shorter run or a disconnected match is not acceptance. Collect each client's actual logs and identify the tested representative machine. A local fixture pass alone does not establish multiplayer performance or actual GPU-present FPS; if required, corroborate with a platform frame profiler. NFR-002 Huawei Cloud tick test remains Student 3's separate task.

## Commit only after GUI and tests
```powershell
git status --short
git add client/src/main/java/com/twinfront/Main.java client/src/main/java/com/twinfront/frontend/performance/ client/src/main/java/com/twinfront/frontend/rendering/EntityRenderer.java client/src/main/java/com/twinfront/frontend/rendering/GameRenderer.java client/src/main/java/com/twinfront/frontend/rendering/TerrainRenderer.java client/src/main/java/com/twinfront/frontend/ui/LiveGameScreen.java client/src/main/java/com/twinfront/frontend/ui/LivePerformance.java client/src/main/java/com/twinfront/frontend/ui/RenderBenchmarkScreen.java client/src/test/java/com/twinfront/frontend/performance/ client/tools/Run-Stage12B-Benchmark.ps1 client/docs/stage12b-tests.txt README-STUDENT1-STAGE12B.md
git diff --cached --stat
git commit -m "feat(frontend): instrument 400-unit renderer and live FPS benchmark"
git push origin feature/frontend
git status
```
Review evidence before committing actual reports; never commit machine captures or unverified sample results blindly.
