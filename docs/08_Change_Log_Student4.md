# Student 4 - change log for the review (SRS V1.4 baseline)

| Review item | What was done | Where |
|---|---|---|
| 1. V1.4 data configuration | `version` 1.4; `victory.maxMatchMinutes` 30 (36,000 ticks); HorseArcher Wood 30/Food 65/Gold 20, 10 s; Artillery Wood 100/Iron 60/Gold 40, 18 s; Stable, SiegeWorkshop, Mosque/Church, Blacksmith, Marketplace, ResidentialHouse costs; every other unit/building number compared with SRS 7.3 (unchanged); candidate (`provisional`) flags cleared | `game-config.json`, `BalanceBaselineV14Test` |
| 2. Commanders | Sultan/Emperor: free at start, `trainable=false`, no training building, time or cost; Keep trains only Worker; no building may train a commander; old Keep-training logic and tests removed; garrison and 6-cell auto-exit settings kept | `game-config.json`, `UnitConfig.trainable`, `ConfigLoader`, tests |
| 3. Shared interfaces | agreement draft with conventions, missing models, RESUME_BUILD and DRAW_MIXED_FORFEIT; questions for Students 2 and 3 | `docs/07_Shared_Interface_Agreement.md` |
| 4. Local settings / Player ID | JSON settings (7 fields), UUID on first start, persistence across restarts, regeneration after deletion, safe handling of missing/corrupt/illegal content, reconnect token memory-only, `SettingsRepository` interface for Student 1 | `client/.../settings`, `LocalSettingsStoreTest` (26 tests) |
| 5. Config and map validation | all checks listed in the review; "at least 20 resource nodes" removed; map version 2.1 and canonical SHA-256 digest | `ConfigLoader`, `ConfigNegativeTest` (68), `MapValidationTest` (57), `MapDigestTest` (9) |
| 6. Documents | README, Project Plan, Test Report, User Manual rewritten for V1.4 (no 64x64, 45 min, forced different factions, Keep-trained commander, old costs or coordinates) | `README.md`, `docs/04`-`06` |
| 7. Delivery | source package without `.git`, `target`, IDE files; real `mvn clean install` result still to be attached | see Test Report section 2.1 |

## Still open (not decided by Student 4)
- Student 2: commander start cells (proposal slot 1 (19,19), slot 2 (140,140)); entity ID type; surrender/timeout tie-break order.
- Students 2 and 3: owner of `GameCommand`, `GameSnapshot`, `GameEvent`, `Outcome`.
- Student 1: JavaFX code migration and run configuration, window mode names.

## Public-model changes other students must know
- `UnitConfig.trainable` (new, default `true`).
- `MapConfig.initialCommanders` (new, required: one per slot) and map `version` 2.1.
- `ConfigLoader` is stricter: config version must be `1.4`; a few old values (population 50, 45 minutes, V1.2 costs) are now errors.
