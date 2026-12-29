# Student 4 – Commander Garrison Contract (2026-12-29)

Incremental package for feature/persistence **after** Student4-Final-Integration-2026-12-29 (including FR-066). Does not replace project modules, assets or map. It does not modify SRS or design documents. Core Shared contract ready for Student 2/3; gameplay remains pending. Team review required. Do not claim garrison gameplay passes.

## Windows PowerShell
Close the server and clients. Keep existing changes; check git status first. If Student4-Final has not been committed, commit that tested work separately before applying this patch. Do not switch branches or force-reset.
```powershell
cd D:\TwinFront
git branch --show-current
git status --short
Expand-Archive -Path "$env:USERPROFILE\Downloads\LordsOfKings-Student4-Garrison-Contract.zip" -DestinationPath "D:\TwinFront-Student4-Garrison" -Force
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Student4-Garrison\Install-Student4-Garrison.ps1" -ProjectRoot "D:\TwinFront"
mvn clean install
git diff --stat
git status --short
```
Installer checks branch, exact before/after hashes and map/balance baseline; stops before changes on any conflict. Existing Student 2/3 changes must be manually merged if baseline differs. It does not commit or push.

## Hand-off
Send docs/Student4-Garrison-Contract.zh.md, docs/Student4-Garrison-Protocol-Examples.json and the Shared patch sources/package to Students 2 and 3 for agreement. After team review and Windows BUILD SUCCESS, stage relevant Shared files plus minimal compatibility bridges, then push to feature/persistence. Student 2/3 must merge the shared contract rather than define duplicate classes. Actual ENTER/EXIT mechanics, auto-defend, garrisoned UI controls and full multiplayer integration are not yet implemented. Event reason MANUAL for manual exit is a proposed consistent extension; confirm the team accepts it.

## Relevant files for the next commit (after review)
```powershell
git add shared/src/main/java/com/twinfront/shared/game/GameCommand.java
git add shared/src/main/java/com/twinfront/shared/game/GameEvent.java
git add shared/src/main/java/com/twinfront/shared/game/GameSnapshot.java
git add shared/src/main/java/com/twinfront/shared/protocol/GameWireAdapter.java
git add shared/src/test/java/com/twinfront/shared/protocol/GarrisonContractTest.java
git add server/src/main/java/com/twinfront/server/game/GameEngine.java
git add server/src/main/java/com/twinfront/server/RoomService.java
git add server/src/test/java/com/twinfront/server/ProtocolCompatibilityChecks.java
git add docs/Student4-Garrison-*
git add evidence/student4/garrison-*
git add README-STUDENT4-GARRISON.md
git diff --cached --stat
git commit -m "feat: define commander garrison shared contract"
git push origin feature/persistence
```
Do not push/merge before Student 2/3 review of the two compatibility bridges. Do not add target, reset other branches, or replace a newer GameEngine with the baseline file.
