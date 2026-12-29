# Lords Of Kings — Student 1 Stage11B (2026-12-29)
## Settings, window modes and original audio
Baseline: integrated develop commit **94076b7**, already merged into feature/frontend by the leader. Original changed-file blob hashes and dependent Student 4 / rendering files checked against that commit. Only client presentation, client audio, tests and documentation are changed. No POM dependency additions; Java 21 Java Sound supplies playback. No server/Shared/map/config/network-protocol/asset-manifest changes, no SRS/SDD changes.

### Implemented
- Settings page in the existing cinematic Main Menu. Actual persistent fields via Student 4's LocalSettingsStore: display name, default host, port, master volume 0–100, audio enabled, windowed/fullscreen/borderless. Stable UUID retained, no token persisted. Restore defaults edits a draft; Cancel does not write. Validation errors are inline and failed writes leave preferences unchanged.
- Window modes: native decorated window, fullscreen (F11 exits fullscreen for the current session), borderless undecorated window fitted to the usable current monitor. Scene is transferred into a newly styled JavaFX Stage when required; no reconnect on settings edit. The chosen mode applies after restart. Window modes are editable only outside a live match.
- During a match, Esc → Audio settings offers volume/mute/preview; the match continues, no scene change or pause. Settings persist to the same local file. The main-menu audio preview uses draft volume and is explicit; saving applies changes to active audio. A persisted muted setting remains silent except when the user explicitly enables and tests a draft.
- Lobby defaults read the stored host and port. The configured name appears locally in the own player slot. Existing HELLO accepts only clientVersion, so displayName is not transmitted to other players; no protocol extension. Temporary local test identity remains distinct. Both locally launched processes share the same preference file; settings are loaded on process launch, not synchronized across simultaneously running clients.
- Previously generated graphics and assets remain intact. A new original 60-second menu music WAV is played only on main/settings/lobby screens. Seven separate one-shot clips for accepted actions, sword, bow, cannon, construction completion, gathering and game result. Result cue is shared by all outcomes, not a victory claim.
- Playback: one daemon Java Sound PCM mixer, fixed 32 pending requests, maximum six simultaneous effects, per-cue rate limiting, bounded CPU work, software volume/mute, no JavaFX media or extra dependencies. Audio-device failures are nonfatal. Attack sounds use the authoritative attack cooldown change and involvement of the local player, not order dispatch. Own construction/gather cues use server GAME_EVENT; one result cue per result. Recovered/first snapshots do not replay battle sounds. No change to collision, combat speed, costs or authoritative state. Menu music fades at loop seam.
- Audio clips are in client/src/main/resources/audio, outside the existing directional-art manifest inventory. Rights/provenance and actual auditory review remain pending; the manifest remains DEVELOPMENT (not OFFICIAL).

### Installation — Windows PowerShell
Close all clients, server and relay; confirm feature/frontend is clean and contains 94076b7. Extract outside the repository. The installer checks SHA-256 normalized text or binary exact bytes, verifies the Student 4 settings API / renderer baseline, and stops before copying any files if conflicts are found. It backs up every replaced file. Does not commit or push.
```powershell
cd D:\TwinFront
git branch --show-current
git status
Expand-Archive -Path "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage11B-Settings-Audio.zip" -DestinationPath "D:\TwinFront-Stage11B" -Force
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Stage11B\Install-Stage11B.ps1" -ProjectRoot "D:\TwinFront"
mvn clean install
```

### Actual Windows acceptance (manual, not yet executed)
1. Start the client with `mvn -pl client javafx:run`. Open Settings from Main Menu. Set a unique display name, 40% volume, a valid address and port. Save and return, open Settings again; inspect preferences. Cancel edited fields and Restore defaults (without saving) must not write. Save actual defaults and verify Player ID stays unchanged. Check persistence after exiting/restarting. Inspect only the seven expected fields in %USERPROFILE%\.twinfront\settings.json (do not publish the real UUID). Invalid name, host and port must show a validation message.
2. Test Windowed → Full screen → Borderless → Windowed and restart each mode. F11 exits exclusive fullscreen for the current session; the saved setting applies on restart. Borderless occupies the usable monitor area and has no native frame. Confirm focus, no orphan windows or duplicate scenes, layout at 960×540 and maximized. If the chosen mode is unusable on a device, exit and use the existing local settings file to restore windowed mode; don't delete the identity.
3. At 100%, 40%, 0%, and disabled, verify menu music and the explicitly enabled draft Test sound. Save each setting and confirm actual live music volume/mute changes. On disabled volume, there must be no playback in any ordinary menu/game. Audio hardware failure must not block play.
4. Set address 127.0.0.1 and port 7777. Start server in a separate PowerShell terminal:
```powershell
cd D:\TwinFront
$env:SERVER_ASSET_MANIFEST_VERSION = (Get-Content .\client\src\main\resources\assets\asset-manifest.version -Raw).Trim()
$env:SERVER_PORT = "7777"
java -jar .\server\target\twinfront-server-1.0.0-SNAPSHOT.jar
```
Run two clients in separate terminals:
```powershell
cd D:\TwinFront
$env:LOK_ALLOW_DEVELOPMENT_ASSETS = "1"
mvn -pl client javafx:run
```
5. Create/join room and Ready, start. Confirm correct local nickname and port defaults, second window uses temporary identity. Menu music stops when game begins. Confirm accepted command sound, wood/stone/gather completion sound, build-completed sound; actual sword/archer/cannon attack sounds once attacks occur. Reject invalid commands without confirmation. Use Esc → Audio settings and check mute applies without dropping the network or stopping the match clock. Reconnect and verify no burst of old sound. Surrender to get server result; sound plays once. Return to lobby: menu music resumes. Actual audio levels, latency, devices, two-client compatibility and GUI appearance need real Windows review.
6. If satisfactory:
```powershell
git status --short
git add client/src/main/java/com/twinfront/frontend/audio/
git add client/src/main/java/com/twinfront/frontend/settings/
git add client/src/main/java/com/twinfront/frontend/ui/
git add client/src/main/resources/audio/ client/src/main/resources/css/menu.css
git add client/src/test/java/com/twinfront/frontend/audio/ client/src/test/java/com/twinfront/frontend/settings/
git add client/docs/stage11b-* README-STUDENT1-STAGE11B.md
git diff --cached --stat
git commit -m "feat(frontend): implement persistent settings window modes and game audio"
git push origin feature/frontend
git status
```

### Verification scope and remaining work
15 new JUnit tests and the existing 31 Student 4 settings tests passed (46 focused). Full previously established Shared/server/TCP/settings plus new Stage11B regression: 348/348 passed, zero failed or skipped. Java 21 compiler parsed all 13 changed/new Java files; only the non-JavaFX settings/audio and snapshot dependencies could be compiled and run in this environment. No full Maven/JavaFX runtime or live playback device in preparation environment; audio files decoded and levels checked, but audible content and subjective quality not independently verified. Windows build, restart, window switching and actual two-client sounds remain pending. Stage11C: commander UI and window-close/surrender confirmation. FR-059 still depends on authoritative opponent connected in ROOM_UPDATE. Official manifest review, gameplay graphics refinements, 400-unit FPS and Huawei Cloud acceptance remain pending.
