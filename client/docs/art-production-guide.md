# Student 1 — original art pipeline

This is the art production checklist, not an official asset manifest or completed art claim.
The P0 CSV lists 88 directional frames: 10 faction-specific unit sets and 12 faction-specific
core building sets, four directions each. Additional terrain, resource, HUD and optional assets
are separate. All 88 directional rows are currently missing in this baseline.

## Style and rendering contract

Original hand-painted / realistic 2.5D medieval isometric style, Ottoman warm stone,
red faction accents and Ottoman architectural forms; Byzantine brick/stone, blue-gold
accents and period armor. Player ownership is independently encoded by slot rings;
same-faction matches must not recolor the faction identity itself. No imported commercial game
sprites unless the team has authorization.

Use the same orthographic camera (2:1 ground diamond, about 30 degree elevation),
same lighting and scale across all objects. Blender is recommended for the four views.
Units: transparent RGBA PNG, feet at bottom center, consistent relative scale. Separate
models for Worker, Swordsman, HorseArcher/Archer, Artillery, Sultan/Emperor. For buildings
render camera views 0/90/180/270 with the full footprint in frame, no extra ground canvas.
Core building types: Keep, Barracks, Wall, Tower, Stable, SiegeWorkshop.
Use 256px unit images and 512px building images as initial production targets;
choose larger for particularly tall sprites if needed. No huge transparent margins.
Camera map orientation determines buildings' views. Unit asset direction is the
screen-facing direction after world-facing + camera rotation: _0 NE, _90 SE,
_180 SW, _270 NW. Verify the four directions in the actual game.

Use the exact camelCase path names in the CSV. Do not rename to lowercase indiscriminately.
Static PNG fallback is named type.png; directional files type_0.png, type_90.png, etc.
World terrain is still 64x32 logical tiles, and its logical config must not be changed
for aesthetics. Plan: seamless grass/dirt, farm, woodland, rock, water and bridge textures;
resource tree/wood, stone, gold, iron, food sprites and HUD icons.

## Current actual files (Stage05)
 
- Stage04 supplies six active terrain textures, spare soil, resources, both Keeps,
  faction Workers and the Sultan/Emperor.
- Stage05 supplies all remaining 6 allowed faction-specific unit images and
  20 additional/revised faction building images, so all 32 configured faction/type
  pairs now have a single-view transparent PNG.
- The old user-provided art is preserved as the original WebP and/or legacy PNG.
  Newly generated original illustrations are historic-inspired; exact period accuracy
  and course AI disclosure should be independently reviewed by the team.
- The 88 required P0 directional rows are still genuinely missing. A mirrored neutral
  fallback is used for screen-left units only, not counted as a real angle.
- No official manifest version is invented; the server still runs its existing
  graphics/protocol version and rule baseline. See art-inventory-stage05.csv.

## Workflow for the remaining art
1. Collect the original art files or source Blender models. Create a neutral asset review
   sheet with object name, faction, footprint and shared scale.
2. Produce four correct angles per set. Do not simply duplicate or mirror one view.
3. Check alpha channel, anchors, dimensions, naming, directions, ownership marker and
   zoom readability in JavaFX.
4. After core P0 art completes, Student 4 can finalize the source/author/license/version
   manifest and Student 3 can enforce its agreed version during loading.
5. Only after P0, add suitable idle/move/attack/death and worker gather/build frames (P1),
   sound effects, richer decorative terrains, and final texture optimization.
