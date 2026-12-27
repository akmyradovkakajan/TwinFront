# Stage 02 visual polish — Lords Of Kings

Apply ONLY after Stage 02 LiveMultiplayer has already been installed.
Merge the included client folder into your existing D:\TwinFront\client.
This patch contains frontend source/test files only. Do not replace server/shared.

- Grid strokes and alternating checkerboard colors removed in both live and offline views.
- Equal terrain cells are merged into continuous opaque regions; the original logical map,
  coordinates, walkability, ownership, camera and picking remain unchanged.
- A selected cell is still outlined. Final detailed textures and proper directional sprites are
  a separate art task. This patch uses plain terrain colors, not final graphic assets.
- Adjacent positions from complete authoritative snapshots are interpolated over 100ms
  (render only, no prediction). This reduces visual jumps; it does not increase server speed.
  Missed snapshots/multiple-cell jumps snap to authority instead of inventing a route.
- Unit selection follows interpolated position; the actual command/owner/entity ID remains authoritative.
- Rendering-model tests (5) passed in Java 21 against the team classes, including exact terrain
  coverage, interpolation boundaries, old frames, snapshot gaps and removed entities.
- Full JavaFX compilation and visual/two-client regression must still be verified on Windows:
  `mvn clean install`, start local server and two JavaFX clients as in Stage02.

## Remaining balance and pathfinding issue (team decision)

SRS V1.4 FR-043 and DR-02 mandate four-neighbor movement, Manhattan distance and
A* or equivalent shortest path. The current deterministic four-neighbor BFS is consistent
with that baseline and can select L-shaped equal-cost shortest paths in an open area.
The current configured speeds (cells per second) are Worker 2, Swordsman 2, Archer 2,
HorseArcher 3, Artillery 1, Sultan 2, Emperor 2.

If the team lead approves, propose eight-neighbor A* with diagonal cost sqrt(2),
no corner cutting, dynamic obstacle replanning, and a first balance trial at speeds
4, 4, 4, 6, 2, 4, 4 respectively. Maintain authoritative collision/ownership checks
and do not change attack/range rules implicitly. Student 2 implements/benchmarks routing;
Student 4 updates and validates baseline config after agreement; Student 3 verifies
network/facing compatibility; Student 1 updates facing sprites and interpolation accordingly.
Update SRS and design/test docs before considering this a requirement change.
No server/shared or balance change is included in this patch.
