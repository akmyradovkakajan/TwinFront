# Lords Of Kings — Student 1 Stage 06: gameplay sprite animation

Overlay for the successful Stage05 build, on the existing feature/frontend branch.
Only client rendering, its snapshot projection, tests and art change. The shared models, official SRS V1.4 map/balance, server, pathfinding and network protocol remain unchanged.

## Windows installation

Close both game windows and stop the old server (Ctrl+C). Use the Git-connected project root, not a second independent copy. Back up or commit Stage05 before installing.

```powershell
cd D:\TwinFront
$stage = "D:\TwinFront-Stage06"
Expand-Archive -Path "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage06-Animation.zip" -DestinationPath $stage -Force
robocopy "$stage\client" ".\client" /E
Copy-Item "$stage\README-STUDENT1-STAGE06.md" .
mvn clean install
```

After BUILD SUCCESS, run server in one terminal:
```powershell
java -jar .\server\target\twinfront-server-1.0.0-SNAPSHOT.jar
```
Start two clients in other terminals: `mvn -pl client javafx:run` (use the guest temporary second-window test identity).
The archive does not contain target, IDE caches, or a new branch.

## Included frames and state integration

40 new transparent PNG frames: four per unit/faction, existing neutral pose retained.
- Ottoman: worker, swordsman, horseArcher, artillery, sultan.
- Byzantine: worker, swordsman, archer, artillery, emperor.
- Two walk poses, two tool/attack poses, all bottom-aligned on a 512x512 canvas. Original generated artwork, cut from newly generated sprite atlases.
- Actual interpolated motion drives walk/trot and wheeled movement. Facing follows the displayed segment.
- An adjacent gathering or building worker uses tool poses; worker visuals are non-combat and no tool animation before arrival.
- Attack animation follows a reset of the existing authoritative attack cooldown in snapshots, with an arrow or cannonball display effect for ranged units. Cannon recoil, muzzle flash/smoke, non-graphic hit sparks and destruction/fall/fade effects.
- Explicit UNIT_DIED / BUILDING_DESTROYED events produce short render-only ghosts after removal; disappearance alone never counts as death. Ghosts cannot be selected and do not occupy or block game cells.
- Client-only projectile flight is delayed display, not projectile simulation; server HP is already authoritative.
- Work pose and attack phase advance with the render clock, while game simulation and cooldown values are unchanged.
- Actual construction progress, HP, group selection and ownership remain intact. Existing building art and terrain are unchanged.

## Known visual scope and limitations

This is basic sprite animation, not a skeleton-rigged model or 8/12-frame professional walk cycle. Each active clip uses two distinct poses, with continuous existing position interpolation and visual bob/recoil. Idle uses original neutral art. Left/right mirroring remains a fallback, not four genuinely different viewing angles. Proper authored front/back art and directional animation suffixes `_walk_0_90.png` etc. can replace the fallback later; asset lookup already supports explicit direction. Workers use faction-specific tool poses for all resource/build types. Tower attacks do not have unit cooldown fields and thus are not given invented projectile animations. A server cooldown reset is a sampled cue, not a protocol-level ATTACK_FIRED event; a lost/skipped snapshot can miss an attack effect. Buildings still use existing progress visuals, plus destruction effect. Further polish (full animation rig, more frames, resource-specific tools, building/gate/flag animation, minimap/HUD) remains separate.
Pathfinding, movement speed, server combat/gathering, map rules and gameplay cannot be changed by this overlay.

## Tests

Headless Java 21 checks: 27/27 methods passed (8 new state tests, 1 new asset inventory test, 18 previous checks). Asset test decoded all 40 frames, verified alpha, sizes, anchored non-clipped bounds and unique PNG bytes. Five changed Java sources parsed correctly.
The local generation environment has no Maven or JavaFX runtime; full Maven compilation and Windows GUI/network animation performance must be validated on the user's PC, not claimed as already passed.

## Acceptance on Windows

1. Create a two-player match, each faction in use. Train every permitted unit and move the units. Check independently in both client windows.
2. Right-click a reachable destination. Verify motion and left/right turning, stop and idle; camera Q/E and zoom not broken.
3. Send workers to wood, food, stone and other resources, and construction. Work starts when adjacent and stops on completion/idle.
4. Attack with swordsmen, archers, commanders and artillery; check action poses, ranged display effects, HP, hit effects. On unit death or building destruction verify brief non-selectable effect followed by disappearance on both clients.
5. Verify same-faction ownership colors. Stress test with many units (up to the permitted 200/player) and record frame-rate only after measuring on real hardware.
6. If correct, commit the overlay to feature/frontend and push, after reviewing git status. Do not commit target or IDE caches.
