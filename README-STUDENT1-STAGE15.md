# Student 1 Stage15 — FR-093 Auxiliary buildings

Baseline: integrated develop 879c013e5f88d4a3570a25e9b2ee6256d1f1e872 (2026-12-30).
Frontend-only runtime changes. No server, shared config, protocol, map, asset or manifest changes.

## Player-facing features

Select an owned idle Worker, open Construction, choose a building, select Place building and click valid ground.
The six original choices remain. Each faction receives four additional choices (ten entries total):
- Ottoman: Mosque, Blacksmith, Marketplace, Residential House.
- Byzantine: Church, Blacksmith, Marketplace, Residential House.

All costs, footprint, time, HP and per-player limits are read from the approved shared balance configuration.

| Type | Faction | Wood | Stone | Iron | HP | Size | Build seconds | Player limit |
| --- | --- | ---: | ---: | ---: | ---: | --- | ---: | ---: |
| Mosque | Ottoman | 80 | 80 | 0 | 700 | 2x2 | 8 | 1 |
| Church | Byzantine | 80 | 80 | 0 | 700 | 2x2 | 8 | 1 |
| Blacksmith | Both | 60 | 40 | 20 | 600 | 2x2 | 8 | 1 |
| Marketplace | Both | 80 | 40 | 0 | 600 | 2x2 | 8 | 1 |
| Residential House | Both | 40 | 20 | 0 | 400 | 1x1 | 5 | Unlimited |

The build duration starts after the worker reaches the construction site. All other resource costs are zero.
The client uses existing server-authoritative BUILD / RESUME_BUILD, progress and HP snapshots, resource deductions,
footprint blocking, damage and destruction. The new menu rejects unavailable faction options; existing preview validation
still checks resources, worker and placement. Limits include unfinished buildings; destroying a limited building frees a slot.
All 40 existing P1 base and directional PNGs are unchanged; the renderer selects the matching faction and camera view.
The tooltip and training section explicitly state the auxiliary role (FR-093 / AC31).
No market exchange, technology upgrades, religious bonus, housing population bonus or unit production is added.
Population cap and P0 gameplay are unchanged.

## Windows build and review

Run from the project root:
- mvn clean install
- python client/tools/check_official_package.py

Verify BUILD SUCCESS and OFFICIAL PACKAGE PASS before running the game.

## Official multiplayer acceptance

Use two clients and one running server; do not use debug or test-only mode.
1. Select an idle Ottoman worker: verify Mosque, not Church; Blacksmith, Marketplace, Residential House, and all six core choices.
2. Select an idle Byzantine worker: verify Church, not Mosque; the other three auxiliary choices and all six core choices.
3. Hover each choice: compare HP, cost, build time, footprint and limit against the table. Inspect exact resource shortages.
4. Build Mosque and Church on their respective sides. Check worker travel, progress, HP, costs and completion on both clients.
5. Build Blacksmith and Marketplace on both sides. Verify correct faction appearance, wood/stone/iron deductions and HP.
6. Build at least two Residential Houses per side. Verify 1x1 footprint, independent construction, unchanged 200 population cap.
7. Try a second Mosque/Church/Blacksmith/Marketplace including while the first is incomplete. Placement must be rejected.
8. Try insufficient resources, water, occupied cells and map boundaries. No invalid BUILD should be sent.
9. Select a completed auxiliary building: training disabled, no queue or invented function, auxiliary info visible.
10. Rotate the camera through four views for each auxiliary building; no missing/fallback sprites.
11. Attack auxiliary buildings: verify real HP loss, damage and collapse on both clients, removal from map/minimap, no match end.
12. Rebuild a destroyed limited building and build on its cleared footprint. Check core wall, gate, training and reconnect remain normal.

The isolated headless run exercises both client-side and server-side contract checks. A full Maven build,
official package checker, and live graphical multiplayer acceptance must be run on the complete Windows checkout.
