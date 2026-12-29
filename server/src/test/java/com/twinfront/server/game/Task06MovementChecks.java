package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import java.util.*;
import java.util.stream.LongStream;
import static com.twinfront.server.game.Task56Support.*;
import static com.twinfront.shared.game.CommandResult.Code.*;

/** FR-037、FR-043：四邻接、动态占位、群体移动专项测试。 */
public final class Task06MovementChecks {
    static void shortestPathAgainstDijkstra()throws Exception{
        var m=new WorldMap(map());var random=new Random(56);
        for(int i=0;i<60;i++){
            var a=p(random.nextInt(160),random.nextInt(160));var b=p(random.nextInt(160),random.nextInt(160));
            if(!m.walkable(a)||!m.walkable(b))continue;
            double d=referenceDistance(m,a,b);var path=Pathfinder.to(m,a,b,c->true);
            eq(!Double.isFinite(d),path==null);if(path==null)continue;
            close(d,pathCost(a,path));assertLegal(m,a,b,path);
            eq(path,Pathfinder.to(m,a,b,c->true));
        }
    }
    private static void close(double expected,double actual){require(Math.abs(expected-actual)<1e-7,"Expected "+expected+" actual "+actual);}
    private static double pathCost(GridCell a,List<GridCell> path){
        double sum=0;for(var n:path){sum+=a.x()!=n.x()&&a.y()!=n.y()?Math.sqrt(2):1;a=n;}return sum;
    }
    private static void assertLegal(WorldMap m,GridCell a,GridCell b,List<GridCell> path){
        require(path!=null,"Missing path");for(var n:path){
            int dx=Math.abs(n.x()-a.x()),dy=Math.abs(n.y()-a.y());require(Math.max(dx,dy)==1&&m.walkable(n),"Illegal step");
            if(dx==1&&dy==1)require(m.walkable(p(n.x(),a.y()))&&m.walkable(p(a.x(),n.y())),"Corner cutting");a=n;
        }eq(b,a);
    }
    /** 独立Dijkstra基准，使用独立的邻格及边角计算。 */
    private static double referenceDistance(WorldMap m,GridCell a,GridCell b){
        record Step(GridCell p,double d){}
        var q=new PriorityQueue<Step>(Comparator.comparingDouble(Step::d));var dist=new HashMap<GridCell,Double>();
        q.add(new Step(a,0));dist.put(a,0.0);
        while(!q.isEmpty()){
            var s=q.remove();var c=s.p();if(s.d()!=dist.get(c))continue;if(c.equals(b))return s.d();
            for(int dx=-1;dx<=1;dx++)for(int dy=-1;dy<=1;dy++){
                if(dx==0&&dy==0)continue;var n=p(c.x()+dx,c.y()+dy);if(!m.walkable(n))continue;
                if(dx!=0&&dy!=0&&(!m.walkable(p(n.x(),c.y()))||!m.walkable(p(c.x(),n.y()))))continue;
                double d=s.d()+(dx!=0&&dy!=0?Math.sqrt(2):1);
                if(d<dist.getOrDefault(n,Double.POSITIVE_INFINITY)-1e-10){dist.put(n,d);q.add(new Step(n,d));}
            }
        }return Double.POSITIVE_INFINITY;
    }
    static void diagonalOpenGround()throws Exception{
        // Use the dedicated deterministic pathfinding fixture, not a particular live map layout.
        var fixture=new MapConfig();
        fixture.width=160;fixture.height=160;fixture.terrain=List.of();fixture.resources=List.of();
        var m=new WorldMap(fixture);
        for(int y=30;y<=45;y++)for(int x=30;x<=45;x++)require(m.walkable(p(x,y)),"Test area blocked");
        for(var ends:List.of(List.of(p(30,30),p(45,45)),List.of(p(45,45),p(30,30)),
                List.of(p(30,45),p(45,30)),List.of(p(45,30),p(30,45)),List.of(p(30,30),p(40,45)))){
            var a=ends.getFirst();var b=ends.getLast();var path=Pathfinder.to(m,a,b,c->true);assertLegal(m,a,b,path);
            int dx=Math.abs(a.x()-b.x()),dy=Math.abs(a.y()-b.y());
            eq(Math.max(dx,dy),path.size());close(Math.abs(dx-dy)+Math.min(dx,dy)*Math.sqrt(2),pathCost(a,path));
            close(pathCost(a,path),pathCost(a,Pathfinder.find(m,a,b::equals,c->true)));
            eq(path,Pathfinder.closest(m,a,b,c->true,c->true));
        }
        var a=p(30,30);var b=p(45,45);var path=Pathfinder.find(m,a,c->c.distance(b)<=1,c->true);
        eq(1,path.getLast().distance(b));close(14*Math.sqrt(2)+1,pathCost(a,path));
    }
    static void cornerBlocking()throws Exception{
        var m=new WorldMap(map());var a=p(40,40);var b=p(41,41);
        require(Pathfinder.canStep(m,a,b,c->true),"Open diagonal rejected");
        for(var side:List.of(p(41,40),p(40,41))){
            require(!Pathfinder.canStep(m,a,b,c->!c.equals(side)),"Diagonal through occupied side");
            var path=Pathfinder.to(m,a,b,c->!c.equals(side));close(2,pathCost(a,path));require(!path.contains(side),"Crossed blocker");
        }
        // 实际世界静态岩石与新增建筑的边角同样不可穿越。
        var rock=new WorldMap(map());require(!Pathfinder.canStep(rock,p(19,20),p(20,19),c->true),"Rock corner cutting");
        var g=game();long w=worker(g),w2=workers(g,A).getLast().unitId();
        ok(g.execute(A,GameCommand.move(w,p(13,11))));build(g,w2,BuildingType.WALL,p(11,8));
        var prev=unit(g,w).position();for(int i=0;i<300&&unit(g,w).state()!=UnitState.IDLE;i++){
            g.advanceTick();var n=unit(g,w).position();if(!n.equals(prev)){
                require(!n.equals(p(11,8)),"Crossed wall");
                if(n.x()!=prev.x()&&n.y()!=prev.y())require(!p(n.x(),prev.y()).equals(p(11,8))&&!p(prev.x(),n.y()).equals(p(11,8)),"Cut wall corner");
            }prev=n;
        }eq(p(13,11),unit(g,w).position());
    }
    static void diagonalSpeedAndFacing()throws Exception{
        var g=game();long w=worker(g);ok(g.execute(A,GameCommand.move(w,p(40,40))));idle(g,w);
        for(int[] d:List.of(new int[]{0,-1},new int[]{1,-1},new int[]{1,0},new int[]{1,1},new int[]{0,1},new int[]{-1,1},new int[]{-1,0},new int[]{-1,-1})){
            var a=unit(g,w).position();var b=p(a.x()+d[0],a.y()+d[1]);
            ok(g.execute(A,GameCommand.move(w,b)));int expected=d[0]!=0&&d[1]!=0?15:10;
            ticks(g,expected-1);eq(a,unit(g,w).position());ticks(g,1);eq(b,unit(g,w).position());
            eq(d[0]>0?Facing.EAST:d[0]<0?Facing.WEST:d[1]>0?Facing.SOUTH:Facing.NORTH,unit(g,w).facing());
        }
        var a=unit(g,w).position();var b=p(a.x()+10,a.y()+10);ok(g.execute(A,GameCommand.move(w,b)));
        ticks(g,141);eq(p(a.x()+9,a.y()+9),unit(g,w).position());ticks(g,1);eq(b,unit(g,w).position());
    }
    static void isolatedGroupReturnsNoPath()throws Exception{
        var m=map();var start=p(40,40);m.initialUnits.getFirst().x=40;m.initialUnits.getFirst().y=40;
        for(var n:Pathfinder.neighbors(start)){var area=new MapConfig.TerrainArea();area.x=n.x();area.y=n.y();area.w=area.h=1;area.type="rock";m.terrain.add(area);}
        var g=game(funded(),m);long w=worker(g),other=workers(g,A).getLast().unitId();var before=unit(g,w);
        reject(g,A,GameCommand.move(w,p(15,12)),NO_PATH);
        var results=g.moveGroup(A,List.of(w,other),p(15,12));eq(NO_PATH,results.get(w).code());ok(results.get(other));eq(before,unit(g,w));idle(g,other);eq(p(15,12),unit(g,other).position());
        eq(NO_PATH,g.moveGroup(A,List.of(w),p(41,41)).get(w).code());eq(before,unit(g,w));
        ok(g.moveGroup(A,List.of(w),start).get(w)); // 已经处于明确指定的目标格，不要求移动。
    }
    static void noPathAndBoundary()throws Exception{
        var g=game();long w=worker(g);
        for(var pos:List.of(p(-1,0),p(160,0),p(30,30),p(20,20),p(7,7),p(12,6),p(8,10)))reject(g,A,GameCommand.move(w,pos),INVALID_POSITION);
        var m=new WorldMap(map());var start=p(10,8);var target=p(15,8);
        eq(null,Pathfinder.to(m,start,target,c->!Pathfinder.neighbors(start).contains(c)));
        eq(List.of(),Pathfinder.to(m,start,start,c->true));
        eq(null,Pathfinder.to(m,start,p(160,0),c->true));
    }
    static void exactSpeedAndFacing()throws Exception{
        var g=game();long w=worker(g);ok(g.execute(A,GameCommand.move(w,p(13,8))));
        ticks(g,9);eq(p(10,8),unit(g,w).position());ticks(g,1);eq(p(11,8),unit(g,w).position());eq(Facing.EAST,unit(g,w).facing());
        ticks(g,20);eq(p(13,8),unit(g,w).position());eq(UnitState.IDLE,unit(g,w).state());
        ok(g.execute(A,GameCommand.move(w,p(13,5))));ticks(g,10);eq(Facing.NORTH,unit(g,w).facing());ok(g.execute(A,GameCommand.stop(w)));
        var pos=unit(g,w).position();ticks(g,100);eq(pos,unit(g,w).position());
    }
    static void dynamicBuildingReplan()throws Exception{
        var g=game();long w=worker(g),w2=workers(g,A).getLast().unitId();ok(g.execute(A,GameCommand.move(w,p(15,8))));
        build(g,w2,BuildingType.WALL,p(12,8));var previous=unit(g,w).position();boolean detour=false;
        for(int i=0;i<300&&unit(g,w).state()!=UnitState.IDLE;i++){
            g.advanceTick();var pos=unit(g,w).position();require(Math.max(Math.abs(previous.x()-pos.x()),Math.abs(previous.y()-pos.y()))<=1,"Teleport");require(!pos.equals(p(12,8)),"Crossed wall");if(pos.y()!=8)detour=true;previous=pos;
        }
        require(detour,"Expected detour");eq(p(15,8),unit(g,w).position());
    }
    static void blockedDestinationWaitAndResume()throws Exception{
        var g=game();long w=worker(g),w2=workers(g,A).getLast().unitId();ok(g.execute(A,GameCommand.move(w,p(13,8))));
        long id=build(g,w2,BuildingType.GATE,p(13,8));idle(g,w2);ticks(g,30);
        require(!unit(g,w).position().equals(p(13,8)),"Crossed closed gate");eq(UnitState.MOVING,unit(g,w).state());
        ok(g.execute(A,GameCommand.gate(id,true)));idle(g,w);eq(p(13,8),unit(g,w).position());
    }
    static void reservationsAndStop()throws Exception{
        var g=game();long w=worker(g),w2=workers(g,A).getLast().unitId();ok(g.execute(A,GameCommand.move(w,p(15,8))));
        reject(g,A,GameCommand.move(w2,p(15,8)),INVALID_POSITION);
        ok(g.execute(A,GameCommand.stop(w)));ok(g.execute(A,GameCommand.move(w2,p(15,8))));idle(g,w2);eq(p(15,8),unit(g,w2).position());
    }
    static void mixedOwnershipAndDeterminism()throws Exception{
        var a=game();var b=game();long w=worker(a),w2=workers(a,A).getLast().unitId(),enemy=workers(a,B).getFirst().unitId();
        var ids=List.of(w2,enemy,w,Long.MAX_VALUE,w);var target=p(15,8);
        var r=a.moveGroup(A,ids,target);var reversed=new ArrayList<>(ids);Collections.reverse(reversed);
        eq(r,b.moveGroup(A,reversed,target));eq(a.snapshot(),b.snapshot());eq(4,r.size());eq(NOT_OWNER,r.get(enemy).code());eq(BAD_REQUEST,r.get(Long.MAX_VALUE).code());
        require(r.get(w).accepted()&&r.get(w2).accepted(),"Workers rejected");
        require(!unit(a,w).destination().equals(unit(a,w2).destination()),"Overlapping goals");
        idle(a,w);idle(a,w2);require(!unit(a,w).position().equals(unit(a,w2).position()),"Overlapping units");
    }
    static void closestOnBlockedCell()throws Exception{
        var g=game();long w=worker(g),w2=workers(g,A).getLast().unitId();
        var results=g.moveGroup(A,List.of(w,w2),p(7,7));require(results.values().stream().allMatch(CommandResult::accepted),"Group rejected");
        var a=unit(g,w).destination();var b=unit(g,w2).destination();require(a!=null&&b!=null&&!a.equals(b),"Invalid assignment");
        eq(1,a.distance(p(7,7)));eq(1,b.distance(p(7,7)));idle(g,w);idle(g,w2);
    }
    static void capAndInvalidTarget()throws Exception{
        var g=game();var snap=g.snapshot();var ids=LongStream.rangeClosed(1,201).boxed().toList();
        var results=g.moveGroup(A,ids,p(15,8));eq(201,results.size());require(results.values().stream().allMatch(r->r.code()==BAD_REQUEST),"Group too large accepted");eq(snap,g.snapshot());
        var r=g.moveGroup(A,List.of(worker(g),workers(g,A).getLast().unitId()),p(160,0));require(r.values().stream().allMatch(v->v.code()==INVALID_POSITION),"Invalid coordinate accepted");eq(snap,g.snapshot());
        eq(200,g.moveGroup(A,ids.subList(0,200),p(160,0)).size());
    }
    static void fiftyUnitsNoOverlap()throws Exception{largeGroup(50);}
    static void hundredUnitsNoOverlap()throws Exception{largeGroup(100);}
    static void twoHundredUnitsNoOverlap()throws Exception{largeGroup(200);}
    private static void largeGroup(int size)throws Exception{
        var c=funded();c.units.get("worker").trainingTimeSeconds=1;
        // 100及200人极限场景加速搭建测试队形；50人场景使用正式移动速度。
        if(size>=100){c.units.get("worker").moveSpeed=20;c.units.get("sultan").moveSpeed=20;}
        var g=game(c,map());
        long keep=g.snapshot().buildings().stream().filter(b->b.ownerPlayerId().equals(A)).findFirst().orElseThrow().buildingId();
        // 缩短测试训练时间只用于构造指定数量的存活单位；正式配置不修改。
        for(int i=0;i<size-3;i++){
            var old=units(g,A).stream().map(Unit::unitId).toList();ok(g.execute(A,GameCommand.train(keep,UnitType.WORKER)));ticks(g,20);
            var u=units(g,A).stream().filter(x->!old.contains(x.unitId())).findFirst().orElseThrow();
            ok(g.execute(A,GameCommand.move(u.unitId(),p(35+i%20,3+i/20))));
            // 避免出生格与训练队列的干扰，所有单位先到达各自初始测试位置。
            idle(g,u.unitId());
        }
        var ids=units(g,A).stream().map(Unit::unitId).toList();eq(size,ids.size());
        long start=System.nanoTime();var results=g.moveGroup(A,ids,p(60,25));double ms=(System.nanoTime()-start)/1e6;
        eq(size,results.size());require(results.values().stream().allMatch(CommandResult::accepted),"Group order rejection");
        var goals=units(g,A).stream().map(u->u.destination()==null?u.position():u.destination()).toList();eq((long)size,goals.stream().distinct().count());
        for(int i=0;i<1800;i++){
            g.advanceTick();var us=units(g,A);eq((long)size,us.stream().map(Unit::position).distinct().count());
            if(us.stream().allMatch(u->u.state()==UnitState.IDLE)){require(us.stream().allMatch(u->u.position().distance(p(60,25))<=25),"Group too far from target");System.out.printf(Locale.ROOT,"%d units: command %.3f ms; arrived after %d ticks%n",size,ms,i+1);return;}
        }
        System.out.println(units(g,A).stream().filter(u->u.state()!=UnitState.IDLE).map(u->u.unitId()+":"+u.position()+"->"+u.destination()).toList());throw new AssertionError("Group did not converge");
    }
    public static void main(String[] args)throws Exception{
        var tests=new LinkedHashMap<String,Check>();tests.put("shortestPathAgainstDijkstra",Task06MovementChecks::shortestPathAgainstDijkstra);
        tests.put("diagonalOpenGround",Task06MovementChecks::diagonalOpenGround);tests.put("cornerBlocking",Task06MovementChecks::cornerBlocking);tests.put("diagonalSpeedAndFacing",Task06MovementChecks::diagonalSpeedAndFacing);tests.put("isolatedGroupReturnsNoPath",Task06MovementChecks::isolatedGroupReturnsNoPath);tests.put("noPathAndBoundary",Task06MovementChecks::noPathAndBoundary);tests.put("exactSpeedAndFacing",Task06MovementChecks::exactSpeedAndFacing);
        tests.put("dynamicBuildingReplan",Task06MovementChecks::dynamicBuildingReplan);tests.put("blockedDestinationWaitAndResume",Task06MovementChecks::blockedDestinationWaitAndResume);
        tests.put("reservationsAndStop",Task06MovementChecks::reservationsAndStop);tests.put("mixedOwnershipAndDeterminism",Task06MovementChecks::mixedOwnershipAndDeterminism);
        tests.put("closestOnBlockedCell",Task06MovementChecks::closestOnBlockedCell);tests.put("capAndInvalidTarget",Task06MovementChecks::capAndInvalidTarget);
        tests.put("fiftyUnitsNoOverlap",Task06MovementChecks::fiftyUnitsNoOverlap);tests.put("hundredUnitsNoOverlap",Task06MovementChecks::hundredUnitsNoOverlap);tests.put("twoHundredUnitsNoOverlap",Task06MovementChecks::twoHundredUnitsNoOverlap);run("Task06",tests);
    }
}
