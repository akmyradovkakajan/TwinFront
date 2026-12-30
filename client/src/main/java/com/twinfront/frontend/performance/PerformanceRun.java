package com.twinfront.frontend.performance;

import com.twinfront.shared.protocol.Frames;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Monotonic completed Canvas render submissions. Not GPU present timestamps. */
public final class PerformanceRun {
    public static final int ACCEPTANCE_SECONDS=600;
    private static final long SEC=1_000_000_000L;
    public static final String CONTROLLED_TCP="CONTROLLED_TCP_FIXTURE";
    private final long start,deadline;
    private final int seconds;
    private final String mode;
    private final long[] frames, snapshots, heap, drawTotal, drawnTotal, visibleTotal;
    private final int[] minVisible, minDrawn;
    private final long[] gapHist=new long[1001],drawHist=new long[1001];
    private long count,lastFrame,lastSnapshot,end;
    private long firstTick=-1,lastTick=-1,firstTickTime,lastTickTime,tickSamples;
    private int minW=Integer.MAX_VALUE,minH=Integer.MAX_VALUE;
    private int minP1=Integer.MAX_VALUE,minP2=Integer.MAX_VALUE,maxP1,maxP2,minC1=Integer.MAX_VALUE,minC2=Integer.MAX_VALUE;
    private String invalid="", reason="",roomId="";
    private int ownSlot;
    private boolean finished;
    public PerformanceRun(long start,int seconds,String mode,PopulationLoad initial){
        if(seconds<=0||seconds>ACCEPTANCE_SECONDS)throw new IllegalArgumentException("duration");
        this.start=start;this.seconds=seconds;this.mode=Objects.requireNonNull(mode);
        deadline=start+seconds*SEC;lastSnapshot=start;lastFrame=start;
        frames=new long[seconds];snapshots=new long[seconds];heap=new long[seconds];drawTotal=new long[seconds];
        drawnTotal=new long[seconds];visibleTotal=new long[seconds];minVisible=new int[seconds];minDrawn=new int[seconds];
        Arrays.fill(minVisible,Integer.MAX_VALUE);Arrays.fill(minDrawn,Integer.MAX_VALUE);
        validate(initial);
    }
    private void validate(PopulationLoad p){
        minP1=Math.min(minP1,p.player1());minP2=Math.min(minP2,p.player2());
        maxP1=Math.max(maxP1,p.player1());maxP2=Math.max(maxP2,p.player2());
        minC1=Math.min(minC1,p.commander1());minC2=Math.min(minC2,p.commander2());
        if(!p.qualifying())invalidate("Expected 200 living ground units and one commander per player; observed "+p);
    }
    public void matchIdentity(String roomId,int ownSlot){
        this.roomId=roomId==null?"":roomId;this.ownSlot=ownSlot;
    }
    public void invalidate(String message){if(invalid.isEmpty())invalid=message;}
    private int bucket(long now){return (int)((now-start)/SEC);}
    public void snapshot(long now,PopulationLoad p){snapshot(now,p,-1);}
    /** Tick is the authoritative tick of a fully assembled snapshot applied by the client. */
    public void snapshot(long now,PopulationLoad p,long tick){
        if(finished||now>=deadline||now<start)return;
        if(CONTROLLED_TCP.equals(mode)||tick>=0){
            if(tick<0)invalidate("Missing authoritative tick");
            else if(CONTROLLED_TCP.equals(mode)&&lastTick>=0&&tick!=lastTick+2)invalidate("Non-consecutive complete snapshots: "+lastTick+" -> "+tick);
            if(firstTick<0){firstTick=tick;firstTickTime=now;}
            lastTick=tick;lastTickTime=now;tickSamples++;
        }
        validate(p);if(now-lastSnapshot>SEC)invalidate("Snapshot gap exceeded one second");
        lastSnapshot=now;snapshots[bucket(now)]++;
    }
    public void frame(long now,long drawNanos,int visible,int drawn,int width,int height,long heapBytes){
        if(finished||now<start||now>=deadline)return;
        int b=bucket(now);frames[b]++;count++;
        gapHist[msIndex(now-lastFrame)]++;lastFrame=now;
        drawHist[msIndex(drawNanos)]++;drawTotal[b]+=Math.max(0,drawNanos);
        visibleTotal[b]+=visible;drawnTotal[b]+=drawn;
        minVisible[b]=Math.min(minVisible[b],visible);minDrawn[b]=Math.min(minDrawn[b],drawn);
        minW=Math.min(minW,width);minH=Math.min(minH,height);heap[b]=Math.max(heap[b],heapBytes);
        if(width<=0||height<=0)invalidate("Empty viewport");
        if("RENDER_FIXTURE".equals(mode)&&visible!=400)invalidate("Fixture must keep all 400 unit anchors in view");
    }
    private static int msIndex(long ns){return (int)Math.min(1000,Math.max(0,(ns+999_999)/1_000_000));}
    private static int percentile(long[] h,long n){long goal=(long)Math.ceil(n*.95),s=0;if(n==0)return 0;for(int i=0;i<h.length;i++){s+=h[i];if(s>=goal)return i;}return 1000;}
    public boolean expired(long now){return now>=deadline;}
    public void check(long now){if(Math.min(now,deadline)-lastSnapshot>SEC)invalidate("Snapshot stream stale for over one second");}
    public int elapsed(long now){return (int)Math.min(seconds,Math.max(0,(now-start)/SEC));}
    public long frames(){return count;}
    public double fps(long now){return count/Math.max(.001,Math.min(seconds,(now-start)/(double)SEC));}
    public void finish(long now,String reason){if(finished)return;check(now);end=Math.max(start,Math.min(now,deadline));this.reason=reason;finished=true;}
    private double tickRate(){return lastTickTime>firstTickTime?(lastTick-firstTick)*SEC/(double)(lastTickTime-firstTickTime):0;}
    private double snapshotRate(){return Arrays.stream(snapshots).sum()/Math.max(.001,finished?(end-start)/(double)SEC:seconds);}
    public String outcome(){
        if(!finished)return "RUNNING";
        if(end<deadline||!"COMPLETE".equals(reason))return "ABORTED";
        if(!invalid.isEmpty()||count==0)return "INVALID_LOAD";
        if(seconds!=ACCEPTANCE_SECONDS)return "SMOKE_ONLY";
        if(CONTROLLED_TCP.equals(mode)){
            if(tickSamples<2||tickRate()<19||tickRate()>21||snapshotRate()<9.5||snapshotRate()>10.5)return "FAIL_STREAM_RATE";
            return fps(end)>=30?"PASS_CONTROLLED_TCP_CLIENT":"FAIL_FPS";
        }
        if(fps(end)<30)return "FAIL_FPS";
        return switch(mode){
            case "RENDER_FIXTURE" -> "PASS_RENDER_FIXTURE";
            case "LIVE_MULTIPLAYER" -> "PASS_LIVE_CLIENT";
            default -> "INVALID_MODE";
        };
    }
    public Path write(Path dir)throws IOException{
        if(!finished)throw new IllegalStateException("Run not finished");
        Files.createDirectories(dir);
        int bins=(int)Math.min(seconds,(end-start+SEC-1)/SEC);
        try(var out=Files.newBufferedWriter(dir.resolve("fps.csv"))){
            out.write("second,rendered_frames,snapshots,heap_peak_bytes,mean_draw_ms,mean_visible_units,min_visible_units,mean_submitted_units,min_submitted_units\n");
            for(int i=0;i<bins;i++){
                long n=frames[i];
                out.write(String.format(Locale.ROOT,"%d,%d,%d,%d,%.3f,%.2f,%d,%.2f,%d%n",i+1,n,snapshots[i],heap[i],
                        n==0?0:drawTotal[i]/1e6/n,n==0?0:(double)visibleTotal[i]/n,n==0?0:minVisible[i],
                        n==0?0:(double)drawnTotal[i]/n,n==0?0:minDrawn[i]));
            }
        }
        var root=Frames.JSON.createObjectNode();
        root.put("mode",mode);root.put("result",outcome());root.put("reason",reason);root.put("invalidReason",invalid);
        root.put("measurement","Completed JavaFX Canvas render submissions; not GPU display/present timestamps");
        root.put("durationSeconds",(end-start)/(double)SEC);root.put("targetSeconds",seconds);root.put("frames",count);root.put("meanFps",fps(end));
        root.put("p95FrameIntervalMsCeilCappedAt1000",percentile(gapHist,count));
        root.put("p95DrawSubmissionMsCeilCappedAt1000",percentile(drawHist,count));
        root.put("minFramesPerSecond",Arrays.stream(frames,0,bins).min().orElse(0));
        root.put("maxFramesPerSecond",Arrays.stream(frames,0,bins).max().orElse(0));
        root.put("peakSampledHeapBytes",Arrays.stream(heap).max().orElse(0));
        root.put("minViewportWidth",minW==Integer.MAX_VALUE?0:minW);root.put("minViewportHeight",minH==Integer.MAX_VALUE?0:minH);
        root.put("snapshotCount",Arrays.stream(snapshots).sum());
        root.put("observedSnapshotRateHz",snapshotRate());root.put("observedTickRateHz",tickRate());
        root.put("firstAppliedTick",firstTick);root.put("lastAppliedTick",lastTick);
        root.put("roomId",roomId);root.put("ownSlot",ownSlot);
        if(CONTROLLED_TCP.equals(mode))root.put("scope","Controlled TCP integration; accelerated in-memory preparation; NOT an official gameplay or cloud acceptance result");
        root.put("minPlayer1Ground",minP1);root.put("maxPlayer1Ground",maxP1);
        root.put("minPlayer2Ground",minP2);root.put("maxPlayer2Ground",maxP2);
        root.put("minPlayer1GroundCommanders",minC1);root.put("minPlayer2GroundCommanders",minC2);
        root.put("requiredLoad","160x160, 200 living on-map units per player, one ground commander each");
        root.put("java",System.getProperty("java.version"));root.put("os",System.getProperty("os.name")+" "+System.getProperty("os.version"));
        root.put("logicalCpuCount",Runtime.getRuntime().availableProcessors());root.put("maxJvmHeapBytes",Runtime.getRuntime().maxMemory());
        Files.writeString(dir.resolve("summary.json"),root.toPrettyString()+"\n");
        return dir.toAbsolutePath();
    }
}
