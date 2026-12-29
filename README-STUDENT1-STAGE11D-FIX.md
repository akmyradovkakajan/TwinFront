# Lords Of Kings — Student 1 / Stage11D-Fix
2026-12-29 · Building destruction, match-end presentation and audio timing

## Scope and changes
This incremental package requires the installed Stage11D files. Existing high-resolution unit/building art, all eight unit directions, all four building views, map, Shared model, networking protocol, movement speeds, HP, costs and server battle/outcome rules are unchanged.

* A living building removed in a newer validated full snapshot leaves a temporary non-selectable visual ghost; the explicit BUILDING_DESTROYED event still works and is deduplicated with snapshot-based detection. Buildings that remain alive and units entering garrison do not acquire fabricated deaths.
* Building collapse lasts 2.8 seconds: the original directional artwork is rendered in nine texture sections with progressive roof/tower, wall and foundation displacement, dust, smoke and falling masonry. No original artwork is replaced or resampled. This is procedural 2D presentation, not a physically simulated 3D collapse or a newly authored demolition atlas.
* For KEEP_DESTROYED and DRAW_BOTH_KEEP, gameplay commands stop immediately on the authoritative server outcome. The camera centers on the destroyed fortress, and the result overlay is deferred until the collapse has finished plus 400 ms. If the real ghost has not arrived, wait up to 800 ms for the final snapshot; never invent a collapse. A bounded 4.2 s safety timeout prevents a stuck result. The same authoritative Victory/Defeat/Draw appears afterward; surrender, disconnect and time-limit results remain immediate. For a double-keep draw, prefer the local player's destroyed fortress.
* Sword/arrow/cannon effects use the confirmed attack timeline's visual release instant instead of the snapshot-arrival instant; old queued effects are dropped rather than played late. Load-time audio onset trimming preserves a short stereo pre-roll and click-free fade, removing about 250–310 ms of low-level lead-in found in the previous game effect files. Existing music is unchanged. The mixer requests a smaller output buffer and avoids excessive queued audio. Audio latency still depends on hardware, the OS and Java Sound.
* New original procedural game collapse SFX was generated with the Sound tool and packaged as 44.1 kHz stereo PCM WAV. Its format, non-silence and timing were checked; actual listening and audiovisual synchronization on Windows remain acceptance checks.

## Installation (Windows PowerShell)
Close both clients and the local server before Maven clean. Keep the current feature/frontend working tree: no need to discard or commit the already-installed Stage11D changes first.
```powershell
cd D:\TwinFront
git branch --show-current
Expand-Archive -LiteralPath "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage11D-Fix-Collapse-and-Audio.zip" -DestinationPath "D:\TwinFront-Stage11D-Fix" -Force
powershell -NoProfile -ExecutionPolicy Bypass -File "D:\TwinFront-Stage11D-Fix\Install-Stage11D-Fix.ps1" -ProjectRoot "D:\TwinFront"
mvn clean install
```
The installer verifies normalized text and binary SHA-256 hashes, backs up changed existing files, and stops before copying anything on a conflict. Re-running an already successful installation is safe. Do not overwrite divergent sources; send the conflict list for adaptation.

## Two-client acceptance (not yet performed for this fix)
1. Destroy an ordinary building (wall/tower/barracks). Keep the camera nearby: animated sections, dust, debris, and collapse sound should accompany disappearance; the remaining gameplay continues. Check both factions and a rotated camera.
2. Destroy a main keep while both clients are connected, with one player's camera initially far away. Both should show the actual destroyed keep for approximately 3 seconds before the correct outcome overlay. Ensure orders are disabled after match conclusion, and the result itself remains the server's. No collapse should replay when returning to the lobby.
3. Test surrender and time-limit outcomes: normal immediate result; verify close confirmation still works.
4. Check swordsmen, archers and artillery with the volume enabled. Compare visual release to sound. Check gathering/construction, settings mute and volume, and reconnect. Confirm there are no stale or duplicate collapse effects. Hardware-dependent perceived latency is not guaranteed by JUnit.
5. Reconfirm smooth movement and existing animation quality. Record a short video with audio if alignment or collapse visuals still need refinement.

Do not commit until the Windows Maven build and the two-client smoke test pass. When both Stage11D and this fix are verified, stage the frontend files, resources, test evidence and both stage READMEs; check the staged list before pushing. No server/shared changes are supplied.
