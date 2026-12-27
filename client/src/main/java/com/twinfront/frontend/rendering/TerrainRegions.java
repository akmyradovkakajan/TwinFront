package com.twinfront.frontend.rendering;

import java.util.ArrayList;
import java.util.List;

/** Merge equal terrain cells into rectangles for seam-free rendering without altering logical cells. */
public final class TerrainRegions {
    public record Region(String type, int x, int y, int width, int height) {}
    private TerrainRegions() {}
    public static List<Region> of(PreviewMap map) {
        boolean[][] used = new boolean[map.width()][map.height()];
        var result = new ArrayList<Region>();
        for (int y=0; y<map.height(); y++) for (int x=0; x<map.width(); x++) {
            if (used[x][y]) continue;
            String type=map.getTerrain(x,y);
            int w=1, h=1;
            while (x+w<map.width() && !used[x+w][y] && type.equals(map.getTerrain(x+w,y))) w++;
            rows: while (y+h<map.height()) {
                for (int i=x;i<x+w;i++) if (used[i][y+h] || !type.equals(map.getTerrain(i,y+h))) break rows;
                h++;
            }
            for (int i=x;i<x+w;i++) for(int j=y;j<y+h;j++) used[i][j]=true;
            result.add(new Region(type,x,y,w,h));
        }
        return List.copyOf(result);
    }
}
