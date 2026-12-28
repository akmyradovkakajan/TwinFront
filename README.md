# TwinFront / Lords Of Kings

Two-player online 2D isometric RTS (Java 21, Maven, JavaFX, TCP client-server).
Baseline: **SRS V1.4** (`01-LordsOfKings-需求说明书`). Config version: **1.4**.

## Modules
| Module | Content |
|---|---|
| `shared` | enums, config/map models, `ConfigLoader` (load + validation), `game-config.json`, `maps/default.json` |
| `server` | authoritative game server, rooms, networking |
| `client` | JavaFX UI/rendering, local settings and Player ID (`com.twinfront.client.settings`) |

## Build and test
```
mvn clean install        # builds all modules and runs all JUnit tests
mvn test                 # tests only
```
Java 21 and Maven 3.9+ are required. Tests: `shared` (configuration and map validation) and `client` (local settings).

## Run
```
java -jar server/target/twinfront-server-1.0.0-SNAPSHOT.jar
mvn -pl shared dependency:copy-dependencies -DoutputDirectory=target/dependency
java -cp "shared/target/classes;shared/target/dependency/*" com.twinfront.shared.SharedMain   # shared smoke test
mvn -pl client javafx:run        # after the JavaFX UI is merged
```

## V1.4 rules implemented in the data/config layer
- Map: fixed **160x160**, tile 64x32, 180-degree symmetric, hand-made resource nodes (no fixed node count).
- Population: **200** per player, **1** per unit; training queue: **5** per building.
- Match: **30 minutes = 36,000 ticks** (20 Hz logic, 10 Hz snapshots); reconnect window 30 s.
- Room ID: 6 numeric digits, first digit non-zero; same-faction matches are allowed.
- Room READY: 2 players, both chose a legal faction (same or different), both pressed Ready.
- Commander (Sultan/Emperor): created **free at match start**, one per player, **never trained or revived**; Keep trains only Worker; garrison and auto-exit when an enemy is within 6 cells of the Keep.
- Starting resources: Wood 300, Stone 200, Food 300, Gold 200, Iron 200.

## Configuration files
- `shared/src/main/resources/config/game-config.json` - balance table (SRS V1.4 section 7.3)
- `shared/src/main/resources/maps/default.json` - map version 2.1
- `shared/src/main/resources/maps/default.sha256` - SHA-256 of the canonical map JSON (see below)

### What `ConfigLoader` rejects
Wrong version, time, rates, population or queue limits; unknown unit/building/resource types; missing fields or costs;
negative numbers; wrong faction/training-building mapping; any building that trains a commander; commanders with a
training building, time or cost; maps with missing resource types, overlapping or non-mirrored resource nodes,
wrong initial Worker/Keep/Commander count, slots or footprints, wrong terrain flags, broken 180-degree symmetry or
no walkable path between the players. `ConfigLoader.verifyMapDigest("maps/default.json", "maps/default.sha256")` checks the map version file.

### Map digest
The digest is the SHA-256 of the **canonical JSON** (sorted keys, no whitespace), so line endings, indentation and BOM do
not change it. After editing `default.json`, recompute it with `ConfigLoader.mapContentSha256(...)`, write the hex string to
`default.sha256` and bump `version` in the map.

## Local client settings (Student 4)
`com.twinfront.client.settings`:
- `SettingsRepository` - interface for the UI: `load()`, `save(settings)`, `reset()`.
- `LocalSettingsStore` - JSON file `%USERPROFILE%\.twinfront\settings.json`; fields: `playerId` (UUID), `displayName`,
  `serverHost`, `serverPort`, `masterVolume` (0-100), `soundEnabled`, `windowMode` (`windowed`/`fullscreen`/`borderless`).
- `SessionTokenHolder` - reconnect token, **memory only**, never written to the settings file.

## Public shared interfaces
`FactionType`, `UnitType`, `BuildingType`, `ResourceType` (enums, JSON names unchanged); `UnitConfig`, `BuildingConfig`,
`GameConfig`, `MapConfig`, `Position`, `ConfigLoader`. Changes in V1.4: `UnitConfig.trainable`, `MapConfig.initialCommanders`.
See `docs/07_Shared_Interface_Agreement.md` for the items still to be confirmed with Students 2 and 3.

## Coordinate rule
- World cells `(x, y)` in `[0, 159]`; building `x, y` is the top-left cell of its footprint, occupying `[x, x+w-1] x [y, y+h-1]`.
- 180-degree mirror: point `(159-x, 159-y)`; building anchor `(160-x-w, 160-y-h)`.
- Keeps: slot 1 at (16,16), slot 2 at (141,141), both 3x3. Workers: slot 1 (19,16),(16,19); slot 2 (140,143),(143,140).
- Commanders (proposal, to confirm with Student 2): slot 1 (19,19), slot 2 (140,140).

## Delivery package
Exclude `.git`, `target/`, IDE folders and caches (`.idea`, `.vscode`, `.settings`, `*.iml`).
