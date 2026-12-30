# Wall/Gate alignment and automatic combat — 2026-12-30

This is an incremental update to the integrated develop baseline **after**
LordsOfKings-WallGate-Fix-2026-12-30.zip. Apply the previous wall/gate
patch first if it is not present.

## Client
- Original approved Ottoman and Byzantine textures are normalized at runtime
  to a matching one-cell isometric baseline, in all four camera angles.
- Adjacent walls of the same owner/faction connect at elbows and junctions.
  A gate connects along its construction axis; rotate it with R before placing.
- The authoritative gateOpen flag creates a transparent doorway through
  the existing arch. Closing restores the original door. The floating OPEN
  label is removed, and unselected walls no longer show overlapping ground markers.
- No certified resource file, map, balance configuration or asset manifest is edited.

## Server
- On-map armed idle units automatically acquire a hostile armed on-map unit
  within max(4, attack range) cells, using deterministic nearest-ID tie breaking.
- If necessary they approach through the eight-direction pathfinder with a
  bounded pursuit radius. Impassable tiles and diagonal corner restrictions remain.
- Idle armed units surviving actual damage retaliate against the source,
  including a tower. Damage, attack cooldown, facing, simultaneous damage,
  ownership, and existing victory/garrison rules are unchanged.
- Explicit MOVE, ATTACK and other active orders take priority. STOP is a hold
  order: it disables automatic engagement until another successful order.
- Workers remain passive and are not proactively acquired by idle army units;
  explicit attacks and original tower behavior remain available.
- Existing protocol and snapshot fields are used. There is no wire-schema change.

The auto-combat rule is a new gameplay policy: confirm it with all four students
and record it in the next SRS/SDD revision. The setup of the pre-existing
simultaneous Keep-destruction test now holds each attacker with STOP until its
explicit ATTACK; the original outcome assertions are unchanged.

## Verification
See the package's TEST-RESULTS.txt and fortification-layout-preview.png.
The layout image is a diagnostic generated using the actual source textures
and new runtime transforms, not a screenshot from a running JavaFX game.
A full Maven/JavaFX build, official-package check, and interactive multiplayer
smoke test are required on Windows after applying this update.
