# Shared public interface agreement (DRAFT for Students 2 and 3)

Status: **proposal written by Student 4 - nothing below is final until Student 2 and Student 3 confirm it.**
Goal: one definition of every public model in `shared`, so that the logic (Student 2), network (Student 3), UI (Student 1) and data layer (Student 4) never define incompatible copies.

## 1. What exists today in `shared` (owner: Student 4)
| Model | Status | Notes |
|---|---|---|
| `GameConfig` / `BalanceConfig` | exists as `GameConfig` | `BalanceConfig` is the SRS name; proposal: keep the class name `GameConfig`, mention `BalanceConfig V1.4` in Javadoc (or rename once, everywhere) |
| `MapConfig` / `MapData` | exists as `MapConfig` | same question: keep `MapConfig`. New in V1.4: `initialCommanders` |
| `UnitConfig`, `BuildingConfig` | exist | new field `UnitConfig.trainable` (false for Sultan/Emperor) |
| `Position` | exists | no `GridCell` class yet; proposal: use `Position` for cells (below) |
| `FactionType`, `UnitType`, `BuildingType`, `ResourceType` | exist | JSON names fixed (below) |
| `GameCommand`, `GameSnapshot`, `GameEvent`, `Outcome` | **do not exist yet** | to be agreed before anyone writes them |

## 2. Conventions to agree (proposal)
| Topic | Proposal | Source |
|---|---|---|
| Player ID | UUID string (lower case), identification only | SRS FR-003 |
| Player slot | `int` 1 or 2 (`ownerSlot`); enemy/friend decided by player/slot, **never by faction** | FR-045, FR-094 |
| Entity ID (units, buildings, resource nodes) | `long`, unique per match, assigned by the server, never reused | open: Student 2 to confirm |
| Room ID | 6-digit numeric **string**, first digit 1-9 | FR-006 |
| `requestId` | string, max 64 characters, unique per session | IR-02 |
| Coordinates | integer world cell `(x, y)`, `0..159`; origin top-left; buildings use top-left anchor + footprint `[x, x+w-1] x [y, y+h-1]`; the server only uses world coordinates | DR-05 |
| Mirror | point `(159-x, 159-y)`; building anchor `(160-x-w, 160-y-h)` | DR-05 |
| Time | logic in **ticks** (`long serverTick`, 20 per second); config durations in seconds (`*Seconds`) or milliseconds (`*Ms`), converted once in one helper | NFR-002 |
| Protocol version | `2` | IR-01 |
| JSON enum names | units/buildings/resources: camelCase (`horseArcher`, `siegeWorkshop`, `wood`); factions: `OTTOMAN`, `BYZANTINE` | existing `@JsonValue` |
| JSON field names | camelCase, identical to the Java field names | existing config classes |
| Unknown JSON properties | rejected by default (strict) | `ConfigLoader` |

## 3. Models still to define (field proposals)
- **GameCommand**: `type` (MOVE_UNIT, GATHER, BUILD, **RESUME_BUILD**, TRAIN, ATTACK, ENTER_KEEP, EXIT_KEEP, SURRENDER; P1 STOP; P2 SET_GATE), `requestId`, `playerId`, `roomId`, `payload`.
- **RESUME_BUILD payload** (confirmed rule): `workerId`, `buildingId`. Continues the player's **own unfinished** building; progress is kept; **no second charge**.
- **GameSnapshot**: `serverTick`, `remainingTicks`, per player `resources`, `population`, entity list (id, type, owner slot, position, hp, state, garrison flag), building progress; full logical snapshot every 2 ticks, may be split into parts.
- **GameEvent**: `eventId`, `serverTick`, `type`, `payload` (e.g. UNIT_DIED, BUILDING_COMPLETED, COMMANDER_GARRISONED, COMMANDER_AUTO_EXIT).
- **Outcome** (reason codes): `KEEP_DESTROYED`, `SURRENDER`, `DISCONNECT_TIMEOUT`, `DRAW_BOTH_KEEP`, `DRAW_BOTH_SURRENDER`, `DRAW_BOTH_TIMEOUT`, `DRAW_TIME_LIMIT`, and the new **`DRAW_MIXED_FORFEIT`** (one side surrenders and the other reaches the 30 s disconnect timeout in the same tick -> draw).
- **Error codes** (from SRS): `BAD_FRAME`, `BAD_REQUEST`, `VERSION_MISMATCH`, `ROOM_NOT_FOUND`, `ROOM_FULL`, `NOT_HOST`, `NOT_OWNER`, `INVALID_FACTION`, `INVALID_STATE`, `INVALID_POSITION`, `INVALID_GARRISON`, `INSUFFICIENT_RESOURCE`, `POPULATION_LIMIT`, `QUEUE_FULL`, `COMMANDER_NOT_TRAINABLE`, `NO_PATH`, `RATE_LIMIT`, `TOKEN_INVALID`.

## 4. Questions to answer (please reply in the team chat)
| # | Question | For |
|---|---|---|
| 1 | Entity ID type: `long` server-assigned, OK? | Student 2 |
| 2 | Keep `GameConfig`/`MapConfig` names, or rename to `BalanceConfig`/`MapData` once and for all? | Students 2, 3 |
| 3 | Is `Position` enough for grid cells, or do you want a separate `GridCell`? | Student 2 |
| 4 | Commander start cells: proposal slot 1 `(19,19)`, slot 2 `(140,140)` (free cells next to the Keep, mirrored). OK? Other option: put commanders in `initialUnits` with a faction-resolved type | Student 2 |
| 5 | Which module owns `GameCommand`/`GameSnapshot`/`GameEvent`/`Outcome`: `shared` (my proposal), written by Student 3 from the SRS tables, reviewed by Student 2? | Students 2, 3 |
| 6 | Tie-break order when a surrender and a timeout are in different ticks (see Test Report DF-2/DF-3) | Student 2 |
| 7 | Window modes in the client settings: `windowed`, `fullscreen`, `borderless` OK? | Student 1 |
