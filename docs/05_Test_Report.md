# TwinFront (Lords Of Kings) - Software Test Report, V1.4 baseline

> Status: test design and automated test inventory are complete. The result columns marked `TBD` must be filled with
> **real** output (`mvn clean install` log, screenshots, recordings). Nothing in this report is a claimed pass until a result is entered.

## 1. Test plan
### 1.1 Scope
- Unit tests: configuration and map validation (`shared`), local settings and Player ID (`client`), game logic (Student 2).
- Integration tests: server + client + shared on one machine, then on Huawei Cloud ECS.
- Network tests: room flow, sync, disconnect/reconnect, rate limit (Student 3 with Student 4).
- Stability and performance: 3 consecutive matches (AC-14); 2 rooms / 4 players on ECS; single room with 400 units peak (AC-13).

### 1.2 Test levels and owners
| Level | Owner | When |
|---|---|---|
| Unit (shared, client) | Student 4 | Dec 24-28 |
| Unit (game logic) | Student 2 | during implementation |
| Integration (local) | Student 4 | Dec 28-30 |
| Network (2 machines / ECS) | Student 3 + Student 4 | Dec 28-30 |
| Performance and stability | Student 4 | Dec 29-30 |

### 1.3 Entry and exit criteria
- Entry: `mvn clean install` passes; server jar starts.
- Exit: all automated tests pass; all manual cases in section 3 have a recorded result; no open blocker bug; 3-match stability passes.

## 2. Automated tests (JUnit 5)
| Class | Module | Tests | What it checks |
|---|---|---|---|
| `BalanceBaselineV14Test` | shared | 5 | every number of SRS V1.4 section 7.3: global settings, units, buildings, training sources, no candidate (provisional) values left |
| `ConfigNegativeTest` | shared | 68 | illegal configs are rejected: version, 30-min/36,000-tick time, 20 Hz / 10 Hz, 200 population, 5-slot queue, 1 population per unit, illegal unit/building/resource types, missing fields, negative values, wrong faction-to-building mapping, commanders trainable / with cost or time, any building training a commander, duplicate IDs, broken JSON |
| `MapValidationTest` | shared | 57 | five resource types present, stock > 0, no overlap, mirrored nodes (type and stock), initial Worker/Keep/Commander count, slots, footprints and overlaps, spawn points, terrain types and walkable/buildable flags, full 180-degree symmetry, walkable path between players, reachable resources and Keeps |
| `MapDigestTest` | shared | 9 | map version 2.1, SHA-256 of canonical JSON (stable across line endings/BOM/key order, changes with content), tampered digest rejected |
| `ConfigValidationTest` | shared | 2 | shipped config and map load; invalid cost rejected |
| `MapSymmetryTest` | shared | 5 | Keep symmetry with footprint, no resource overlap, terrain symmetry, Workers outside Keep, faction/unit mapping |
| `ValidationExtraTest` | shared | 4 | invalid resource type, out-of-bounds footprint, invalid faction training mapping, duplicate IDs |
| `EnumJsonTest` | shared | 4 | JSON names of the four public enums |
| `LocalSettingsStoreTest` | client | 26 | first-launch UUID, restart persistence, deleted file regenerated, reset, missing/corrupt/empty/non-object JSON, illegal and wrong-typed values, token never written, only 7 settings stored |
| **Total** | | **180** | |

Removed old requirement: "at least 20 resource nodes" (SRS V1.4 FR-022: the node count is chosen by the map maker).

### 2.1 Build result (fill from the real log)
| Command | Date | Result | Tests run / failed / skipped | Log |
|---|---|---|---|---|
| `mvn clean install` | 2026-12-24 | BUILD SUCCESS (18.2 s) | 180 run / 0 failures / 0 errors / 0 skipped (shared 154, client 26) | `evidence/build-log.txt` |

Environment: Windows 11, Java 21.0.12.1, Maven 3.10.0. Smoke test `SharedMain`: Validation OK, map version 2.1, digest verified.

