# Stage16 — controlled 400-unit TCP/JavaFX performance acceptance

Baseline: develop 2131422d53ea87faf597716518b59e5d8b254a5e (2026-12-30), Stage15 accepted.

## Purpose and limits
Stage14 measured the production renderer + minimap with all 400 anchors visible, but synthetic snapshots.
Stage16 measures the normal network client, complete fragment assembly, live snapshots, JavaFX Canvas, minimap,
HUD and tooltip pipeline, and the real RoomService scheduler over TCP for 600 seconds with two clients.
To avoid spending most of the 30-minute match building armies, use the existing Student3 test scenario to train
197 additional workers per side offline with extra in-memory food and 1-second worker training.
At tick 16160 there are 200 living on-map units per player (199 workers + 1 commander), no queued units,
and about 16:32 remaining. The live scheduler is unchanged (20 ticks/s, one complete snapshot every 2 ticks).
The official terrain, resource files, asset manifest and the production balance files are unchanged.
This is a **controlled performance integration fixture**, not a normal economy/balance or cloud acceptance.
The fixture is available only from test-classes, explicitly opted in, bound to 127.0.0.1:7788.
Do not launch it as the public server. Normal ServerMain on port 7777 remains unmodified.
RoomService now initializes the envelope tick from the actual engine snapshot; regular new games still start at 0.

## Build (Windows)
Close other clients and servers. From D:\TwinFront:
    mvn clean install
    python client/tools/check_official_package.py

Both BUILD SUCCESS and OFFICIAL PACKAGE PASS must be observed.

## Run
Use 3 independent PowerShell terminals; choose the same fresh RunId for all roles.
Terminal 1:
    powershell -NoProfile -ExecutionPolicy Bypass -File .\client\tools\Run-Stage16-TcpBenchmark.ps1 -Role Server -RunId stage16-01
Terminal 2:
    powershell -NoProfile -ExecutionPolicy Bypass -File .\client\tools\Run-Stage16-TcpBenchmark.ps1 -Role Player1 -RunId stage16-01
Terminal 3:
    powershell -NoProfile -ExecutionPolicy Bypass -File .\client\tools\Run-Stage16-TcpBenchmark.ps1 -Role Player2 -RunId stage16-01

Connect both clients to 127.0.0.1 port **7788** (not 7777). Check temporary local test identity on the second client.
Player1 creates a room; Player2 joins it; choose Ottoman and Byzantine; both Ready, then Start.
The fixture is prepared on the server after loading confirmation. Check server log:
    STAGE16 CONTROLLED fixture prepared: room=...... tick=16160 units=400 ...
Both clients must show CONTROLLED TCP FIXTURE and Ground 200 + 200.
Keep both windows unminimized and visible; use two monitors if available, otherwise arrange them so both are visible.
Press F8 in Player1 then Player2 immediately (within 10 seconds). Do not press F8 again until complete.
Rotate camera, pan, zoom, use minimap and move a small group of own workers on your side. Avoid combat,
garrisoning commanders, network interruption, or surrender until after both reports complete.
The real map has bases far apart, so not all 400 units are necessarily simultaneously visible on each canvas.
Record displayed/submitted unit counts; Stage14 separately tested all 400 visible anchors.
No artificial FPS target override is applied. The measurement is completed Canvas submissions, not GPU present timestamps.

## Pass criteria and evidence
Each client result must be PASS_CONTROLLED_TCP_CLIENT:
- 600 complete seconds, >= 30 mean render FPS.
- 200 living on-map units per player and one ground commander each throughout.
- All applied authoritative snapshots consecutive at +2 ticks; no stale gap >1s.
- Observed tick rate 19–21 Hz and complete snapshot rate 9.5–10.5 Hz.
- Window remains showing/unminimized, match and connection stay active.
After both results, use a fourth terminal or close the clients and stop the test server, then:
    powershell -NoProfile -ExecutionPolicy Bypass -File .\client\tools\Run-Stage16-TcpBenchmark.ps1 -Role Verify -RunId stage16-01

It checks both report modes, opposite slots, same room, sufficient overlap, load, FPS and rates, and matching server preparation log.
Expected: PASS_CONTROLLED_TCP_PAIR.
The two windows may finish a few seconds apart. Save evidence/stage16/stage16-01/{Server,Player1,Player2,pair-summary.json}.
Each player has hardware.txt, console.txt and live-*/{fps.csv,summary.json}.
If aborted/invalid/failed, preserve that run and use a new RunId for corrective tests. Do not claim a full pass based on smoke.
No hardware queries, client reports, or evidence are checked into the release by default (review before staging).

## Remaining final release validation
- Unmodified official economy live NFR-001 evidence, if required: Stage14 -Live with genuine trained 200 + 200.
- Production 2-room/4-client concurrency and command latency using TwoRoomProbe, local and Huawei ECS separately.
- At least 3 full real matches, final README / SRS / design / test report and submission package.
- Any cloud results must be measured on the actual cloud instance, not inferred from localhost.
