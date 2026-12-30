package com.twinfront.shared.model;

import java.util.Objects;

/**
 * Old mutable grid coordinate of the first shared draft. Nothing in shared, server or client uses it any more.
 *
 * @deprecated The single grid-coordinate type of the team is {@link com.twinfront.shared.game.GridCell} (immutable
 *             record used by commands, snapshots, the engine, the wire adapter and the path finder). The
 *             "GridPosition" of the SRS and of the project plan is implemented by GridCell. This class stays only so
 *             that old branches still compile; it can be deleted as soon as the team confirms (open question 3 of
 *             docs/07_Shared_Interface_Agreement.md).
 */
@Deprecated
public class Position {
    public int x;
    public int y;

    public Position() {}

    public Position(int x, int y) { this.x = x; this.y = y; }

    @Override public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Position p)) return false;
        return x == p.x && y == p.y;
    }
    @Override public int hashCode() { return Objects.hash(x, y); }
    @Override public String toString() { return "(" + x + "," + y + ")"; }
}
