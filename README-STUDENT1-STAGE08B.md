# Lords Of Kings — Student 1 Stage 08B: four-direction unit artwork
Date: 2026-12-28. Apply after the successful Stage08A patch, on feature/frontend (baseline 727c33bcc0bbb9c1494bf98156802082042b4ca8).

## Package
- 10 unit/faction combinations. Ottoman: worker, swordsman, horseArcher, artillery, sultan. Byzantine: worker, swordsman, archer, artillery, emperor.
- 4 independently rendered directions per unit: NE 0°, SE 90°, SW 180°, NW 270°. True geometry, no mirrored substitute.
- 40 static aligned idle images; 40 idle atlases (four distinct, subtle breathing poses); 40 walk/action atlases (eight walk and eight attack/work); 40 death atlases (eight rendered death poses incl. terminal hold). 160 files, 1160 sprite cells including the separate static base images.
- 256×256 RGBA cells. Common per-type scale and stable grid pivot across actions/directions. Cannon crew layout has additional ground clearance. Walk, attack/worker work and death use the existing presentation-only timing and events from Stage08A; idle is a new slow loop.
- The two artillery types each have two attached gunners; wheel rotation, handling/ramrod motion, recoil. Crews are part of the sprite; not independent entities, selectable units or population.
- New assets have a stylized physically modeled miniature look, rather than the older painterly art. Ottoman-specific headwear, red/gold and brass; Byzantine blue/metal armor, purple/gold commander and gray-metal cannon. Historical inspiration, not a historical reconstruction.
- New directional assets are preferred; the older neutral assets remain fallback. Worker gather/build uses one shared work loop for now. Death of cannon uses a ruined/tilted carriage and the crew sprite fades with the entity.
- Only client code/resources. No shared, protocol, server, map data, gameplay speed or balance changes. Existing building/wall orientation work is not included.

## Install on Windows
1. Ensure feature/frontend and Stage08A are active in D:\TwinFront; close the game. Back up or commit your current changes before replacing the four listed client files.
2. Extract this ZIP. Its root contains client/ and this README. Copy the client folder recursively into D:\TwinFront with file replacement; keep other files. Do not use robocopy /MIR. 
3. Run `mvn clean install` in D:\TwinFront (Java 21).
4. Start the existing server and two client windows exactly as in your previously working multiplayer setup. Verify the directional cells and both factions. Check Q/E camera turns, walking, stopping, gathering/building, combat, death, mounted archer and artillery with two crew. Test same-faction rooms as well.
5. Commit only after Windows tests succeed: `git add client README-STUDENT1-STAGE08B.md`, `git diff --cached --stat`, `git commit -m "feat: add four-direction animated unit sprites and artillery crews"`, `git push origin feature/frontend`.

## Evidence and limits
- client/docs/stage08b-four-direction-preview.jpg shows all four rendered idle views.
- client/docs/stage08b-atlas-qa.csv records actual per-direction distinct frame counts and dimensions.
- client/docs/stage08b-isolated-tests.txt contains actual Java21 checks. The PNG check decodes every file with Java ImageIO, verifies real transparency, cell boundary clearance and distinct frames. 19 previous animation/motion tests reused with external dependency stubs; full Maven/JUnit, JavaFX game running and two-player visual verification must be performed on the user's Windows computer. No FPS or final P0 acceptance claim.
- client/docs/art-source/ contains optional Blender and packing scripts.
