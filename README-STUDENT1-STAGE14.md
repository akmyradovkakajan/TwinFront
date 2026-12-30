# Student 1 Stage14 — FR-084 context hints and final renderer re-test

Baseline: integrated develop 6b43c7a (2026-12-30). Frontend-only patch.
No changes to server, shared, official assets, balance, map, protocol, or available building/unit types.

## FR-084
- Hover each of the five HUD resources: current own inventory.
- Hover resource nodes: type, remaining node amount, current own inventory (separate values).
- Hover battlefield units and buildings: live authoritative HP, official cost and time (when applicable), population cost for units. Initial commanders are explicitly non-trainable.
- Hover construction/training dropdown rows, selected option or action buttons: verified balance cost, stock/required, HP, time, footprint/building count limit, active+reserved population and queue capacity.
- Inline construction/training hints list exact shortages, such as Missing: Wood 15 · Stone 6; queue and population blocking remain visible.
- Data comes from the current LiveSnapshot and the same official balance config used by InteractionRules. The server retains command authority. Existing placement validation and command payloads are unchanged.
- Battlefield tooltip is delayed and throttled; it hides during placement, dragging, disconnection or loss of focus. No camera/selection commands are issued by the hint.

## Manual acceptance (requires Windows / JavaFX)
1. Create an official local multiplayer game. Check all five top HUD values and each tooltip.
2. Hover a resource node, gather, and confirm remaining and own stock update correctly.
3. Select a worker. Hover the construction dropdown rows and the Place building action; compare stats with shared official balance.
4. Spend enough wood/stone to make a wall or another building unaffordable. The UI must show each missing amount (not merely "Insufficient resources"). Invalid placement cannot send a BUILD command.
5. Select Keep / barracks / stable / siege workshop as appropriate to the faction. Hover each available train option and Train; check HP, seconds, cost, active+reserved population, population cost, and queue.
6. Test depleted food, full queue, unfinished production building, and full population. The button remains disabled for illegal training; when resources are insufficient, the exact missing resources are visible.
7. Hover an injured unit/building and verify HP updates; hover a commander and verify non-trainable status.
8. Rotate camera, zoom, group-select, build, train, fight, use minimap. Tooltip must not block clicks or change game state; battlefield hover hides on drag/placement or loss of focus. Reconnect and confirm the new values.
9. Repeat with both factions and the same-faction identity case.

## Performance evidence
With all clients and servers closed, run mvn clean install and python client/tools/check_official_package.py.
Then execute from the root:
    powershell -NoProfile -ExecutionPolicy Bypass -File .\client\tools\Run-Stage14-Benchmark.ps1 -ProjectRoot "D:\TwinFront" -Smoke

Smoke is 10 s warm-up + 15 s sample, only checks that the fixture starts, the minimap is present, and all 400 unit anchors remain visible. A smoke run never proves NFR-001.
Close it when SMOKE_ONLY is displayed. Run again without -Smoke:
    powershell -NoProfile -ExecutionPolicy Bypass -File .\client\tools\Run-Stage14-Benchmark.ps1 -ProjectRoot "D:\TwinFront"

Keep the window visible, preferably maximized, and unminimized through 10 s warm-up + 600 s measurement. Do not close until final result. Exactly 200 living on-map units per side, one commander each; 160x160 map; real production renderer plus production minimap; automatic four-view rotation. PASS_RENDER_FIXTURE requires full interval, maintained fixture load and mean >=30 render submissions per second.
Evidence is written to evidence/stage14/fixture-*/{summary.json,fps.csv,hardware.txt,client-console.txt}.
The measurement is CPU/JavaFX Canvas render submission rate, not GPU presentation timestamps. The fixture is synthetic and does not run TCP or real match logic; do not claim PASS_LIVE_CLIENT or cloud acceptance from it.

For separate end-to-end live NFR-001 evidence run the same script with -Live, use an official match and wait until exactly 200 living on-map units per side, with both commanders on the map and at least 10 minutes left. F3 displays counters; F8 starts/stops recording. Keep all required units alive and on the map and maintain connection for the complete 600 s. No test-only unit injection, population override or gameplay cheat is introduced here. PASS_LIVE_CLIENT is separate evidence (normal UI including minimap and context hints; visible unit count also recorded).
Retain successful logs and hardware details, and report aborted/invalid attempts as such.