## 3. Manual / integration test cases (V1.4)
| ID | Case | Expected | SRS / AC | Result |
|---|---|---|---|---|
| TC-004 | Create room | server returns a unique 6-digit numeric Room ID, first digit non-zero; room state WAITING | FR-006, AC-02 | TBD |
| TC-005 | Join room (valid ID) | second player enters; room stays WAITING until both chose a legal faction and are Ready | FR-007, FR-009, AC-03 | TBD |
| TC-005a | Ready with same faction | both pick the same faction and Ready -> room READY | FR-010, AC-04 | TBD |
| TC-005b | Ready with different factions | room READY | FR-010, AC-04 | TBD |
| TC-005c | Change faction / cancel Ready | room returns to WAITING | FR-009 | TBD |
| TC-006 | Join with invalid ID | ROOM_NOT_FOUND; letters, wrong length and leading 0 rejected; third player gets ROOM_FULL | FR-007, FR-008, AC-03 | TBD |
| TC-007 | Start game | only Host can start in READY; both clients load the same 160x160 map, config 1.4, map version 2.1 | FR-011, AC-05, AC-19 | TBD |
| TC-008 | Unit move sync | other client shows the move; server state authoritative | FR-043, AC-08 | TBD |
| TC-009 | Player disconnect | server detects after 15 s, notifies opponent, match continues | FR-059, AC-12 | TBD |
| TC-010 | Room cleanup | room removed 60 s after the end or when both leave | AC-21 | TBD |
| TC-028 | End-to-end match | victory/defeat shown on both clients on the 160x160 map, 30-minute limit | AC-10, AC-18 | TBD |
| TC-029 | Latency | 100 actions, timestamps recorded, within NFR limits | NFR-003, AC-13 | TBD |
| TC-030 | Reconnect | valid token restores at 29 s with full snapshot; wrong or rotated token rejected | FR-060, AC-12 | TBD |
| TC-031 | 3-match stability | three consecutive matches without crash or desync | AC-14 | TBD |
| TC-032 | Commander start and uniqueness | each player starts with exactly 1 commander (also when both choose the same faction); every training request for a commander is rejected with no charge or reservation | FR-092, AC-17 | TBD |
| TC-033 | Commander garrison and auto-exit | garrisoned commander invisible and passive, population unchanged; enemy within 6 cells of the Keep triggers exit, 7 cells does not; blocked exit retries; death cannot be retrained | FR-092 | TBD |
| TC-034 | Population and queue | 199+1 reserved accepted, extra rejected; 6th queue item rejected; stock never negative | AC-17 | TBD |
| TC-035 | Config consistency | client and server load identical config 1.4 and map 2.1 digest; mismatch refuses the match | AC-19 | TBD |
| TC-036 | 2 rooms / 4 players on ECS | rooms isolated; Tick 20 Hz, snapshot 10 Hz; single room 400-unit peak | AC-13, AC-21 | TBD |
| TC-037 | Local settings | first start creates Player ID; restart keeps ID and settings; deleted file regenerates; corrupted file recovers | FR-003, FR-004 | TBD |

### 3.1 New team rules (confirmed by the team leader)
**RESUME_BUILD** - a player continues building an unfinished building of their own. The command carries the Worker ID and the Building ID; progress is kept and nothing is charged again.
| ID | Case | Expected |
|---|---|---|
| RB-1 | valid resume with own Worker and own unfinished building | Worker goes to the building, progress continues from the saved value, resources unchanged |
| RB-2 | resume twice / repeated requestId | executed once, no second charge |
| RB-3 | building belongs to the opponent | rejected (NOT_OWNER), state unchanged |
| RB-4 | building already completed | rejected (INVALID_STATE) |
| RB-5 | unknown Building ID or Worker ID, or Worker belongs to the opponent | rejected (BAD_REQUEST / NOT_OWNER) |
| RB-6 | Worker cannot reach the building | NO_PATH, progress unchanged |
| RB-7 | progress after resume | final build time equals remaining time, not the full build time |

**DRAW_MIXED_FORFEIT** - one player surrenders and the other reaches the 30 s disconnect timeout in the same Tick: the match is a draw.
| ID | Case | Expected |
|---|---|---|
| DF-1 | surrender and 30 s timeout in the same Tick | outcome DRAW_MIXED_FORFEIT, exactly one GAME_OVER |
| DF-2 | surrender one Tick before the timeout | surrendering player loses |
| DF-3 | timeout one Tick before the surrender | disconnected player loses |
| DF-4 | both surrender in the same Tick / both time out in the same Tick | DRAW_BOTH_SURRENDER / DRAW_BOTH_TIMEOUT (existing rules) |
| DF-5 | result consistency | both clients show the same outcome and reason |
(DF-2/DF-3 follow FR-061 and AC-12; confirm the exact tie-break order with Student 2.)

## 4. Network environment record
| Run | Network A | Network B | Server host | Baseline ping (ms) | Avg action latency (ms) | Notes |
|---|---|---|---|---|---|---|
| 1 | TBD | TBD | Huawei Cloud ECS | TBD | TBD | |

## 5. Bug list
| ID | Title | Severity | Steps | Assignee | Status |
|---|---|---|---|---|---|
| - | none recorded yet | | | | |

## 6. Evidence
- `evidence/build-log.txt` - real `mvn clean install` output
- `evidence/stability-3matches/` - logs and video for TC-031
- `evidence/network-runs/` - latency tables and screenshots

## 7. Sign-off
- Tested by: Student 4
- Reviewed by: Student 3 (network), Student 2 (logic), Student 1 (UI)
- Date: TBD
