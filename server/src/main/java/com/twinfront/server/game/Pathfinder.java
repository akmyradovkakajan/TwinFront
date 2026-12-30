package com.twinfront.server.game;

import com.twinfront.shared.game.GridCell;
import java.util.*;
import java.util.function.Predicate;

/** 八邻接加权最短路径；攻击、采集及建筑相邻距离仍使用原有规则。 */
public final class Pathfinder {
    private Pathfinder() {}
    public static final double DIAGONAL_COST=Math.sqrt(2.0);
    private static final int[] DX={0,1,0,-1,1,1,-1,-1}, DY={-1,0,1,0,-1,1,1,-1};
    /** 四邻接仅用于建筑周边、资源相邻及既有地图合法性检查。 */
    public static List<GridCell> neighbors(GridCell p){
        return List.of(new GridCell(p.x(),p.y()-1),new GridCell(p.x()+1,p.y()),
                new GridCell(p.x(),p.y()+1),new GridCell(p.x()-1,p.y()));
    }
    /** 八个候选移动邻格；是否合法须经过 canStep 检查。 */
    public static List<GridCell> movementNeighbors(GridCell p){
        var result=new ArrayList<GridCell>(8);
        for(int i=0;i<8;i++)result.add(new GridCell(p.x()+DX[i],p.y()+DY[i]));
        return result;
    }
    public static double stepCost(GridCell a,GridCell b){
        return a.x()!=b.x()&&a.y()!=b.y()?DIAGONAL_COST:1.0;
    }
    public static double octile(GridCell a,GridCell b){
        int dx=Math.abs(a.x()-b.x()),dy=Math.abs(a.y()-b.y());
        return Math.max(dx,dy)+(DIAGONAL_COST-1)*Math.min(dx,dy);
    }
    /** 对角线必须同时满足两侧正交格可通行；规划与实际移动共用该条件。 */
    public static boolean canStep(WorldMap map,GridCell a,GridCell b,Predicate<GridCell> passable){
        if(!map.contains(a)||!map.walkable(b)||!passable.test(b))return false;
        int dx=b.x()-a.x(),dy=b.y()-a.y();
        if(Math.abs(dx)>1||Math.abs(dy)>1||(dx==0&&dy==0))return false;
        if(dx!=0&&dy!=0){
            GridCell x=map.coordinate(a.y()*map.width()+b.x());
            GridCell y=map.coordinate(b.y()*map.width()+a.x());
            return map.walkable(x)&&map.walkable(y)&&passable.test(x)&&passable.test(y);
        }
        return true;
    }
    // The terrain and occupancy predicates are stable throughout a synchronous search.
    // Cache their combined result per cell, only for this search; never reuse after movement.
    private static final class SearchPassability {
        final WorldMap map;
        final Predicate<GridCell> predicate;
        final byte[] known;
        SearchPassability(WorldMap map,Predicate<GridCell> predicate){
            this.map=map;this.predicate=predicate;known=new byte[map.width()*map.height()];
        }
        boolean pass(int i){
            byte state=known[i];
            if(state==0){
                GridCell p=map.coordinate(i);
                state=(byte)(map.walkable(p)&&predicate.test(p)?1:2);
                known[i]=state;
            }
            return state==1;
        }
    }
    private record Node(int index,double g,double f,long deviation){}
    private static long deviation(GridCell start,GridCell end,GridCell p){
        return Math.abs((long)(end.x()-start.x())*(p.y()-start.y())-(long)(end.y()-start.y())*(p.x()-start.x()));
    }
    /** 点目标采用八方向A*；多目标使用同一加权搜索的零启发式（Dijkstra）。 */
    public static List<GridCell> to(WorldMap map,GridCell start,GridCell target,Predicate<GridCell> passable){
        if(!map.contains(start)||!map.walkable(target))return null;
        if(start.equals(target))return List.of();
        if(!passable.test(target))return null;
        // Reject small disconnected target components before searching the entire
        // reachable map from the moving unit. The bounded check is conclusive only
        // if the component is exhausted; otherwise ordinary A* still runs.
        SearchPassability accessible=new SearchPassability(map,passable);
        if(isolatedTarget(map,start,target,accessible))return null;
        return search(map,start,target::equals,target,accessible);
    }
    public static List<GridCell> find(WorldMap map,GridCell start,Predicate<GridCell> goal,Predicate<GridCell> passable){
        return search(map,start,goal,null,new SearchPassability(map,passable));
    }
    /** 按锚点曼哈顿半径、格索引分配目标；移动路径本身采用八方向加权距离。 */
    public static List<GridCell> closest(WorldMap map,GridCell start,GridCell target,
                                         Predicate<GridCell> passable,Predicate<GridCell> eligible){
        return closest(map,start,target,passable,eligible,map.width()+map.height()-2);
    }
    /** 有界目标区；不能退化到远处原地或另一个区域并误报成功。 */
    public static List<GridCell> closest(WorldMap map,GridCell start,GridCell target,
                                         Predicate<GridCell> passable,Predicate<GridCell> eligible,int maxRadius){
        if(!map.contains(target)||!map.contains(start)||maxRadius<0)return null;
        int w=map.width(),h=map.height();
        GridCell best=null;
        for(int r=0;r<=Math.min(maxRadius,w+h-2)&&best==null;r++){
            for(int y=Math.max(0,target.y()-r);y<=Math.min(h-1,target.y()+r)&&best==null;y++){
                int dx=r-Math.abs(y-target.y()),left=target.x()-dx,right=target.x()+dx;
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
        if(best==null)return null;
        var direct=to(map,start,best,passable);
        if(direct!=null)return direct;
        // Reachability does not need a priority queue: every legal diagonal has
        // a legal two-cardinal-step route. Find the nearest reachable candidate
        // with the original radius/index ordering, then run the original
        // zero-heuristic weighted shortest-path search to that exact cell.
        SearchPassability accessible=new SearchPassability(map,passable);
        GridCell reachable=reachableGroupGoal(map,start,target,eligible,maxRadius,accessible);
        return reachable==null?null:search(map,start,reachable::equals,null,accessible);
    }
    private static int index(GridCell p,int w){return p.y()*w+p.x();}
    private static boolean inside(int x,int y,int w,int h){return x>=0&&x<w&&y>=0&&y<h;}
    private static boolean isolatedTarget(WorldMap map,GridCell start,GridCell target,SearchPassability accessible){
        int w=map.width(),h=map.height(),source=index(start,w);
        int[] queue=new int[128];boolean[] visited=new boolean[w*h];
        int dst=index(target,w),head=0,tail=1;queue[0]=dst;visited[dst]=true;
        while(head<tail){
            GridCell p=map.coordinate(queue[head++]);
            for(int d=0;d<4;d++){
                int x=p.x()+DX[d],y=p.y()+DY[d];
                if(!inside(x,y,w,h))continue;
                int j=y*w+x;
                if(j==source)return false; // The initial cell may be blocked; it can step out.
                if(visited[j]||!accessible.pass(j))continue;
                if(tail==queue.length)return false; // Unknown, let A* decide.
                visited[j]=true;queue[tail++]=j;
            }
        }
        return true;
    }
    private static GridCell reachableGroupGoal(WorldMap map,GridCell start,GridCell target,
            Predicate<GridCell> eligible,int maxRadius,SearchPassability accessible){
        int w=map.width(),h=map.height(),size=w*h,source=index(start,w);
        int[] queue=new int[size];boolean[] visited=new boolean[size];
        int head=0,tail=1,best=-1,bestRadius=Integer.MAX_VALUE;
        queue[0]=source;visited[source]=true;
        while(head<tail){
            int i=queue[head++];GridCell p=map.coordinate(i);
            int radius=p.distance(target);
            if(radius<=maxRadius&&(radius<bestRadius||radius==bestRadius&&i<best)
                    &&accessible.pass(i)&&eligible.test(p)){
                best=i;bestRadius=radius;
                if(radius==0)break;
            }
            for(int d=0;d<4;d++){
                int x=p.x()+DX[d],y=p.y()+DY[d];
                if(!inside(x,y,w,h))continue;
                int j=y*w+x;
                if(visited[j]||!accessible.pass(j))continue;
                visited[j]=true;queue[tail++]=j;
            }
        }
        return best<0?null:map.coordinate(best);
    }
    private static List<GridCell> search(WorldMap map,GridCell start,Predicate<GridCell> goal,
            GridCell heuristicTarget,SearchPassability accessible){
        if(!map.contains(start))return null;
        int w=map.width(),h=map.height(),s=start.y()*w+start.x();
        int[] prev=new int[w*h];double[] dist=new double[w*h];Arrays.fill(dist,Double.POSITIVE_INFINITY);
        dist[s]=0;prev[s]=s;
        var queue=new PriorityQueue<Node>(Comparator.comparingDouble(Node::f)
                .thenComparing(Comparator.comparingDouble(Node::g).reversed())
                .thenComparingLong(Node::deviation).thenComparingInt(Node::index));
        queue.add(new Node(s,0,heuristicTarget==null?0:octile(start,heuristicTarget),0));
        int best=-1;
        while(!queue.isEmpty()){
            Node node=queue.remove();int i=node.index();
            if(node.g()!=dist[i])continue;
            GridCell p=map.coordinate(i);
            if(goal!=null&&goal.test(p)){best=i;break;}
            for(int d=0;d<8;d++){
                int x=p.x()+DX[d],y=p.y()+DY[d];
                if(!inside(x,y,w,h))continue;
                int j=y*w+x;
                double g=node.g()+(d<4?1:DIAGONAL_COST);
                if(g+1e-10>=dist[j]||!accessible.pass(j))continue;
                if(d>=4&&(!accessible.pass(p.y()*w+x)||!accessible.pass(y*w+p.x())))continue;
                GridCell next=map.coordinate(j);
                dist[j]=g;prev[j]=i;
                queue.add(new Node(j,g,g+(heuristicTarget==null?0:octile(next,heuristicTarget)),
                        heuristicTarget==null?0:deviation(start,heuristicTarget,next)));
            }
        }
        if(best<0)return null;
        var path=new ArrayList<GridCell>();
        for(int i=best;i!=s;i=prev[i])path.add(map.coordinate(i));
        Collections.reverse(path);
        return path;
    }
}
