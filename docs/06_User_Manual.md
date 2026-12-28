# Lords Of Kings (TwinFront) - User Manual, V1.4

## 1. Introduction
Lords Of Kings is a two-player online real-time strategy game inspired by the 1453 Ottoman-Byzantine conflict. Two players
join the same room with a 6-digit Room ID, each chooses OTTOMAN or BYZANTINE (both players may choose the **same or different**
factions), and play on a fixed **160x160** isometric map. A match lasts at most **30 minutes**.

## 2. System requirements
- OS: Windows 10/11 (client); Windows or Linux (server). Java 21. Maven (to build). TCP connection to the game server (Huawei Cloud ECS for online play).

## 3. Build and run
```
mvn clean install
java -jar server/target/twinfront-server-1.0.0-SNAPSHOT.jar      # server
mvn -pl client javafx:run                                         # client (after the JavaFX UI is merged)
```
Server host and port are set in the client settings (section 13).

## 4. Main menu
Create Room, Join Room, Settings, Exit. The connection status is always visible.

## 5. Create and join a room
1. The Host clicks **Create Room**. The server returns a unique **6-digit numeric Room ID** (the first digit is never 0).
2. The Host shares the Room ID. The guest enters it and clicks **Join**.
3. A room holds exactly 2 players. A third player is rejected with `ROOM_FULL`; a wrong, non-numeric or leading-zero ID is rejected.

## 6. Faction selection and Ready
- Each player independently picks OTTOMAN or BYZANTINE. **The same faction is allowed.**
- Each player presses Ready after choosing a legal faction.
- The room becomes READY when: 2 players + both chose a legal faction + both are Ready.
- Changing the faction or cancelling Ready returns the room to WAITING.
- Only the Host can start the match (READY required). Factions are locked at the start.
- With the same faction, enemy and friendly objects are told apart by the player (colored ring/flag), not by faction.

## 7. Controls
- Left click: select own unit or building; drag: box-select own units; click empty ground: clear selection.
- Right click ground: move; right click an enemy: attack; right click a resource node: the selected Worker gathers.
- Build: choose a building button, then left click a legal tile (green = legal, red = illegal).
- Train: Keep trains **Worker only**; Barracks trains Swordsman and (Byzantine) Archer; Stable trains (Ottoman) HorseArcher; SiegeWorkshop trains Artillery.
- Commander: right click your own Keep with the commander selected to **garrison**; select the Keep and use the exit button to leave manually.
- Camera: arrow keys / WASD pan; Q/E rotate 90 degrees; mouse wheel zoom 0.75x-1.50x.
- ESC: local menu (does not pause the match). Surrender needs a second confirmation. X: stop the selected unit.

## 8. Resources and population
- Resources: Wood, Stone, Food, Gold, Iron. Start: Wood 300, Stone 200, Food 300, Gold 200, Iron 200.
- A Worker gathers up to 10 units every 5 seconds from a node next to it; nodes run out.
- Population limit: **200 per player**; every unit (including the commander) uses 1. Each building has a training queue of at most **5** items.
- The HUD shows population and the remaining match time (30:00 to 00:00).

## 9. Units (SRS V1.4 section 7.3)
| Unit | Cost | HP | Attack | Range | Cooldown | Speed | Training | Trained at |
|---|---|---|---|---|---|---|---|---|
| Worker | Food 50 | 60 | - | - | - | 2 | 6 s | Keep |
| Swordsman | Food 50 | 150 | 20 | 1 | 1 s | 2 | 8 s | Barracks |
| Archer (Byzantine) | Wood 30, Food 60 | 90 | 15 | 5 | 1.5 s | 2 | 10 s | Barracks |
| HorseArcher (Ottoman) | Wood 30, Food 65, Gold 20 | 120 | 15 | 5 | 1.5 s | 3 | 10 s | Stable |
| Artillery | Wood 100, Iron 60, Gold 40 | 180 | 60 | 8 | 4 s | 1 | 18 s | SiegeWorkshop |
| Sultan / Emperor | free, **not trainable** | 300 | 30 | 1 | 1 s | 2 | - | created at match start |

Commander rules: one per player, created at the start (also in same-faction matches), **cannot be trained or revived**, its death does
not lose the match. It can garrison in your Keep (then it is invisible and passive). When an enemy comes within **6 cells** of the Keep
it leaves the Keep and fights.

## 10. Buildings
| Building | Cost | HP | Size | Build time | Notes |
|---|---|---|---|---|---|
| Keep | free | 2000 | 3x3 | - | 1 per player, cannot be rebuilt; destroyed = defeat; trains Worker only |
| Barracks | Wood 150, Stone 100 | 800 | 2x2 | 10 s | max 2 |
| Wall | Wood 20, Stone 10 | 500 | 1x1 | 3 s | |
| Tower | Wood 100, Stone 100 | 700 | 1x1 | 8 s | max 4; attack 25, range 6, cooldown 1.5 s |
| Stable | Wood 100, Stone 60 | 700 | 2x2 | 8 s | max 2; Ottoman HorseArcher |
| SiegeWorkshop | Wood 140, Stone 80, Iron 40 | 900 | 2x2 | 12 s | max 2; Artillery |
| Mosque / Church | Wood 80, Stone 80 | 700 | 2x2 | 8 s | P1, themed building, no bonus |
| Blacksmith | Wood 60, Stone 40, Iron 20 | 600 | 2x2 | 8 s | P1, no upgrades in this version |
| Marketplace | Wood 80, Stone 40 | 600 | 2x2 | 8 s | P1, no trading in this version |
| ResidentialHouse | Wood 40, Stone 20 | 400 | 1x1 | 5 s | P1, population limit stays 200 |
| Gate | Wood 40, Stone 20 | 600 | 1x1 | 6 s | P2 |

## 11. Victory and defeat
- Win by destroying the enemy Keep; lose by losing your Keep, surrendering, or being disconnected for more than 30 seconds.
- Commander death does **not** lose the match.
- Draws: both Keeps destroyed in the same tick, both players timing out or surrendering in the same tick, a surrender and a
  disconnect timeout in the same tick (`DRAW_MIXED_FORFEIT`), or the **30-minute / 36,000-tick** limit.

## 12. Disconnect and reconnect
- After an unexpected disconnect your slot is kept for **30 seconds** and the match continues. Reconnect with the session token (valid only in the running client; it is never saved to disk).
- An active surrender loses immediately.

## 13. Local settings
The client stores its settings in `%USERPROFILE%\.twinfront\settings.json` (created on first start):

| Field | Meaning |
|---|---|
| `playerId` | UUID created on first start; identifies you, it is not a password |
| `displayName` | name shown to the other player (1-20 characters) |
| `serverHost`, `serverPort` | game server address and TCP port |
| `masterVolume` | 0-100 |
| `soundEnabled` | true / false |
| `windowMode` | `windowed`, `fullscreen` or `borderless` |

Deleting the file creates a new one with a **new** Player ID. A corrupted file is kept as `settings.json.corrupt` and replaced; illegal values fall back to defaults.

## 14. Configuration files
`shared/src/main/resources/config/game-config.json` (version 1.4), `maps/default.json` (version 2.1) and `maps/default.sha256`.

## 15. Troubleshooting
- Connection failed: check `serverHost` / `serverPort` in the settings and the firewall / security group.
- Room not found: the Room ID has exactly 6 digits and does not start with 0.
- `ROOM_FULL`: the room already has 2 players.
- Cannot Ready: choose a faction first.
- Version mismatch: client and server must use the same config version (1.4) and map version (2.1).
