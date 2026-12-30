package com.twinfront.frontend.ui;

import com.twinfront.frontend.assets.AssetManifest;
import com.twinfront.frontend.performance.*;
import com.twinfront.frontend.rendering.*;
import javafx.animation.AnimationTimer;
import javafx.scene.Scene;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.geometry.Pos;
import javafx.geometry.Insets;
import javafx.stage.Stage;
import java.nio.file.Path;
import java.util.Set;
import java.util.Locale;

/** Explicit local synthetic test mode; no connection or game-state modifications. */
public final class RenderBenchmarkScreen {
    private final Stage stage;
    private final int seconds;
    private final Path output;
    private final Canvas canvas=new Canvas();
    private final Label status=new Label("Preparing official asset renderer");
    private final Camera camera=new Camera();
    private final GameRenderer renderer;
    private final BenchmarkFixture fixture;
    private final MinimapView minimap;
    private final SnapshotMotion motion;
    private final AnimationDirector animations=new AnimationDirector();
    private LiveSnapshot snapshot;
    private PerformanceRun run;
    private long start=-1,lastStep=-1,lastStatus,lastFrame;
    private int cameraDirection;
    private boolean finished;
    public RenderBenchmarkScreen(Stage stage,boolean smoke)throws Exception{
        this.stage=stage;seconds=smoke?15:PerformanceRun.ACCEPTANCE_SECONDS;
        output=Path.of(System.getenv().getOrDefault("LOK_BENCHMARK_OUTPUT","evidence/stage14/fixture-"+System.currentTimeMillis()));
        AssetManifest manifest=new AssetManifest();
        manifest.verify(manifest.localVersion(),false);
        renderer=new GameRenderer();fixture=new BenchmarkFixture(renderer.getMap());
        motion=new SnapshotMotion(renderer.getMap()::moveSpeed);
        minimap=new MinimapView(renderer.getMap(),camera,()->{});
        minimap.setMouseTransparent(true);
    }
    private final AnimationTimer timer=new AnimationTimer(){
        @Override public void handle(long ignored){pulse();}
    };
    public void show(){
        stage.setTitle("Lords Of Kings — Stage14 renderer + minimap benchmark");
        stage.setMinWidth(1344);stage.setMinHeight(650);
        status.setStyle("-fx-background-color:#20282a;-fx-text-fill:#f3d799;-fx-padding:10;-fx-font-size:15px;");
        status.setMaxWidth(Double.MAX_VALUE);
        StackPane viewport=new StackPane(canvas);canvas.setManaged(false);
        canvas.widthProperty().bind(viewport.widthProperty());canvas.heightProperty().bind(viewport.heightProperty());
        BorderPane root=new BorderPane(viewport);root.setTop(status);
        // Same production minimap used in LiveGameScreen, including its snapshot
        // marker updates. Keep the battlefield viewport width from Stage12B.
        Label title=new Label("MINIMAP");title.setStyle("-fx-text-fill:#f3d799;-fx-font-weight:bold;");
        VBox side=new VBox(8,title,minimap);side.setAlignment(Pos.BOTTOM_CENTER);side.setPadding(new Insets(12));
        side.setMinWidth(216);side.setPrefWidth(216);side.setMaxWidth(216);
        side.setStyle("-fx-background-color:#20282a;");
        root.setRight(side);
        stage.setScene(new Scene(root,1496,760));stage.show();
        camera.zoomAt(-0.25,canvas.getWidth()/2,canvas.getHeight()/2,canvas.getWidth(),canvas.getHeight());
        camera.focusOn(fixture.centerX(),fixture.centerY());renderer.preloadAnimations();
        stage.setOnCloseRequest(e->finish("WINDOW_CLOSED"));
        stage.iconifiedProperty().addListener((o,a,b)->{if(b)finish("WINDOW_MINIMIZED");});
        timer.start();
    }
    private void pulse(){
        long now=System.nanoTime();
        if(finished||canvas.getWidth()<=0||canvas.getHeight()<=0)return;
        if(start<0)start=now;
        long elapsed=now-start;
        if(elapsed>=10_000_000_000L&&run==null)
            run=new PerformanceRun(now,seconds,"RENDER_FIXTURE",PopulationLoad.from(snapshot));
        if(run!=null){
            run.check(now);
            if(run.expired(now)){finish("COMPLETE");return;}
        }
        long step=elapsed/100_000_000L;
        if(step!=lastStep){
            snapshot=fixture.snapshot(step);
            animations.accept(snapshot,now);motion.accept(snapshot,now);
            if(run!=null)run.snapshot(now,PopulationLoad.from(snapshot));
            lastStep=step;
        }
        int desired=(int)((elapsed/30_000_000_000L)%4);
        if(desired!=cameraDirection){camera.rotate(desired-cameraDirection);cameraDirection=desired;}
        // Same production Canvas, official textures, interpolation and animation atlases.
        // Same active view frame cap as LiveGameScreen.
        if(now-lastFrame>=15_000_000L){
            long begin=System.nanoTime();
            renderer.render(canvas,camera,-1,-1,snapshot,motion,now,Set.of(),null,animations);
            minimap.paint(snapshot,camera,canvas.getWidth(),canvas.getHeight(),Set.of());
            long end=System.nanoTime();lastFrame=now;
            if(run!=null){var s=renderer.lastStats();var rt=Runtime.getRuntime();
                run.frame(end,end-begin,s.visibleUnits(),s.submittedUnits(),(int)canvas.getWidth(),(int)canvas.getHeight(),rt.totalMemory()-rt.freeMemory());}
            if(now-lastStatus>=1_000_000_000L){
                lastStatus=now;var s=renderer.lastStats();
                status.setText(run==null?"Warm-up: "+Math.min(10,elapsed/1_000_000_000)+" / 10 s — 400 synthetic units":
                    String.format(Locale.ROOT,"%s  |  %d / %d s  |  %.1f FPS  |  %d / 400 visible  |  Faction 200 + 200  |  View %d°",
                        seconds==15?"SMOKE (not acceptance)":"LOCAL RENDER + MINIMAP FIXTURE",run.elapsed(now),seconds,run.fps(now),s.visibleUnits(),cameraDirection*90));
            }
        }
    }
    private void finish(String reason){
        if(finished)return;finished=true;timer.stop();
        if(run==null){status.setText("Aborted during warm-up; no acceptance result.");return;}
        run.finish(System.nanoTime(),reason);
        try{Path dir=run.write(output);status.setText(run.outcome()+" — "+dir);System.out.println("STAGE14 "+run.outcome()+" "+dir);}
        catch(Exception ex){status.setText("Report write failed: "+ex.getMessage());ex.printStackTrace();}
    }
}
