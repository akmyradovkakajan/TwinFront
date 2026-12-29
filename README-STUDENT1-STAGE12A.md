# Lords Of Kings — Student 1 / Stage12A — Official asset release
2026-12-29 · FR-080, FR-089, NFR-024, DR-04, AC-19, AC-29

## Status and scope
The team leader explicitly confirmed the team reviewed sources, use permissions, eight unit headings and four building views; separately confirmed the menu illustration, original menu music and eight original SFX (including collapse). The existing artwork and audio are unchanged. The catalog records the team's attestation, not an independent copyright investigation or a broad public license grant. Review scope is the course project and team-approved submission/distribution.

The original SRS V1.4 specifies 88 core directions (four per core entity); the team's later approved eight-direction upgrade increases the project P0 roster to 128 (10 units × 8 + 12 core buildings × 4). The manifest enumerates 344 actual gameplay PNGs: 80 unit directional bases, 80 directional atlases, 88 building directional bases including P1/P2, and the remaining neutral/fallback/terrain/resource PNGs. Adds the 10 separate menu/audio resources to the same content-addressed network version. Every reviewed runtime resource has an exact reviewedSha256, source, creator credit, recorded permission scope, reviewer, review date and evidence. No artistic files, server/shared code, map, balance, commands or game rules are replaced.

Schema 3 independently verifies the complete known roster, actual hashes, alpha and image dimensions, decoded directional uniqueness (including atlases and optional building views), nine PCM WAVs and one menu PNG. Changed bytes require a new review before the generator can emit an OFFICIAL version; DEVELOPMENT can be generated for local work but strict clients reject it. This is version/integrity consistency for cooperative clients, not remote attestation or proof of copyright.

Four historical unused images remain in the source tree, but client/pom.xml excludes them from Maven resources. No asset is deleted. The package checker confirms the built JAR contains exactly the 354 approved runtime files plus the two manifest metadata files, no extra/duplicate art/audio files, and the same hashes.

## Windows installation
Close the game clients and server. Use the clean feature/frontend branch containing Stage11D-Fix.
```powershell
cd D:\TwinFront
git branch --show-current
git status
Expand-Archive -LiteralPath "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage12A-Official-Asset-Manifest.zip" -DestinationPath "D:\TwinFront-Stage12A" -Force
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Stage12A\Install-Stage12A.ps1" -ProjectRoot "D:\TwinFront"
python client/tools/generate_asset_manifest.py --official --check
mvn clean install
python client/tools/check_official_package.py
```
Expect P0 directional 128/128, PNG 344/344, supplemental 10/10, OFFICIAL. The installer validates upstream source checksums and all 354 unchanged binary resource hashes before copying, backs up edited files and stops if conflicts exist. Do not force overwrite. The JAR audit must return OFFICIAL PACKAGE PASS. If it reports extras, review them individually instead of deleting unverified local work.

## Local strict multiplayer
Server terminal:
```powershell
cd D:\TwinFront
$env:SERVER_ASSET_MANIFEST_VERSION = (Get-Content .\client\src\main\resources\assets\asset-manifest.version -Raw).Trim()
if ($env:SERVER_ASSET_MANIFEST_VERSION -notmatch '^LOK-ASSET-[0-9a-f]{64}$') { throw "Official release manifest required" }
$env:SERVER_PORT = "7777"
java -jar .\server\target\twinfront-server-1.0.0-SNAPSHOT.jar
```
Each of two separate client terminals:
```powershell
cd D:\TwinFront
Remove-Item Env:LOK_ALLOW_DEVELOPMENT_ASSETS -ErrorAction SilentlyContinue
mvn -pl client javafx:run
```
Do not set -Dlords.assets.allowDevelopment=true. Use distinct identities, 127.0.0.1:7777, create/join, select factions, Ready, Start Match. Expect Official assets verified (128/128 P0 directions). Verify map, moving/attacking, sounds, selection, construction and match outcome remain the same. If loading times out on the target PC, capture real time and logs rather than weakening the validation. For negative acceptance, restart only local test server with the prior version, both strict clients must reject LOAD_READY and return WAITING/Ready=false; do not alter actual PNGs to test corruption.

## Version alignment
The exact version is in client/src/main/resources/assets/asset-manifest.version. Student 3 must pin that exact LOK-ASSET value to SERVER_ASSET_MANIFEST_VERSION on the final server; no TEST_ONLY or LOK-DEV. Student 4 and all clients must work from matching map/balance/config and this artifact. See client/docs/Student2-3-4-Stage12A-Handoff.zh.md. Do not ship an old JAR after assets change. For future asset changes, re-review sources and rights, update the per-file reviewedSha256 and evidence only after actual review, regenerate with --official, check, rebuild, verify the JAR, and coordinate the new version. Default generation without --official is DEVELOPMENT; --check follows the current installed profile.

## Verification and committing
See client/docs/stage12a-tests.txt. 16 asset JUnit and 143 frontend regression tests passed; actual two-peer strict TCP smoke passed and old-version server rollback was confirmed. Python generator and resource-only JAR fixture checks passed. JavaFX runtime, Windows Maven/JAR packaging and GUI acceptance remain to be performed by the project leader; Huawei Cloud and 400-active-unit FPS remain separate acceptance tasks.
After Windows confirmation:
```powershell
git status --short
git add client/pom.xml client/tools/ client/docs/ client/src/main/java/com/twinfront/frontend/assets/ client/src/main/resources/assets/asset-manifest.json client/src/main/resources/assets/asset-manifest.version client/src/test/java/com/twinfront/frontend/assets/ README-STUDENT1-STAGE12A.md
git diff --cached --stat
git commit -m "feat(frontend): publish reviewed official asset manifest"
git push origin feature/frontend
git status
```
