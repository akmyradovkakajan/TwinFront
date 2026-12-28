package com.twinfront.shared.game;

/** 不可变逻辑网格坐标，与渲染无关。 */
public record GridCell(int x, int y) {
    public int distance(GridCell other) {
        return Math.abs(x - other.x) + Math.abs(y - other.y);
    }
}
