
package com.twinfront.frontend.rendering;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;

public final class GameRenderer {

    private final PreviewMap map = PreviewMap.load();

    private final java.util.List<EntityRenderer.Pose> staticDecor = map.getObjects().stream()
            .filter(o -> o.slot()==0 && o.amount()==0)
            .map(o -> new EntityRenderer.Pose(o,o.x(),o.y())).toList();

    private final AssetManager assets = new AssetManager();
    private final TerrainRenderer terrainRenderer = new TerrainRenderer(assets);

    private final EntityRenderer entityRenderer = new EntityRenderer(assets);

    public void preloadAnimations(){assets.preloadAnimationAtlases();}

    public void render(
            Canvas canvas,
            Camera camera,
            int selectedX,
            int selectedY) {

        render(canvas,camera,selectedX,selectedY,null);
    }

    public void render(Canvas canvas, Camera camera, int selectedX, int selectedY, LiveSnapshot snapshot) {
        render(canvas,camera,selectedX,selectedY,snapshot,null,System.nanoTime());
    }

    public void render(Canvas canvas,Camera camera,int selectedX,int selectedY,
                       LiveSnapshot snapshot,SnapshotMotion motion,long now) {
        render(canvas,camera,selectedX,selectedY,snapshot,motion,now,java.util.Set.of(),null);
    }

    public void render(Canvas canvas,Camera camera,int selectedX,int selectedY,LiveSnapshot snapshot,
                       SnapshotMotion motion,long now,java.util.Set<String> selected,
                       InteractionRules.Placement placement) {
        render(canvas,camera,selectedX,selectedY,snapshot,motion,now,selected,placement,null);
    }

    public void render(Canvas canvas,Camera camera,int selectedX,int selectedY,LiveSnapshot snapshot,
                       SnapshotMotion motion,long now,java.util.Set<String> selected,
                       InteractionRules.Placement placement,AnimationDirector animations) {
        double width = canvas.getWidth();
        double height = canvas.getHeight();

        if (width <= 0 || height <= 0) {
            return;
        }

        GraphicsContext gc =
                canvas.getGraphicsContext2D();

        gc.setImageSmoothing(true);
        gc.setFill(Color.web("#171C23"));
        gc.fillRect(0, 0, width, height);

        terrainRenderer.render(
                gc,
                camera,
                map,
                width,
                height,
                selectedX,
                selectedY
        );

        terrainRenderer.renderPlacement(gc,camera,width,height,placement);

        if(snapshot==null) entityRenderer.render(gc,camera,map.getObjects(),width,height);
        else {
            var poses=new java.util.ArrayList<EntityRenderer.Pose>(staticDecor);
            for(var e:snapshot.entities()){
                var o=e.sprite();
                var pos=motion==null?new SnapshotMotion.Position(o.x(),o.y()):motion.position(e,now);
                poses.add(new EntityRenderer.Pose(o,pos.x(),pos.y(),selected.contains(e.id()),e.maxHp(),
                        e.buildTicks(),e.requiredBuildTicks(),e.complete(),
                        e.unit()?(motion==null?e.facing():motion.facing(e,now)):null,
                        motion!=null&&motion.moving(e,now),now,
                        animations==null?null:animations.visual(e,motion,now),-1));
            }
            if(animations!=null)for(var g:animations.ghosts(now)){
                var e=g.entity();
                poses.add(new EntityRenderer.Pose(e.sprite(),g.x(),g.y(),false,0,0,0,true,
                        e.facing(),false,now,null,g.progress()));
            }
            entityRenderer.renderPosed(gc,camera,poses,width,height);
            if(animations!=null)drawProjectiles(gc,camera,width,height,animations,now);
        }
    }

    // Display-only flight from the last confirmed attack; the server has already resolved HP.
    private void drawProjectiles(GraphicsContext gc,Camera camera,double width,double height,
                                 AnimationDirector animations,long now){
        var origin=camera.getOrigin(width,height);
        double zoom=camera.getZoom();
        for(var shot:animations.projectiles(now)){
            var a=IsometricProjection.gridToScreen(shot.fromX(),shot.fromY(),camera.getDirection(),origin.getX(),origin.getY(),zoom);
            var b=IsometricProjection.gridToScreen(shot.toX(),shot.toY(),camera.getDirection(),origin.getX(),origin.getY(),zoom);
            double t=shot.progress();
            boolean cannon="artillery".equals(shot.type());
            double launch=("horseArcher".equals(shot.type())?43:cannon?32:34)*zoom;
            double dx=b.getX()-a.getX(),dy=b.getY()-a.getY()+launch-18*zoom;
            double arc=4*Math.sin(Math.PI*t)*(cannon?13:22)*zoom;
            double x=a.getX()+dx*t,y=a.getY()-launch+dy*t-arc;
            if(x<-30||x>width+30||y<-30||y>height+30)continue;
            gc.save();
            if(cannon){
                gc.setFill(Color.web("#41372D",0.8));gc.fillOval(x-3*zoom,y-3*zoom,6*zoom,6*zoom);
                gc.setFill(Color.web("#E6D6B7",0.45));gc.fillOval(x-1.5*zoom,y-2*zoom,2*zoom,2*zoom);
            }else{
                double vx=dx,vy=dy-4*Math.PI*Math.cos(Math.PI*t)*22*zoom;
                double l=Math.hypot(vx,vy);
                if(l>0){
                    gc.setStroke(Color.web("#634922"));gc.setLineWidth(Math.max(1,1.4*zoom));
                    gc.strokeLine(x-vx/l*15*zoom,y-vy/l*15*zoom,x,y);
                    gc.setFill(Color.web("#D2D0BA"));gc.fillOval(x-1.5*zoom,y-1.5*zoom,3*zoom,3*zoom);
                }
            }
            gc.restore();
        }
    }

    public PreviewMap getMap() { return map; }

    public void focusBase(int slot, Camera camera) {

        map.getObjects().stream()
                .filter(object ->
                        "keep".equals(object.type())
                                && object.slot() == slot)
                .findFirst()
                .ifPresent(object -> camera.focusOn(
                        object.x() + (object.width() - 1) / 2.0,
                        object.y() + (object.height() - 1) / 2.0
                ));
    }
}
