# Lords Of Kings — Student 1 Stage 07: smoother eight-phase sprite animation

Client-only overlay for the confirmed Stage06 build, not a replacement repository. Use the existing feature/frontend branch. The rules, movement speed, authoritative grid, game server, networking/room protocol, and balance configuration are untouched.

## Install (Windows)

Stop the running game clients and server before rebuilding. Make a commit/backup of the working Stage06 project first.

```powershell
cd D:\TwinFront
$stage = "D:\TwinFront-Stage07"
Expand-Archive -Path "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage07-Smooth-Animation.zip" -DestinationPath $stage -Force
robocopy "$stage\client" ".\client" /E
Copy-Item "$stage\README-STUDENT1-STAGE07.md" .
mvn clean install
```

After BUILD SUCCESS, start the same authoritative server:
```powershell
java -jar .\server\target\twinfront-server-1.0.0-SNAPSHOT.jar
```

Launch both clients from separate terminals with `mvn -pl client javafx:run`.

## Animation artwork and timing

All ten configured faction/unit combinations get one new 1024×1024 transparent PNG atlas. Each atlas is a 4×4 array of 256×256 cells:
- Rows 0–1: eight ordered locomotion frames.
- Rows 2–3: eight ordered tool or combat-action frames.
- All cells are independently cropped, scaled at a common per-unit scale, feet/wheels aligned with a fixed ground baseline, and lower-body anchor aligned where appropriate.

Frame selection is based on the animation phase, not the number of server messages or paint calls. Walk/trot/rolling cycles advance with real rendered travel distance (0.9 cycles per tile for foot units, 0.8 for cavalry, 1.4 for artillery). A short arrival-jitter interval can hold the last pose without pretending to move; confirmed idle states stop promptly. The work cycle repeats a complete eight-frame swing every 640 ms when adjacent to an eligible target, and confirmed attack cooldown resets initiate a 560 ms eight-frame action. Release, recoil, smoke, arrows and visual impact cues follow the appropriate phases. World positions, cooldowns, resource collection and damage remain server-authoritative. Existing death/destruction effects are retained.

Atlases are cached and loaded once before the match view; rendering uses a source rectangle in the cached texture, never decodes each pose during gameplay. One JavaFX AnimationTimer coalesces map repaint requests and draws toward 60 updates/sec, while actual artwork advances at the chosen movement/action cadence. This is a target, not a measured FPS guarantee. Existing Stage06 frames remain as a compatibility fallback.

## In-game acceptance

- Walk and stop each faction's foot units, horse archer, cannon and commander; check feet/ground anchor and animation while turning.
- Gather/build with both workers; watch tool cycle and completion.
- Confirm sword swings, archer bow drawing/release and cannon recoil/smoke during combat; compare both clients.
- Switch camera Q/E through all four directions, zoom/pan, box-select and operate groups.
- Test large armies and measure actual FPS on the Windows PC.
- Stage07 does not change pathfinding, wall-rotation logic, SRS game rules or true directional sprite delivery. The original neutral view and mirror fallback still apply; there are eight new drawn phases per clip, not a fully rigged 3D model or guaranteed perfect optical interpolation.

## Verification scope

The headless tests cover the eight-frame phase schedule, walking distance, repeated repaint behavior, turn continuity, short arrival-jitter hold, work loop and existing authoritative attack/gather/death behavior. Atlas tests independently decode the configured PNGs and verify dimensions, transparent margins, visible content, ground alignment and distinct pixel payloads. Previous map/resource/interaction/asset checks rerun.
Maven and native JavaFX are not installed in the generation environment. Run the actual build and two-window visual/interaction tests on Windows before committing.

Local verification result: 33/33 headless test methods passed, including all ten atlases and 160 distinct, transparent, aligned frames. Six changed Java sources also passed syntax parsing. Native JavaFX execution and Maven verification remain pending on the user's PC.
