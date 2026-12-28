# Lords Of Kings — Student 1 / Stage09C (2026-12-28)
SRS V1.4 FR-080 / AC-19; support for FR-089, DR-04, NFR-024, AC-29.

## What is delivered
- Deterministic, real SHA-256 asset inventory and content-addressed network version. Manifest enumerates 264 known image slots (base, animation, fallback, terrain/resource); 176 actual PNGs and 88 missing slots. Of the SRS 88 P0 distinct directional base images, 40 unit images exist; 48 building images are missing. P1 optional building directions (32) and P2 optional gate directions (8) are also missing.
- No art replaced. Stage08C unit views, atlases, crew, player-specific art, map and balance retained. Legacy unused webp/PNG files are not counted. HUD currently uses JavaFX text/shapes and programmatic HP, selection, attack/build feedback; visual acceptance is separate.
- Runtime validates the exact independent roster, full map and balance metadata, manifest SHA-256 version, file existence, PNG readability, dimensions, alpha, visibility/transparency, actual raw image SHA-256 and declared provenance. Strict mode also checks all 88 P0 viewing slots, distinct decoded pixels per core entity, review flags and rights metadata. Human visual/authorship/rights review remains necessary; hashing cannot verify artistic accuracy or legal permission.
- Default mode is strict; TEST_ONLY is rejected even when development enabled. Development is explicitly opted into, still validates every PRESENT file and all mandatory neutral/common assets, and shows a visible persistent development warning in lobby/game. It never counts neutral fallback as an authored view.
- Map/config and assets are validated on every GAME_LOADING, in a separate virtual thread so heartbeat processing continues. A local 25-second validation budget (checked during and after image reads) leaves time for server's authoritative 30 seconds. On failure LOAD_READY success=false; cancelled rounds invalidate the worker and old successful loading metadata. GAME_STARTED must match the previously validated loading metadata and token grant.
- No changes to server/shared/protocol format, game rules, pathfinding, stats or art. No fabricated final acceptance. Existing server accepts the version via SERVER_ASSET_MANIFEST_VERSION.
- This is consistency/fault-detection for cooperative clients, not anti-cheat/remote client attestation.

## Install (Windows PowerShell 5.1)
Close all running server/client JVMs. On feature/frontend, extract ZIP to D:\TwinFront-Stage09C outside your repository.
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Stage09C\Install-Stage09C.ps1" -ProjectRoot "D:\TwinFront"
cd D:\TwinFront
python client/tools/generate_asset_manifest.py --check
mvn clean install
```
Installer checks all exact Stage09B file baselines and all expected image hashes before any writes; it uses CSV (not PS 7-only syntax) and creates a backup of overwritten files. Any conflict: stop and send conflict list; do not overwrite your local work. No PNG is included/overwritten.

## Local multiplayer test with verified development version
The current inventory is not yet eligible for OFFICIAL. Explicitly enable DEVELOPMENT on each local client terminal. Server must also use exactly the new version.
Server terminal:
```powershell
cd D:\TwinFront
$env:SERVER_ASSET_MANIFEST_VERSION = (Get-Content .\client\src\main\resources\assets\asset-manifest.version -Raw).Trim()
$env:SERVER_PORT = "7777"
java -jar .\server\target\twinfront-server-1.0.0-SNAPSHOT.jar
```
Client terminals A and B (execute in each):
```powershell
cd D:\TwinFront
$env:LOK_ALLOW_DEVELOPMENT_ASSETS = "1"
mvn -pl client javafx:run
```
Player B: select temporary test identity. Create/join a six-digit room, choose factions, both ready and start. Expect DEVELOPMENT assets verified (40/88 P0 directions) and a persistent in-match development notice. Train/gather/move and reconnect as before. For a failure test, close clients and remove the flag in each new terminal using Remove-Item Env:LOK_ALLOW_DEVELOPMENT_ASSETS -ErrorAction SilentlyContinue. Reconnect and start: strict profile rejects development; server should cancel loading and reset both Ready states. Do not corrupt your actual repository to test file tampering: automated tests use isolated fixtures.

## Generate after real art changes / official release
1. Create the 48 missing P0 building view PNGs at the exact catalog paths (4 distinct camera views per 12 buildings), no copied/mirrored fallback. Confirm transparent alpha and aligned bottom-center anchor. 40 unit directions already authored; future art additions must use catalog conventions. Camera stays 4 directions; 8-direction pathfinding is separate.
2. Team reviews sources, authors, licenses, visual orientations and anchors. Update client/docs/asset-provenance-v1.4.json per actual artifact. Mark rightsReviewed/directionReviewed only after actual independent review, using concrete author/source/license. Generator does not grant rights or infer artistic direction.
3. Run python client/tools/generate_asset_manifest.py for development changes. For strict official use:
```powershell
python client/tools/generate_asset_manifest.py --official
python client/tools/generate_asset_manifest.py --official --check
mvn clean install
```
Current --official correctly fails. Once it succeeds, run real strict-client dual-room acceptance and set the same newly generated LOK-ASSET-... network version on Huawei Cloud and all distributed clients. Do not set the development opt-in on final release machines. Commit catalog, manifest, version, assets together. A deliberately changed file must never be accepted against an older manifest; rebuild client after every manifest update. Coordinate version with Student 3/4.
4. Separate visual, manual rights and AC-29 acceptance remains pending. Do not claim P0 art complete or official production deployment passed just because development build succeeds.

## Test evidence
See client/docs/stage09c-tests.txt. Java 21 headless tests and real TCP local server checks; full Windows Maven JavaFX GUI confirmation is to be performed by the project leader.
