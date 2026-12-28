# Lords Of Kings — Student 1 Stage 08A: animation pacing and step continuity

Applies to the integrated feature/frontend baseline 727c33bcc0bbb9c1494bf98156802082042b4ca8. Client only; no shared or server changes.

## Changes
- Swordsman/Sultan/Emperor confirmed attack visual: 850 ms; Archer/HorseArcher: 1200 ms; Artillery: 2400 ms. Visual duration is capped by authoritative attack cooldown (20 Hz). The actual attack, damage, HP and movement speed remain server-authoritative.
- Projectile flight is bounded separately (arrow 300 ms, artillery 380 ms), not stretched across the full slower follow-through.
- Worker gather/build loop: 960 ms; death/destruction ghost fade: 1100 ms.
- An adjacent known grid step can still be interpolated if one 10 Hz snapshot was missed (at most 4 ticks). Non-adjacent or larger corrections never invent routes. A pursuing attack/gather/build order briefly holds its last gait pose if the target remains out of range.
- Preload existing directional base images and atlases and cache misses. If an actual directional base exists but the matching moving atlas is absent, do not substitute a neutral atlas that changes apparent direction.

## Verification boundary
19 isolated Java 21 rendering-model checks passed with external dependency stubs (no JavaFX rendering, Jackson parsing, or official map loading). The actual Maven/JUnit test run and Windows visual multiplayer test are pending. No claim of 60 FPS or P0 art completion.

## Remaining work
- Real 4-direction unit sprites and matching animation atlases for all ten faction/unit combinations: NE/SE/SW/NW. Neutral mirroring is still a temporary fallback.
- Faction-specific cannon crews integrated into the artillery artwork; cosmetic only, no extra selectable units or population.
- Wall placement orientation: BUILD currently carries only unitId/buildingType/x/y. Coordinate authoritative wall orientation in the shared command, server logic, snapshot and wire protocol before adding a rotate control to the client. Preserve the official 1x1 footprint unless the team approves a requirements change.
- Menu/settings/loading/result screens and other P0/P1 graphical work remain separate.
