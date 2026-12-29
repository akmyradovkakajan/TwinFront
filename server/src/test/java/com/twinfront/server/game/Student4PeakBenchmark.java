package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.model.*;
import com.twinfront.shared.protocol.*;
import java.util.*;
import java.util.concurrent.locks.LockSupport;

/** Test-only 400-unit / 160x160 synthetic engine load. NOT a GUI or cloud acceptance run. */
public final class Student4PeakBenchmark {
    private static final String A="benchmark-A",B="benchmark-B";
    private static final long PERIOD=50_000_000L;
    private static void require(boolean condition,String message){if(!condition)throw new IllegalStateException(message);}
    private static void ok(CommandResult result){require(result.accepted(),result.toString());}
    private static List<GameSnapshot.Unit> units(GameEngine g,String owner){
        return g.snapshot().units().stream().filter(u->owner.equals(u.ownerPlayerId())).toList();
    }
    private static void ticks(GameEngine g,int n){for(int i=0;i<n;i++)g.advanceTick();}
    private static List<GridCell> targets(MapConfig map){
        WorldMap w=new WorldMap(map);Set<GridCell> blocked=new HashSet<>();
        for(var r:map.resources)blocked.add(new GridCell(r.x,r.y));
        ArrayList<GridCell> result=new ArrayList<>();
        for(int x=3;x<=32;x++)for(int y=3;y<=32;y++){
            GridCell p=new GridCell(x,y),m=new GridCell(159-x,159-y);
            if(Math.max(Math.abs(x-17),Math.abs(y-17))<=6)continue;
            if(w.walkable(p)&&w.walkable(m)&&!blocked.contains(p)&&!blocked.contains(m))result.add(p);
        }
        result.sort(Comparator.<GridCell>comparingInt(p->Math.abs(p.x()-17)+Math.abs(p.y()-17)).reversed()
                .thenComparingInt(GridCell::x).thenComparingInt(GridCell::y));
        require(result.size()>=197,"Not enough staging cells");
        return result;
    }
    public static void main(String[] args)throws Exception{
        int cycles=args.length==0?1200:Integer.parseInt(args[0]);
        require(cycles>=20&&cycles<=1200,"cycles must be 20..1200");
        var metadata=OfficialMatchMetadata.loadDefault();
        var cfg=ConfigLoader.loadGameConfigFromResource(OfficialMatchMetadata.BALANCE_RESOURCE);
        // Test-only economy and training time for fixture setup; never write configuration.
        cfg.startingResources.put("food",100000);cfg.units.get("worker").trainingTimeSeconds=1;
        var map=ConfigLoader.loadMapFromResource(OfficialMatchMetadata.MAP_RESOURCE);
        var g=new GameEngine("student4-peak",cfg,map,metadata.mapHash(),
                new GameEngine.PlayerSpec(A,1,FactionType.OTTOMAN),new GameEngine.PlayerSpec(B,2,FactionType.BYZANTINE));
        var cells=targets(map);long ka=g.snapshot().buildings().getFirst().buildingId(),kb=g.snapshot().buildings().getLast().buildingId();
        System.out.printf("Java=%s, CPU threads=%d, heap max=%d, map=%s (%dx%d)%n",System.getProperty("java.version"),
                Runtime.getRuntime().availableProcessors(),Runtime.getRuntime().maxMemory(),map.version,map.width,map.height);
        System.out.println("Fixture: 197 trained workers/player; 2 initial workers and 1 commander/player; synthetic food and 1-second training.");
        for(int i=0;i<197;i++){
            ok(g.execute(A,GameCommand.train(ka,UnitType.WORKER)));
            ok(g.execute(B,GameCommand.train(kb,UnitType.WORKER)));
            ticks(g,40);
            var a=units(g,A);var b=units(g,B);
            require(a.size()==i+4&&b.size()==i+4,"Fixture spawn blocked at "+i);
            GridCell p=cells.get(i);
            ok(g.execute(A,GameCommand.move(a.getLast().unitId(),p)));
            ok(g.execute(B,GameCommand.move(b.getLast().unitId(),new GridCell(159-p.x(),159-p.y()))));
            ticks(g,40);
            if((i+1)%50==0)System.out.println("Trained "+(i+1)+" per player");
        }
        ticks(g,400);
        require(g.snapshot().units().size()==400,"Expected 400 live units");
        // Measure genuine engine ticks and wire JSON serialization. Exercise bounded group orders.
        GameWireAdapter adapter=new GameWireAdapter(metadata);
        long[] samples=new long[cycles];int snapshots=0,misses=0,accepted=0,rejected=0,largest=0,totalGroupCommands=0;
        long start=System.nanoTime();
        for(int i=0;i<cycles;i++){
            long t=System.nanoTime();
            if(i%200==0){
                int x=(i/200)%2==0?36:38;
                for(String owner:List.of(A,B)){
                    var ids=units(g,owner).stream().filter(u->u.type()==UnitType.WORKER).limit(25).map(GameSnapshot.Unit::unitId).toList();
                    var target=owner.equals(A)?new GridCell(x,32):new GridCell(159-x,127);
                    var results=g.moveGroup(owner,ids,target);totalGroupCommands++;
                    for(var r:results.values())if(r.accepted())accepted++;else rejected++;
                }
            }
            var u=g.advanceTick();
            if(u.snapshot()!=null){
                require(u.snapshot().units().size()==400,"Peak population changed");
                require(u.snapshot().outcome()==null,"Fixture ended");
                var bytes=Frames.JSON.writeValueAsBytes(adapter.snapshotData(u.snapshot()));
                largest=Math.max(largest,bytes.length);snapshots++;
            }
            samples[i]=System.nanoTime()-t;
            long next=start+(i+1)*PERIOD;if(System.nanoTime()>next)misses++;
            while(System.nanoTime()<next)LockSupport.parkNanos(next-System.nanoTime());
        }
        double elapsed=(System.nanoTime()-start)/1e9;Arrays.sort(samples);
        System.out.printf(Locale.ROOT,"Elapsed %.3f s; active units=400; ticks=%d; tick rate=%.3f Hz; snapshot count=%d; snapshot rate=%.3f Hz%n",elapsed,cycles,cycles/elapsed,snapshots,snapshots/elapsed);
        System.out.printf(Locale.ROOT,"Cycle p95=%.3f ms; max=%.3f ms; deadline misses=%d/%d; maximum unfragmented payload bytes=%d%n",
                samples[(int)Math.ceil(cycles*.95)-1]/1e6,samples[cycles-1]/1e6,misses,cycles,largest);
        System.out.printf("Group orders=%d; accepted unit orders=%d; rejected unit orders=%d%n",totalGroupCommands,accepted,rejected);
        System.out.println("Scope: single engine and JSON, synthetic setup; not real TCP RTT, server scheduler, client FPS or Huawei Cloud.");
    }
}
