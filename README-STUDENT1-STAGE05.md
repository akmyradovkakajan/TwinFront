# Lords Of Kings — Student 1 Stage 05: complete neutral art coverage

Client overlay for Stage04 Graphics-Motion. The SRS V1.4 official config, simulation, server, networking, map and costs are unchanged. Continue on your existing feature/frontend branch.

## Windows installation

Close both game windows and stop the old server (Ctrl+C) before a clean Maven build.
Download the Stage05 ZIP and run:

```powershell
cd D:\TwinFront
$stage = "D:\TwinFront-Stage05"
Expand-Archive -Path "$env:USERPROFILE\Downloads\LordsOfKings-Student1-Stage05-All-Entity-Art.zip" -DestinationPath $stage -Force
robocopy "$stage\client" ".\client" /E
Copy-Item "$stage\README-STUDENT1-STAGE05.md" .
mvn clean install
```

Then launch the server in one terminal:
```powershell
java -jar .\server\target\twinfront-server-1.0.0-SNAPSHOT.jar
```

Open two clients in other terminals with `mvn -pl client javafx:run`.
Use the temporary second-window test identity for the guest.

## Included artwork

All 10 allowed faction/unit pairs and 22 allowed faction/building pairs from the shared game configuration have unique transparent neutral PNGs.
- Ottoman units: Worker, Swordsman, Horse Archer, Artillery, Sultan.
- Byzantine units: Worker, Swordsman, Archer, Artillery, Emperor.
- Each faction: Keep, Barracks, Wall, Tower, Stable, Siege Workshop, Blacksmith, Marketplace, Residential House, Gate.
- Ottoman Mosque; Byzantine Church.

These are original generated historical-inspired game sprites, cropped from transparent atlases. Images are not copied from another game. The official gameplay values and priorities remain unchanged. P1/P2 building art is supplied ahead of integration, not a claim that those buildings are already constructible. Old artwork is retained at the legacy paths.

## Visual changes

- With a sprite available for every configured entity, the plain rectangle/man placeholders should no longer appear for these types.
- The ownership marker is placed beneath the sprite. Building marker follows its square logical footprint; unit marker fits cavalry/artillery.
- An unfinished building uses translucent artwork with progress-driven opacity; HP and construction progress indicators remain.
- Temporary neutral unit art mirrors horizontally for left-facing directions. This is visibly clearer while moving, but not a real front/rear directional sprite set. True angle files always take precedence.
- Stage04 movement timing/terrain, Stage03 interactions and every server rule remain unchanged.

## Verification

Headless tests validate all 32 neutral art files against the configuration: PNG decoding, RGBA transparency, dimensions, visible content, no duplicate file payloads. All earlier 16 headless rendering/interaction checks also rerun. Native Windows JavaFX rendering and Maven build are acceptance steps on the user's PC.

Check after building:
1. Construct barracks, wall, tower, stable, siege workshop (as resources and rules allow).
2. Train both faction's allowed combat units from their production buildings. No new gameplay rules are added.
3. Check textures, building sizes, distinct armored soldiers, cavalry and artillery, selection/ownership, HP and construction progress.
4. Try same-faction match; ownership colors must distinguish the players.
5. Rotate Q/E. Neutral building sprites remain single-angle until a true directional set is made. Unit fallback mirrors left/right only.

## Remaining art work

Full 4-view P0 set (88 real images), visual animation frames, minimap, HUD and performance. P1/P2 mechanics must be integrated with Student 2/3 only when supported; do not unlock unsupported actions merely because art exists. Student 4 should verify and publish the agreed asset manifest later; this inventory is not an official protocol version.
