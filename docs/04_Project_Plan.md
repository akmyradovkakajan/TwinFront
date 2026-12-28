# TwinFront (Lords Of Kings) - Project Plan, V1.4 baseline

## 1. Team and responsibilities (SRS V1.4, section 8.2)
| Student | Role | Modules | Documents |
|---|---|---|---|
| Student 1 | Frontend and rendering | JavaFX UI, isometric rendering, input, faction assets, population/time HUD, garrison feedback | HLD UI, DD UI/Rendering |
| Student 2 | Game logic and world | units, combat, buildings, resources, balance, commander garrison and auto-exit | HLD Logic, DD Unit/Building/Resource |
| Student 3 | Networking | rooms, faction selection, sync, disconnect/reconnect, Huawei Cloud ECS 2-room deployment | HLD Network, DD Protocol |
| Student 4 | Data, tests and integration | local config and Player ID, V1.4 data config and map validation, data lifecycle, persistence boundary, tests, integration | Project Plan, Test Report |

## 2. Student 4 schedule (current phase)
| Dates (Dec 2026) | Task | Deliverable |
|---|---|---|
| now | V1.4 `game-config.json`, commander configuration, shared interface agreement | config, `docs/07_Shared_Interface_Agreement.md` |
| 24-25 | Local JSON settings and Player ID | `com.twinfront.client.settings` + tests |
| 24-26 | Config and map legality validation | `ConfigLoader`, JUnit positive and negative tests |
| 25-27 | Data lifecycle and exception handling | lifecycle notes, error-path tests |
| 25-28 | Unit tests | JUnit suites per module |
| 28-30 | System integration and regression | merged build, regression log |
| 29-30 | Performance and stability tests | 3 consecutive matches, 2 rooms / 4 players on ECS |
| 28-30 | Final software test report | `docs/05_Test_Report.md` with real results |

## 3. Milestones
| Milestone | Owner | Deliverable |
|---|---|---|
| M1 - Maven skeleton | Student 4 | parent pom + shared/server/client, build passing |
| M2 - V1.4 data baseline | Student 4 (+ Student 2) | game-config 1.4, map 2.1 with digest, validation tests |
| M3 - Local config | Student 4 (+ Student 1) | settings store, Player ID, tests |
| M4 - Game logic core | Student 2 | movement, combat, resources, victory, commander rules |
| M5 - UI rendering | Student 1 | JavaFX window, isometric map, menus |
| M6 - Networking | Student 3 | rooms, sync, reconnect, ECS deployment |
| M7 - Integration | Student 4 | client + server + logic merged |
| M8 - Test and stability | Student 4 | Test Report, 3-match evidence, 2-room/4-player run |

## 4. Integration plan
1. Shared models and `ConfigLoader` are frozen first (Students 2/3 build on them).
2. Game logic + UI, then networking + logic, then final integration and smoke test (Student 4).
3. Every merge runs `mvn clean install`; failures are fixed before the next merge.

## 5. Risks
| Risk | Impact | Mitigation |
|---|---|---|
| Different public model definitions in Shared | High | single agreement document, one owner per model, review before merge |
| Balance or rule drift from SRS V1.4 | High | `BalanceBaselineV14Test` checks every SRS 7.3 number; changes only via SRS 8.5 change control |
| Network latency / desync | High | authoritative server, snapshots, timestamps |
| Encoding and line-ending differences | Low | UTF-8; map digest computed on canonical JSON |
| Merge conflicts | Medium | feature branches and pull requests (`feature/persistence` for this work) |

## 6. Submission checklist
- [ ] `mvn clean install` passes (attach the real build log)
- [ ] HLD, DD, Project Plan, Test Report complete and free of V1.2 content
- [ ] Source package without `.git`, `target/`, IDE caches
- [ ] Meeting photos and course package naming per course requirements
- [ ] Upload to the course platform
