# Lords Of Kings — Student 1 / Stage09B
2026-12-28 | SRS V1.4 FR-059 / FR-060 / FR-061 | Frontend only

## Implemented
- A stable logical NetworkClient owns separate TCP links with independent queues, pending requests and heartbeat. Unexpected in-match TCP or heartbeat failure preserves the in-memory grant. A bounded automatic reconnect loop uses the same endpoint and UUID, performs HELLO followed by RECONNECT, checks the server response and rotated grant, then waits for a complete compatible snapshot before enabling gameplay commands.
- 30 seconds is the client's local retry budget, not a replacement for the server's authoritative 30-second window. A reconnect request sent in time may finish within its separate response deadline. Server alone decides whether restoration succeeds and whether a player loses. No fabricated GAME_OVER.
- The single-use RECONNECT credential is never retried by the ordinary request tracker, persisted to disk, or exposed to the UI callbacks/status. Successful recovery rotates the grant. Disconnected ordinary unresolved commands are not blindly replayed; the server's snapshot resolves state.
- Lobby loss closes the connection; explicit close terminates the session and clears the token. Match end also clears it.
- Existing live view remains in place. During recovery, show notice and remaining local retry budget, block gameplay commands (camera remains usable), discard previous interpolation/selection/queued local gathering orders, and replace the local world from an authoritative complete snapshot; same-tick recovery is legal, stale ticks are ignored. On unrecoverable loss, Back to lobby is enabled without inventing a defeat message.
- FR-056 / FR-058 regression: original in-link event deduplication and exact requestId retry still work.
- Opponent connection HUD supports optional authoritative ROOM_UPDATE.players[].connected. On existing server, this field is absent, so UI reports status unavailable. The exact required Student 3 server change and acceptance plan are in client/docs/Student3-FR059-Handoff.zh.md. Do not claim FR-059 end-to-end opponent notification until that server change is integrated and verified.

## Installation (Windows PowerShell 5.1)
Close all running TwinFront server and client JVMs first. In the repository, confirm feature/frontend. Extract this ZIP outside the repository, then run:
```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Stage09B\Install-Stage09B.ps1" -ProjectRoot "D:\TwinFront"
cd D:\TwinFront
mvn clean install
```
The installer uses CSV, validates normalized source hashes and creates a sibling backup before writing. If any conflict appears, stop; do not force overwrite or restore previous art. All changes are limited to client files and documentation.

## Local GUI acceptance
1. Run the existing server (port 7777) and two clients, create/join room, select factions and start.
2. Test an actual temporary transport interruption without closing the game window or server. For a same-PC local test, run the included local-only relay from the repository root after the Maven build:
   ```powershell
   java -cp "client\target\test-classes" com.twinfront.frontend.network.ReconnectTestRelay 7777
   ```
   Connect player A to the printed relay port (host 127.0.0.1), player B directly to 7777. Start the match, enter `cut` in the relay terminal, then `restore` before 30 seconds. Enter `quit` after testing. Disabling Wi-Fi does not interrupt 127.0.0.1.
3. Verify the reconnect notice, disabled gameplay buttons, retained camera, unchanged player/room/faction, updated authoritative resources/population/time, and commands working after recovery. Verify a second interruption uses the rotated grant.
4. When Student 3 implements the agreed ROOM_UPDATE extension, verify opponent disconnect notice, recovery clearing it, and no interruption to the connected player's game. The server's actual timeout terminates the match; the disconnected client must never invent a local result.
5. Confirm existing visuals and four-way facing are preserved, review git status and commit only after the full Maven/GUI check.

## Verification and limits
See client/docs/stage09b-tests.txt. This environment compiled non-JavaFX code and tests with JDK 21 and real dependencies, not full Maven/JavaFX. Windows build/UI check remains pending. No server or shared code is supplied or changed by this installment. Official manifest, Settings/audio, exit/surrender confirmation, remaining visual assets, garrison and actual performance acceptance remain later tasks.
