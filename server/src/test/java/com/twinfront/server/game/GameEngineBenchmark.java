package com.twinfront.server.game;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import com.twinfront.shared.model.*;
import java.util.*;
import java.util.concurrent.locks.LockSupport;

/** 可重复执行的纯引擎负载测试。初始化阶段加速训练并为双方提供资源；
 * 测量阶段使用真实移动、资源和快照规则。本测试不包含网络或界面。 */
public final class GameEngineBenchmark {
    private static final String A="A",B="B";
    private static void ok(CommandResult r){if(!r.accepted())throw new AssertionError(r);}
    private static void ticks(GameEngine g,int n){for(int i=0;i<n;i++)g.advanceTick();}
    private static List<Unit> units(GameEngine g,String id){return g.snapshot().units().stream().filter(u->u.ownerPlayerId().equals(id)).toList();}
    private static GameEngine prepare(int index)throws Exception{
        var cfg=ConfigLoader.loadGameConfigFromResource("config/game-config.json");
        cfg.startingResources.put("food",100000);cfg.units.get("worker").trainingTimeSeconds=1;
        var map=ConfigLoader.loadMapFromResource("maps/task03-scenario.json");
        var g=new GameEngine("benchmark-"+index,cfg,map,"benchmark",
                new GameEngine.PlayerSpec(A,1,FactionType.OTTOMAN),new GameEngine.PlayerSpec(B,2,FactionType.BYZANTINE));
        long ka=g.snapshot().buildings().getFirst().buildingId(),kb=g.snapshot().buildings().getLast().buildingId();
        for(int i=0;i<47;i++){
            ok(g.execute(A,GameCommand.train(ka,UnitType.WORKER)));ok(g.execute(B,GameCommand.train(kb,UnitType.WORKER)));ticks(g,20);
            var au=units(g,A);var bu=units(g,B);
            if(au.size()!=i+4||bu.size()!=i+4)throw new AssertionError("Spawn blocked during setup");
            GridCell p=new GridCell(22+i%8,2+i/8);
            ok(g.execute(A,GameCommand.move(au.getLast().unitId(),p)));
            ok(g.execute(B,GameCommand.move(bu.getLast().unitId(),new GridCell(159-p.x(),159-p.y()))));ticks(g,300);
        }
        if(g.snapshot().units().size()!=100)throw new AssertionError("Expected 100 units");
        return g;
    }
    private static double percentile(long[] a,double p){
        long[] b=a.clone();Arrays.sort(b);return b[(int)Math.ceil(p*b.length)-1]/1_000_000.0;
    }
    public static void main(String[] args)throws Exception{
        int rooms=5, cycles=1200;
        if(args.length>0)cycles=Integer.parseInt(args[0]);
        List<GameEngine> games=new ArrayList<>();
        System.out.println("Java "+System.getProperty("java.version")+"; CPU threads="+Runtime.getRuntime().availableProcessors()+", max heap="+Runtime.getRuntime().maxMemory());
        for(int i=0;i<rooms;i++){games.add(prepare(i));System.out.println("Prepared room "+(i+1)+": 100 active units (50 each, including commander)");}
        for(var g:games)ticks(g,100);
        long[] tickCost=new long[cycles*rooms],cycleCost=new long[cycles];int[] snaps=new int[rooms];int accepted=0,rejected=0,misses=0,maxBytes=0;
        List<Long> commandCost=new ArrayList<>();
        ObjectMapper mapper=new ObjectMapper();
        long start=System.nanoTime();
        for(int c=0;c<cycles;c++){
            long cycleStart=System.nanoTime();
            for(int i=0;i<rooms;i++){
                GameEngine g=games.get(i);
                // 定期发送完整群体命令，使单位在拥挤地形中持续移动和重新规划路径。
                if(c%200==0){
                    int x=(c/200)%2==0?20:29,y=(c/200)%2==0?14:2;
                    for(String owner:List.of(A,B)){
                        var ids=units(g,owner).stream().map(Unit::unitId).toList();
                        GridCell target=owner.equals(A)?new GridCell(x,y):new GridCell(159-x,159-y);
                        long t=System.nanoTime();var results=g.moveGroup(owner,ids,target);commandCost.add(System.nanoTime()-t);
                        for(var r:results.values())if(r.accepted())accepted++;else rejected++;
                    }
                }
                long t=System.nanoTime();var u=g.advanceTick();tickCost[c*rooms+i]=System.nanoTime()-t;
                if(u.snapshot()!=null){snaps[i]++;maxBytes=Math.max(maxBytes,mapper.writeValueAsBytes(u.snapshot()).length);}
                if(u.snapshot()!=null&&u.snapshot().units().size()!=100)throw new AssertionError("Population changed");
            }
            cycleCost[c]=System.nanoTime()-cycleStart;
            long next=start+(c+1)*50_000_000L;
            if(System.nanoTime()>next)misses++;
            while(System.nanoTime()<next)LockSupport.parkNanos(next-System.nanoTime());
        }
        double seconds=(System.nanoTime()-start)/1e9;
        long[] command=commandCost.stream().mapToLong(Long::longValue).toArray();
        System.out.printf(Locale.ROOT,"Elapsed %.3f s; rooms=%d; ticks/room=%d; per-room rate=%.3f Hz%n",seconds,rooms,cycles,cycles/seconds);
        System.out.printf(Locale.ROOT,"Snapshots/room=%s; rate=%.3f Hz; max JSON bytes=%d%n",Arrays.toString(snaps),snaps[0]/seconds,maxBytes);
        System.out.printf(Locale.ROOT,"Engine tick p50=%.3f ms p95=%.3f ms max=%.3f ms%n",percentile(tickCost,.5),percentile(tickCost,.95),percentile(tickCost,1));
        System.out.printf(Locale.ROOT,"All-room cycle (commands+JSON included) p95=%.3f ms max=%.3f ms; deadline misses=%d/%d%n",percentile(cycleCost,.95),percentile(cycleCost,1),misses,cycles);
        System.out.printf(Locale.ROOT,"50-unit group command samples=%d p95=%.3f ms max=%.3f ms; accepted unit orders=%d rejected=%d%n",command.length,percentile(command,.95),percentile(command,1),accepted,rejected);
        System.out.println("Scope: engine-only synthetic load; TCP RTT, real balance, rendering and full server scheduler not tested.");
    }
}
