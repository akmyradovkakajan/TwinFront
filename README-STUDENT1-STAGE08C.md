# Lords Of Kings — Student 1 Stage08C: realistic four-direction art correction
Replaces the low-poly Stage08B visual art, preserving the original Stage05–07
realistic painterly style, equipment, outfit and faction-specific coloration.
Apply to the integrated feature/frontend after Stage08A (or after Stage08B).

## Included artwork
- Ottoman worker, swordsman, horseArcher, artillery, sultan; Byzantine worker,
  swordsman, archer, artillery, emperor.
- All 10 combinations have 4 distinct viewing directions, authored using the
  original PNG and animation images as image-generation references. These are
  new reference-matched illustrations, not exact mesh reconstructions.
- 40 transparent high-resolution 512×512 ready poses.
- 40 directional 1024×1024 atlases (4×4 256px cells): 8 walk + 8 action per
  view: 640 moving/action frames; 680 cells incl. static ready poses. Four
  orientations: 0 NE, 90 SE, 180 SW, 270 NW. No mirror substitutes.
- Ottoman and Byzantine cannons both include two attached historical crew
  in all provided views, movement and action/handling frames. The cannon
  crew action art shows peaceful handling/maintenance poses; existing client
  visual recoil, muzzle flash and projectile effects remain server-event driven.
  No additional selectable entity or population, no damage/cooldown changes.
- **Limits:** separate realistic breathing and death sheets are not included.
  Ready pose is static, death reuses the matching real sprite with fade/collapse.
  Old low-poly idle/death atlases are explicitly disabled and backed up/removed
  by the installer. The original single-view art and previous neutral atlases
  are left intact as fallbacks. The image-generated frames may have small
  costume, anatomy and scale differences. Visual in-game QA is required.
- Worker gather/build shares a work loop. Map/buildings remain unchanged.

## Install
Close server/client windows, extract ZIP to a new folder, then run its included
Install-Stage08C.ps1 on Windows PowerShell with ProjectRoot D:\TwinFront.
The script checks feature/frontend, backs up each replaced or removed file
outside the repository, copies only this stage's files, and removes only the
80 exact old Stage08B idle/death filenames if present. No git push, no server/
shared changes, no other directories deleted. Keep the backup.

```powershell
cd D:\TwinFront
git status
mvn clean install
```
Then run your existing server and two JavaFX clients. Test NE/SE/SW/NW,
walking, group movement, combat, all worker actions, horses, artillery crew,
recoil and death. Check exact pose sizes and no cartoon sprites. Commit only
after the local build and actual multiplayer run are verified.

## Actual verification
client/docs/stage08c-realistic-preview.jpg: all 40 ready poses.
client/docs/stage08c-atlas-qa.csv: per-direction distinct-frame counts.
client/docs/stage08c-isolated-tests.txt: Java ImageIO validated PNG dimensions,
alpha, clear cell edges and distinct pixels. Frame-binding and 19 previous
presentation-model tests passed with external dependency stubs. LiveGameScreen
Java syntax parsed. Full Windows Maven/JavaFX multiplayer verification pending.
