package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.model.UnitType;
import com.twinfront.shared.protocol.*;
import java.security.MessageDigest;
import java.util.*;

/** Test-only unpaced CPU diagnostic. Not a 600-second TCP/GUI acceptance test. */
public final class Stage16MovementProbe {
    private Stage16MovementProbe(){}
    public static void main(String[] args)throws Exception{
        int group=args.length>0?Integer.parseInt(args[0]):199;
        int cycles=args.length>1?Integer.parseInt(args[1]):1200;
        if(group<1||group>199||cycles<20||cycles>1200)throw new IllegalArgumentException("groups 1..199; cycles 20..1200");
        GameEngine engine=Student3PeakTransportScenario.create();
        GameWireAdapter adapter=new GameWireAdapter(OfficialMatchMetadata.loadDefault());
        MessageDigest digest=MessageDigest.getInstance("SHA-256");
        for(String owner:List.of(Student3PeakTransportScenario.A,Student3PeakTransportScenario.B)){
            var ids=engine.snapshot().units().stream()
                    .filter(u->u.ownerPlayerId().equals(owner)&&u.type()==UnitType.WORKER)
                    .limit(group).map(GameSnapshot.Unit::unitId).toList();
            GridCell target=owner.equals(Student3PeakTransportScenario.A)?new GridCell(36,32):new GridCell(123,127);
            long t=System.nanoTime();
            var results=engine.moveGroup(owner,ids,target);
            long elapsed=System.nanoTime()-t;
            long accepted=results.values().stream().filter(CommandResult::accepted).count();
            if(ids.size()!=group||accepted!=group)throw new IllegalStateException("Group rejected: "+accepted+"/"+group);
            System.out.printf(Locale.ROOT,"Group %d accepted %d time %.2f ms%n",group,accepted,elapsed/1e6);
        }
        long[] samples=new long[cycles];int slow=0;
        for(int i=0;i<cycles;i++){
            long start=System.nanoTime();
            var update=engine.advanceTick();
            byte[] bytes=update.snapshot()==null?null:Frames.JSON.writeValueAsBytes(adapter.snapshotData(update.snapshot()));
            long elapsed=System.nanoTime()-start;samples[i]=elapsed;
            if(elapsed>50_000_000L)slow++;
            if(update.snapshot()!=null){
                var snapshot=update.snapshot();
                if(snapshot.units().size()!=400||snapshot.outcome()!=null
                        ||snapshot.units().stream().map(GameSnapshot.Unit::position).distinct().count()!=400)
                    throw new IllegalStateException("Unexpected load/outcome/overlap at tick "+update.tick());
                // Hash is outside the timing measurement. Deterministic compared to the
                // original implementation on exactly the same scenario.
                digest.update(bytes);
            }
            if((i+1)%100==0)System.out.printf("Tick %d: moving=%d slow=%d%n",update.tick(),
                    engine.snapshot().units().stream().filter(u->u.state().name().equals("MOVING")).count(),slow);
        }
        Arrays.sort(samples);
        System.out.printf(Locale.ROOT,"CPU diagnostic: cycles=%d p95=%.2f ms max=%.2f ms ticksOver50ms=%d%n",
                cycles,samples[(int)Math.ceil(cycles*.95)-1]/1e6,samples[cycles-1]/1e6,slow);
        System.out.println("Snapshot SHA-256: "+HexFormat.of().formatHex(digest.digest()));
        System.out.println("Engine+wire JSON only; no wall-clock schedule, TCP peers, Canvas FPS or official gameplay acceptance.");
    }
}
