# Lords Of Kings — Student 1 / Stage11D
**2026-12-29 · Frontend animation quality pass · Stage11C integrated baseline**

## Scope
This is a client-only incremental update. It retains every existing resource file, all eight directions for units, all four building views, the high-resolution original idle sprites, the 80 directional unit animation atlases and their authored eight-frame cycles. No image is downsampled, replaced, or mirrored to manufacture a missing angle. The map, unit speeds, attack cooldowns, game rules, Shared model, protocol and server implementation are unchanged.

## Improvements
- Render animation by elapsed monotonic time and interpolated movement distance, not repaint count. Existing real eight-way facing and SnapshotMotion path interpolation are retained. A short 85 ms visual transition cross-blends clip/direction changes; the last 30% of each authored frame blends with the next while keeping earlier frames crisp. Walk/work wrap naturally; attack never wraps to a second attack. Idle breathing, restrained walking/horse bob and worker body motion are cosmetic, and ground footprints stay fixed.
- Preserve confirmed server attack cadence. A visual attack pulse and its trajectory arise from an authoritative attack cooldown reset, not from repeated clicks or an invented client combat loop. Arrow and cannon projectile flight follows a continuous parabola; firing flash, smoke, sparks and impact effects are camera-aware. Cannon carriage/crew use their existing art, with grounded recoil and timed recovery. Confirmed flight/impact effects can finish even if the shooter is removed. Hit flashes respond to server HP decreases.
- Building wear tint below 75% HP, smoke at 50% or less, and additional flame/smoke at 25% or less for occupied buildings (stone walls do not burn). An incomplete building is not treated as damaged. These thresholds are presentation-only; they do not modify HP or fire/damage rules. No real damaged-building facade or physically simulated debris assets are supplied.
- Explicit UNIT_DIED or BUILDING_DESTROYED events plus snapshot removal trigger a grounded collapse using the last available authored sprite and a timed dust/debris fade. Event-before-snapshot waits for removal. No death effect for a garrisoned commander, no selectable corpse, no fabricated death. Death/collapse are procedural, not newly drawn frame-by-frame death atlases.
- JavaFX render pulse coalesces network and input updates. Target ~60 fps when actively animating and ~30 fps for idle ambient effects; actual FPS depends on hardware. Effects are bounded, offscreen drawing culled, and original textures/atlas cache reused. Full 400-unit, 10-minute benchmark remains to be performed on an actual JavaFX desktop.

## Install on Windows
Commit and push working Stage11C before applying this patch. Close all Java game/server windows before Maven clean.
```powershell
cd D:\TwinFront
git switch feature/frontend
git status
Expand-Archive -LiteralPath "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage11D-Advanced-Combat-Animation.zip" -DestinationPath "D:\TwinFront-Stage11D" -Force
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Stage11D\Install-Stage11D.ps1" -ProjectRoot "D:\TwinFront"
mvn clean install
```
The installer verifies the CRLF-normalized SHA-256 of every replaced source and the package contents, backs up old files, and stops before copying when any source differs from the expected baseline. It is safe to re-run after successful installation. If it reports conflicts, do not overwrite the divergent files; send the output for review. No backend files or resources are installed.

## Windows two-client visual acceptance
Use the existing integrated server and two JavaFX clients. Run on both factions and at different zoom levels.
1. Select worker, swordsman, commanders and trained archers/cavalry/cannons. Observe idle, all eight move headings, curved/diagonal route turns, starting/stopping and switching directions. Q/E camera: the correct existing authored views and selection markers must remain aligned.
2. Workers walk to wood/stone/food/iron/gold and work adjacent to targets; construction remains correct. Verify visually that the work animation is not played at a distance or when stopped. Resource amounts and build progress remain server-authoritative.
3. Move soldiers into combat. Verify melee attack cadence and facing, archer aiming/release/flying arrows and cannon crew/recoil/flash/smoke/projectile/impact. No repeated fast attacks just from repeated clicks, no arrows before a confirmed attack, no extra hits from effects.
4. Damage buildings and observe tint, smoke and fire thresholds; walls should not show flames. Destroy one building and one unit. Confirm a temporary non-selectable collapse followed by disappearance. Garrison/exit keep and reconnect must not leave stale death/attack effects. Visual behavior requires server attack/death events; if these are not supported by the current server, report the actual limitation.
5. Run larger groups, zoom and pan, and compare responsiveness with Stage11C. Inspect the transitions for noticeable double silhouettes/poor muzzle alignment. If visible, capture a short recording for refinement.
6. Retest menu/settings/audio, result screen, safe close, reconnect, building rotation, group movement and loading. Existing DEVELOPMENT asset manifest remains unchanged; do not relabel it OFFICIAL.

Only after the Windows build and manual smoke tests are successful:
```powershell
git status --short
git add client/src/main/java/com/twinfront/frontend/rendering/
git add client/src/main/java/com/twinfront/frontend/ui/LiveGameScreen.java
git add client/src/test/java/com/twinfront/frontend/rendering/Stage11DAnimationQualityTest.java
git add client/src/test/java/com/twinfront/frontend/rendering/Stage11DCombatTimelineTest.java
git add client/docs/stage11d-tests.txt README-STUDENT1-STAGE11D.md
git diff --cached --stat
git commit -m "feat(frontend): refine directional animation and combat effects"
git push origin feature/frontend
git status
```

## Verification
See client/docs/stage11d-tests.txt. The pure presentation classes and JUnit regressions were compiled/tested with Java 21; JavaFX sources were parsed but this workspace does not have the JavaFX native runtime. Windows full Maven and actual two-player visual acceptance are still required. Actual game logic coverage is limited to the available integrated server version, not later Student 2/3 changes.
