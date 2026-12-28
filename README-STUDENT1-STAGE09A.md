# Lords Of Kings — Student 1 / Stage09A
2026-12-28 | Frontend only | SRS V1.4 + approved eight-direction movement decision.

## Changes
- Render directly along an authoritative diagonal neighbor edge; length sqrt(2), configured movement speed unchanged. No pathfinding, game rule or authority changes. Larger corrections still snap instead of inventing a path. Draw facing stays compatible with the four cardinal Facing values (diagonal ties prioritize X). Camera remains four-way.
- Walk frames progress according to Euclidean rendered travel distance. Stationary in-range attackers visually face the target even during cooldown; building aiming uses the nearest occupied cell. Attack effects still require an authoritative cooldown reset; a moved target does not redirect an already-fired projectile.
- FR-056: reject duplicate non-snapshot events at the room boundary, before any callback, loading ACK, or screen transition. SnapshotAssembler retains responsibility for fragment/tick deduplication.
- FR-058: wait five seconds, then automatically retry the original envelope with its original requestId and unchanged payload. At most two retries; after that, report unknown outcome instead of inventing success or generating a new command. A matching response is handled only once. Do not manually repeat an uncertain economic command without checking the server state.
- Lobby handshake remains open during retries; actual connection failure still closes it.
- No assets, server files, shared files, balance or protocol fields are replaced.

## Install
1. Save/commit other work and switch to feature/frontend. Do not force the installation if the preflight reports a conflict.
2. Extract the ZIP into a separate folder, not into the repository.
3. Run PowerShell:
   powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Stage09A\Install-Stage09A.ps1" -ProjectRoot "D:\TwinFront"
4. Run from the project root: mvn clean install
5. Launch existing local server and two JavaFX clients; retest.
6. Stage only the modified/new client files plus this README, review git diff --cached --stat, commit and push feature/frontend.

## Verification
See client/docs/stage09a-tests.txt. Tests use the real shared library and JSON/TCP framing.
The current environment has JDK 21 compiler and JUnit API dependencies, but not Maven or JavaFX; therefore full Maven/JavaFX build and GUI appearance are pending local verification. The full eight-direction movement acceptance also needs Student 2's new server-side pathfinding, which is not included.

## Still pending
FR-059 / FR-060 opponent disconnect notification and reconnect UI/session handoff (Student 3 must agree/implement opponent connectivity notification). FR-080 official asset manifest (coordinate server version); FR-004 Settings; FR-013/067 closing/surrender; FR-092 commander garrison UI when backend is ready; FR-089 remaining directional views/animation quality; NFR-001 actual 400-unit 10-minute FPS run. No claim these have been implemented or passed in this patch.
