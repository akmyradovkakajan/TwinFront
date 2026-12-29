# Lords Of Kings — Student 1 / Stage11C
**2026-12-29 · Frontend only · SRS V1.4 + confirmed Student 4 garrison contract**

## What changed
- FR-092: Select one owned Sultan/Emperor and right-click an owned, completed, vacant Keep. Client sends `ENTER_KEEP` with only canonical string `commanderId` and `keepId`. Select your main Keep to see its authoritative garrisoned commander, HP and Exit keep action. Exit sends `EXIT_KEEP` with the same two fields.
- The client reads both snapshot references, checks the GARRISONED state and null position/target/destination, retains server-reported population, hides the unit from the map/selection/occupancy and clears any stale attack/death presentation. Enemy garrison information is not exposed in the selected-keep interface; owner is distinguished even for same-faction players.
- `COMMANDER_EXITED` is notification only: MANUAL has null targetId, AUTO_DEFEND has targetId. Actual spawn position, movement, HP, attack, and six-cell trigger are controlled by Student 2 and the server. No client-side simulation, extra commander or speculative state changes. Pending commander commands use their real requestId; disconnect/reconnect clears temporary presentation state, rebuilds from snapshot.
- FR-013 / FR-067: native X / Alt+F4 requests confirmation. During a match, accepted confirmation sends SURRENDER; the window remains open until a matching accepted COMMAND_RESULT or authoritative terminal outcome. Other acknowledgements, rejected commands and duplicate clicks do not close the window. On disconnection or bounded request timeout, present an explicit choice to stay/reconnect or close with an unknown outcome. No client-generated victory/defeat/draw. Normal menu exit confirmation retained.
- NetworkClient gains an additive `requestTracked` method (old boolean request interface unchanged). Timeout notification is local, not a new wire message. The existing 5-second identical-ID retry/bounded retry and 30-second reconnect design are preserved.
- Existing map, assets/manifest, Stage11A menus, Stage11B settings/audio, balance, server engine, networking server and shared models are **not replaced**.

## Install on Windows (feature/frontend)
1. Commit and push tested Stage11B first. Close server and game windows before Maven clean.
2. Download the ZIP and run:
```powershell
cd D:\TwinFront
git switch feature/frontend
git status
Expand-Archive -LiteralPath "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage11C-Garrison-and-Safe-Exit.zip" -DestinationPath "D:\TwinFront-Stage11C" -Force
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Stage11C\Install-Stage11C.ps1" -ProjectRoot "D:\TwinFront"
mvn clean install
```
Installer verifies source hashes (CRLF-normalized), verifies exact incoming Shared garrison API, backs up overwritten files, and refuses divergent or unknown existing files. If it reports a mismatch, stop and send that output. It never replaces other students' modules.

## Acceptance on Windows
- Main Menu: X or Alt+F4 -> No leaves program intact; Yes closes. Verify Settings and lobby behave similarly.
- Start server and two clients using existing Stage11B run procedure. Keep the server running.
- During a match, press X/Alt+F4 on player A -> No: remain in game, match clock continues. Repeat -> Yes: send one surrender; wait for server acknowledgement. Player B sees actual authoritative result. Repeat with A/B swapped, also when both factions are the same.
- Through the earlier reconnect relay test, disconnect A, press X -> Keep window open: reconnect remains active. Restore relay before 30 seconds. Repeat choosing Close anyway: B's outcome must come from server, not a fabricated client loss/timeout. Do not interrupt the server. Normal surrender button and Back to lobby remain functional.
- With Student 2/3's integrated **new garrison-capable server**, test both factions: select single owned commander and right-click own completed keep -> accepted; commander disappears from map, is not selectable, still counts toward population, keep panel shows occupant and HP; select keep -> Exit keep -> commander reappears at server position and button disables. Try enemy keep, empty keep, repeated commands, reconnect while garrisoned. Confirm opposing unit approaches six cells -> auto-defense event and normal movement/attack animation show only after authoritative snapshot. Confirm manual event has null target and auto-defense carries target. If the current server returns an error/unsupported command, report that as backend integration pending, not frontend acceptance.
- Check same-faction ownership; never select/control enemy garrisons. Run standard movement/build/attack/training and audio smoke test again.
- Only after successful Windows build and the available smoke tests:
```powershell
git status --short
git add client/ README-STUDENT1-STAGE11C.md
git diff --cached --stat
git commit -m "feat(frontend): integrate commander garrison and safe match exit"
git push origin feature/frontend
git status
```

## Verification scope
See client/docs/stage11c-tests.txt. Non-JavaFX classes and tests use Java 21 with the existing Shared/Server baseline and compiled dependencies; JavaFX source syntax parsed. Full Windows Maven/JavaFX build, real window interaction, and actual two-client garrison gameplay require local verification after Student 2's mechanics are integrated. Official asset manifest release completion, opponent connection status from Student 3, performance stress and Huawei Cloud two-room acceptance are not claimed complete.
