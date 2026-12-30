package com.twinfront.frontend.performance;

import com.twinfront.frontend.rendering.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class PerformanceRunTest {
    static final long S=1_000_000_000L;
    static final PopulationLoad GOOD=new PopulationLoad(200,200,1,1);
    static PerformanceRun simulate(int seconds,int fps,String mode,boolean bad,boolean stale){
        PerformanceRun r=new PerformanceRun(0,seconds,mode,GOOD);
        for(int i=0;i<seconds;i++){
            if(!stale||i<2)for(int j=0;j<10;j++)
                r.snapshot(i*S+j*S/10,bad&&i==1?new PopulationLoad(199,200,1,1):GOOD);
            for(int j=0;j<fps;j++)r.frame(i*S+j*S/fps,3_000_000,400,400,1280,720,10_000_000);
        }
        r.finish(seconds*S,"COMPLETE");return r;
    }
    private PerformanceRun controlled(int fps,int hz,boolean gap){
        var r=new PerformanceRun(0,600,PerformanceRun.CONTROLLED_TCP,GOOD);
        for(int i=0;i<600;i++){
            for(int j=0;j<hz;j++){
                long n=(long)i*hz+j;
                r.snapshot(i*S+j*S/hz,GOOD,16160+n*2+(gap&&i>=3?2:0));
            }
            for(int j=0;j<fps;j++)r.frame(i*S+j*S/fps,3_000_000,200,200,1280,720,10_000_000);
        }
        r.finish(600*S,"COMPLETE");return r;
    }
    @Test void controlledPassIsExplicitlyNotOfficial(){assertEquals("PASS_CONTROLLED_TCP_CLIENT",controlled(31,10,false).outcome());}
    @Test void controlledRejectsMissingTickAndDrop(){
        assertEquals("INVALID_LOAD",controlled(31,10,true).outcome());
        assertEquals("INVALID_LOAD",simulate(600,31,PerformanceRun.CONTROLLED_TCP,false,false).outcome());
    }
    @Test void controlledChecksRateAndFps(){
        assertEquals("FAIL_STREAM_RATE",controlled(31,8,false).outcome());
        assertEquals("FAIL_FPS",controlled(29,10,false).outcome());
    }
    @Test void fullFixturePass(){var r=simulate(600,30,"RENDER_FIXTURE",false,false);
        assertEquals("PASS_RENDER_FIXTURE",r.outcome());assertEquals(18000,r.frames());assertEquals(30,r.fps(600*S));}
    @Test void livePass(){assertEquals("PASS_LIVE_CLIENT",simulate(600,31,"LIVE_MULTIPLAYER",false,false).outcome());}
    @Test void slowFails(){assertEquals("FAIL_FPS",simulate(600,29,"RENDER_FIXTURE",false,false).outcome());}
    @Test void smokeNotAcceptance(){assertEquals("SMOKE_ONLY",simulate(15,60,"RENDER_FIXTURE",false,false).outcome());}
    @Test void invalidPopulation(){assertEquals("INVALID_LOAD",simulate(600,60,"LIVE_MULTIPLAYER",true,false).outcome());}
    @Test void staleSnapshots(){assertEquals("INVALID_LOAD",simulate(600,60,"LIVE_MULTIPLAYER",false,true).outcome());}
    @Test void partialRun(){var r=new PerformanceRun(0,600,"LIVE_MULTIPLAYER",GOOD);
        r.finish(12*S,"USER_STOPPED");assertEquals("ABORTED",r.outcome());}
    @Test void fixtureMissingVisible(){var r=new PerformanceRun(0,15,"RENDER_FIXTURE",GOOD);
        for(int i=0;i<15;i++){r.snapshot(i*S,GOOD);r.frame(i*S,1,399,400,1280,720,99);}
        r.finish(15*S,"COMPLETE");assertEquals("INVALID_LOAD",r.outcome());}
    @Test void outputIncludesActualBins(@TempDir Path dir)throws Exception{
        var r=simulate(15,40,"RENDER_FIXTURE",false,false);r.write(dir);
        assertEquals(16,Files.readAllLines(dir.resolve("fps.csv")).size());
        assertTrue(Files.readString(dir.resolve("summary.json")).contains("SMOKE_ONLY"));
    }
    @Test void realMapFixture(){
        var map=PreviewMap.load();var fixture=new BenchmarkFixture(map);
        for(int phase=0;phase<=8;phase++){
            var snap=fixture.snapshot(phase*10);assertEquals(GOOD,PopulationLoad.from(snap));
            Set<String> positions=new HashSet<>();
            for(var e:snap.entities())if(e.unit()){
                var o=e.sprite();assertTrue(map.isWalkable(o.x(),o.y()));
                assertTrue(positions.add(o.x()+","+o.y()));
            }
            assertEquals(400,positions.size());
        }
    }
    @Test void fixtureEachMoveAtMostOneTile(){
        var fixture=new BenchmarkFixture(PreviewMap.load());var a=fixture.snapshot(0);
        for(int i=1;i<=8;i++){var b=fixture.snapshot(i*10);
            for(var e:b.entities())if(e.unit()){
                var old=a.entity(e.id()).sprite();var n=e.sprite();
                assertEquals(1,Math.abs(old.x()-n.x())+Math.abs(old.y()-n.y()));
            }a=b;
        }
    }
    @Test void garrisonedAndDeadExcluded(){
        var fixture=new BenchmarkFixture(PreviewMap.load());var s=fixture.snapshot(0);
        var list=new ArrayList<>(s.entities());var c=list.stream().filter(e->"sultan".equals(e.sprite().type())).findFirst().orElseThrow();
        var hidden=new LiveSnapshot(s.tick(),1,200,0,s.resources(),list,s.status(),s.ownFaction(),Map.of(),Set.of(c.id()));
        assertFalse(PopulationLoad.from(hidden).qualifying());assertEquals(199,PopulationLoad.from(hidden).player1());
    }
}
