package com.twinfront.frontend.ui;

import com.twinfront.frontend.performance.*;
import com.twinfront.frontend.rendering.*;
import javafx.scene.control.Label;
import javafx.scene.canvas.Canvas;
import javafx.stage.Stage;
import java.nio.file.Path;
import java.util.Locale;

/** Optional diagnostics on the real match, never changes the render scheduler or commands. */
final class LivePerformance {
    final Label label=new Label();
    private PerformanceRun run;
    private final boolean controlled="1".equals(System.getenv("LOK_STAGE16_CONTROLLED"));
    private long sampleStart,frames,lastSnapshot;
    private double fps;
    private int ownSlot;
    private PopulationLoad load=new PopulationLoad(0,0,0,0);
    private String message="";
    LivePerformance(){
        label.setStyle("-fx-text-fill:#B4E4CC;");label.setWrapText(true);label.setVisible(controlled);label.setManaged(controlled);
        if(controlled)label.setText("CONTROLLED TCP FIXTURE — NOT A RELEASE MATCH");
    }
    void toggle(){if(controlled)return;label.setVisible(!label.isVisible());label.setManaged(label.isVisible());}
    void snapshot(LiveSnapshot s,long now){
        load=PopulationLoad.from(s);lastSnapshot=now;ownSlot=s.ownSlot();
        if(run!=null)run.snapshot(now,load,s.tick());
    }
    void toggleRun(boolean connected,long now,String roomId){
        if(!label.isVisible())toggle();
        if(run!=null){finish("USER_STOPPED",now);return;}
        if(!connected||now-lastSnapshot>1_000_000_000L||!load.qualifying()){
            message="F8 requires a fresh live match with exactly 200 ground units and one commander per side.";
            updateText(null);return;
        }
        run=new PerformanceRun(now,600,controlled?PerformanceRun.CONTROLLED_TCP:"LIVE_MULTIPLAYER",load);
        run.matchIdentity(roomId,ownSlot);
        message="Recording 600 s";updateText(null);
    }
    void pulse(long now,boolean connected,Canvas canvas,EntityRenderer.RenderStats stats){
        if(run!=null){
            if(!connected){finish("MATCH_OR_CONNECTION_ENDED",now);}
            else if(canvas.getScene()==null||canvas.getScene().getWindow()==null||!canvas.getScene().getWindow().isShowing()
                    ||(canvas.getScene().getWindow() instanceof Stage s&&s.isIconified()))finish("WINDOW_HIDDEN",now);
            else{
                run.check(now);
                if(run.expired(now))finish("COMPLETE",now);
            }
        }
        if(sampleStart==0)sampleStart=now;
        if(now-sampleStart>=1_000_000_000L){
            fps=frames*1e9/(now-sampleStart);frames=0;sampleStart=now;
            if(label.isVisible())updateText(stats);
        }
    }
    void frame(long end,long draw,Canvas canvas,EntityRenderer.RenderStats stats){
        frames++;
        if(run!=null){
            var rt=Runtime.getRuntime();
            run.frame(end,draw,stats.visibleUnits(),stats.submittedUnits(),(int)canvas.getWidth(),(int)canvas.getHeight(),rt.totalMemory()-rt.freeMemory());
        }
    }
    private void updateText(EntityRenderer.RenderStats stats){
        String view=stats==null?"":String.format(Locale.ROOT," | Visible %d | Drawn %d",stats.visibleUnits(),stats.submittedUnits());
        String result=run==null?message:"Recording "+run.elapsed(System.nanoTime())+"/600 s";
        label.setText((controlled?"CONTROLLED TCP FIXTURE — NOT A RELEASE MATCH | ":"")+String.format(Locale.ROOT,"%.1f render FPS | Ground %d + %d%s | F8 record/stop%s",
                fps,load.player1(),load.player2(),view,result.isEmpty()?"":" | "+result));
    }
    void finish(String why,long now){
        if(run==null)return;
        PerformanceRun completed=run;run=null;completed.finish(now,why);
        Path dir=Path.of(System.getenv().getOrDefault("LOK_BENCHMARK_OUTPUT","evidence/stage14"),"live-"+System.currentTimeMillis());
        try{message=completed.outcome()+" — "+completed.write(dir);System.out.println((controlled?"STAGE16 ":"STAGE14 ")+message);}
        catch(Exception e){message="Report write failed: "+e.getMessage();e.printStackTrace();}
        if(label.isVisible())updateText(null);
    }
}
