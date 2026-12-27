# Lords Of Kings — Student 1 Stage 03

Requires Stage02 + VisualPolish overlay. Client-only changes; no server/shared files modified.
Do not replace the whole project. Merge client into D:\TwinFront\client and keep the existing
feature/frontend branch. Close the server/clients before rebuilding.

## Included
- Selection panel; single selection, Shift append, drag box selects own live units only.
- Group MOVE_UNIT/ATTACK/STOP over the agreed wire protocol, with server authority preserved.
  Worker gathering is scheduled as per-unit commands (at most about 9 requests/sec) because
  current protocol only permits single-unit GATHER.
- Building selection, footprint green/red preview from official map/config/last snapshot.
  Client validation is advisory; server checks route and all final legality.
- Training choice and cost from official config, faction restrictions, queue/progress,
  population active + reserved, HP and construction progress. Select a single idle worker
  to build, then select your completed production building to train.
- Right click incomplete own building with one idle Worker -> RESUME_BUILD.
- X stops selected units. Esc menu/help does not pause server. Surrender still confirms.
- Four-direction unit sprites use authoritative facing plus camera. Scroll zoom now follows
  SRS 0.75x..1.50x. Existing neutral Byzantine keep and church artwork converted to PNG
  and mapped to correct faction/type. Other art remains incomplete, not P0 accepted.
- Dark/gold in-game UI stylesheet.

## Verification
Headless Java 21 rendering/model tests: VisualPolishTest 5/5 and InteractionRulesTest 4/4 passed.
Real TCP Stage03SmokeCheck: different factions, two workers, BUILD, building cost/progress,
STOP, RESUME_BUILD without second charge, TRAIN swordsman, reserved population, group MOVE/STOP,
and authoritative game result passed. See client/docs/stage03-tcp-smoke.txt.
This is NOT a JavaFX runtime or load test; local environment lacks JavaFX and Maven. Run
`mvn clean install` and the two-window Windows tests before pushing the changes.

## Windows acceptance sequence
1. Run server locally and two clients (same commands as Stage02).
2. Create room, join, select factions, both Ready; host starts.
3. Drag-box two workers, Shift append an owned unit; right-click open ground, then X.
   Enemy units must not join controllable selection.
4. Select one idle Worker. Choose Barracks in Construction, click Place building. Hover
   grass (green) and blocked/occupied ground (red); place it at legal free ground near Keep.
   Confirm server cost and progress. STOP then right-click incomplete own building to resume.
5. Select completed Barracks, choose Swordsman and Train. Verify queue and active/reserved
   population from both clients. Select Keep to train Worker.
6. Camera Q/E, WASD, zoom, resource balances, HP bars. Open Esc menu; server timer continues.
7. Test Surrender in both clients and offline preview after returning.
8. Confirm build success and visual tests before committing.

## Still pending (do not claim complete)
- Full original P0 art, official manifest and texture integration: see client/docs files.
- The present GameEngine/GameSnapshot/GameWireAdapter baseline does not actually implement
  commander enter/exit or authoritative garrison fields. Request Student 2's latest
  game-logic package (including combat/buildings/garrison), then coordinate Student 3
  updated wire and snapshot contract before enabling controls. No fake garrison UI.
- Full reconnect GUI, loading manifest acceptance, Settings UI, animations/sound,
  P1 minimap, 400-unit JavaFX performance, Huawei Cloud tests and operation manual.
- No pathfinding/speed changes were made; those require the team's SRS approval.
