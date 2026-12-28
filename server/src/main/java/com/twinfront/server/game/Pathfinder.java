package com.twinfront.server.game;

import com.twinfront.shared.game.GridCell;
import java.util.*;
import java.util.function.Predicate;

/** 四邻接确定性广度优先搜索，求等权最短路径，等效于等权 A*。 */
public final class Pathfinder {
    private Pathfinder() {}
    public static List<GridCell> neighbors(GridCell p) {
        return List.of(new GridCell(p.x(),p.y()-1),new GridCell(p.x()+1,p.y()),
                       new GridCell(p.x(),p.y()+1),new GridCell(p.x()-1,p.y()));
    }
    /** 路径不含起点但包含终点；已到达时返回空路径，不可达时返回 null。 */
    public static List<GridCell> find(WorldMap map, GridCell start, Predicate<GridCell> goal,
                                      Predicate<GridCell> passable) {
        return search(map,start,goal,passable,null,null);
    }
    /** 选择最近的合法可达群体目标格，距离相同时依次按 y、x 排序。 */
    public static List<GridCell> closest(WorldMap map,GridCell start,GridCell target,
                                         Predicate<GridCell> passable,Predicate<GridCell> eligible){
        if(!map.contains(target)||!map.contains(start))return null;
        // 优先选择几何距离最近的合法可通行格，通常该格可达；
        // 采用有界最短路径搜索，避免为每个群体成员遍历整张地图。
        // 若最近候选格位于不连通区域，则回退至完整的广度优先搜索。
        GridCell best=null;
        int w=map.width(),h=map.height();
        for(int radius=0;radius<w+h-1&&best==null;radius++){
            for(int y=Math.max(0,target.y()-radius);y<=Math.min(h-1,target.y()+radius)&&best==null;y++){
                int dx=radius-Math.abs(y-target.y());
                int left=target.x()-dx,right=target.x()+dx;
                if(left>=0&&left<w){
                    GridCell p=map.coordinate(y*w+left);
                    if(map.walkable(p)&&passable.test(p)&&eligible.test(p))best=p;
                }
                if(best==null&&right!=left&&right>=0&&right<w){
                    GridCell p=map.coordinate(y*w+right);
                    if(map.walkable(p)&&passable.test(p)&&eligible.test(p))best=p;
                }
            }
        }
        if(best!=null){
            List<GridCell> direct=find(map,start,best::equals,passable);
            if(direct!=null)return direct;
        }
        return search(map,start,null,passable,target,eligible);
    }
    private static List<GridCell> search(WorldMap map,GridCell start,Predicate<GridCell> goal,
                                         Predicate<GridCell> passable,GridCell target,Predicate<GridCell> eligible){
        if(!map.contains(start))return null;
        int w=map.width(),h=map.height(),s=start.y()*w+start.x();
        int[] prev=new int[w*h];Arrays.fill(prev,-1);prev[s]=s;
        int[] q=new int[w*h];int head=0,tail=0;q[tail++]=s;
        int best=-1,bestDist=Integer.MAX_VALUE;
        while(head<tail){
            int i=q[head++];GridCell p=map.coordinate(i);
            if(goal!=null){
                if(goal.test(p)){best=i;break;}
            }else if(eligible.test(p)){
                int d=p.distance(target);
                if(d<bestDist||(d==bestDist&&i<best)){best=i;bestDist=d;}
                if(d==0)break;
            }
            int x=p.x(),y=p.y();
            // 按北、东、南、西顺序搜索，复用不可变地图坐标，避免逐边分配对象。
            for(int d=0;d<4;d++){
                int j=switch(d){
                    case 0 -> y>0?i-w:-1;
                    case 1 -> x<w-1?i+1:-1;
                    case 2 -> y<h-1?i+w:-1;
                    default -> x>0?i-1:-1;
                };
                if(j<0||prev[j]!=-1)continue;
                GridCell n=map.coordinate(j);
                if(!map.walkable(n)||!passable.test(n))continue;
                prev[j]=i;q[tail++]=j;
            }
        }
        if(best<0)return null;
        List<GridCell> path=new ArrayList<>();
        for(int i=best;i!=s;i=prev[i])path.add(map.coordinate(i));
        Collections.reverse(path);return path;
    }
}
