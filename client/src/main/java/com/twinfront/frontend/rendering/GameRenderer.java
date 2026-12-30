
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
                var o=animations==null?e.sprite():animations.displaySprite(e,now);
                var pos=motion==null?new SnapshotMotion.Position(o.x(),o.y()):motion.position(e,now);
                var sample=animations==null?null:animations.presentation(e,motion,now);
                poses.add(new EntityRenderer.Pose(o,pos.x(),pos.y(),selected.contains(e.id()),e.maxHp(),
                        e.buildTicks(),e.requiredBuildTicks(),e.complete(),
                        e.unit()?(motion==null?e.facing():motion.facing(e,now)):null,
                        motion!=null&&motion.moving(e,now),now,
                        sample==null?null:sample.current(),-1,e.id(),sample==null?null:sample.previous(),sample==null?1:sample.mix()));
            }
            if(animations!=null)for(var g:animations.awaitingImpact(now)){
                var e=g.entity();
                poses.add(new EntityRenderer.Pose(e.sprite(),g.x(),g.y(),false,e.maxHp(),e.buildTicks(),e.requiredBuildTicks(),
                        e.complete(),g.facing(),false,now,g.lastPose(),-1,e.id(),null,1));
            }
            if(animations!=null)for(var g:animations.ghosts(now)){
                var e=g.entity();
                poses.add(new EntityRenderer.Pose(e.sprite(),g.x(),g.y(),false,0,0,0,true,
                        g.facing(),false,now,g.lastPose(),g.progress(),e.id(),null,1));
            }
            entityRenderer.renderPosed(gc,camera,poses,width,height);
            entityRenderer.renderPlacementPreview(gc,camera,width,height,placement);
            if(animations!=null){
                drawMuzzles(gc,camera,width,height,animations,now);
                drawProjectiles(gc,camera,width,height,animations,motion,now);
                drawImpacts(gc,camera,width,height,animations,motion,now);
            }
        }
    }

    private static boolean visible(double x,double y,double width,double height,double margin){
        return x>=-margin&&x<=width+margin&&y>=-margin&&y<=height+margin;
    }
    private static int shotAngle(double ax,double ay,double bx,double by,Camera camera){
        return SpriteDirection.angleForUnit(SpriteDirection.fromVector(bx-ax,by-ay,"SOUTH"),camera.getDirection());
    }
    private void drawMuzzles(GraphicsContext gc,Camera camera,double width,double height,
                             AnimationDirector animations,long now){
        var origin=camera.getOrigin(width,height);double zoom=camera.getZoom();
        for(var shot:animations.muzzles(now)){
            var a=IsometricProjection.gridToScreen(shot.fromX(),shot.fromY(),camera.getDirection(),origin.getX(),origin.getY(),zoom);
            int angle=shotAngle(shot.fromX(),shot.fromY(),shot.toX(),shot.toY(),camera);
            double side=SpriteDirection.screenX(angle),vertical=SpriteDirection.screenY(angle);
            double x=a.getX()+31*side*zoom,y=a.getY()+(-24+vertical*18)*zoom;
            if(!visible(x,y,width,height,90*zoom))continue;
            gc.save();gc.translate(x,y);gc.scale(zoom,zoom);
            CombatFxRenderer.particles(gc,CombatParticles.muzzle(shot.seed(),shot.progress(),side,vertical));
            gc.restore();
        }
    }
    // Display-only flight: the server owns authoritative damage, positions and collision.
    private void drawProjectiles(GraphicsContext gc,Camera camera,double width,double height,
                                 AnimationDirector animations,SnapshotMotion motion,long now){
        var origin=camera.getOrigin(width,height);
        double zoom=camera.getZoom();
        for(var shot:animations.projectiles(now,motion)){
            var a=IsometricProjection.gridToScreen(shot.fromX(),shot.fromY(),camera.getDirection(),origin.getX(),origin.getY(),zoom);
            var b=IsometricProjection.gridToScreen(shot.toX(),shot.toY(),camera.getDirection(),origin.getX(),origin.getY(),zoom);
            boolean cannon="artillery".equals(shot.type());
            int angle=shotAngle(shot.fromX(),shot.fromY(),shot.toX(),shot.toY(),camera);
            double side=SpriteDirection.screenX(angle),vertical=SpriteDirection.screenY(angle);
            double sx=a.getX()+(cannon?31:12)*side*zoom;
            double sy=a.getY()+(cannon?-24+vertical*18:("tower".equals(shot.type())?-60:"horseArcher".equals(shot.type())?-43:-34)+vertical*8)*zoom;
            var f=CombatParticles.flight(sx,sy,b.getX(),b.getY()-18*zoom,(cannon?18:22)*zoom,shot.progress());
            double x=f.x(),y=f.y();
            if(!visible(x,y,width,height,30*zoom))continue;
            gc.save();
            if(cannon){
                var len=Math.hypot(f.vx(),f.vy());
                if(len>0){gc.setStroke(Color.web("#57534A",.27));gc.setLineWidth(2*zoom);
                    gc.strokeLine(x-f.vx()/len*12*zoom,y-f.vy()/len*12*zoom,x,y);}
                gc.setFill(Color.web("#3B332C"));gc.fillOval(x-3*zoom,y-3*zoom,6*zoom,6*zoom);
                gc.setFill(Color.web("#E6D6B7",.55));gc.fillOval(x-1.6*zoom,y-2*zoom,2*zoom,2*zoom);
            }else{
                double l=Math.hypot(f.vx(),f.vy());
                if(l>0){
                    gc.setStroke(Color.web("#634922"));gc.setLineWidth(Math.max(0.8,1.4*zoom));
                    gc.strokeLine(x-f.vx()/l*15*zoom,y-f.vy()/l*15*zoom,x,y);
                    gc.setFill(Color.web("#D2D0BA"));gc.fillOval(x-1.5*zoom,y-1.5*zoom,3*zoom,3*zoom);
                }
            }
            gc.restore();
        }
    }
    private void drawImpacts(GraphicsContext gc,Camera camera,double width,double height,
                             AnimationDirector animations,SnapshotMotion motion,long now){
        var origin=camera.getOrigin(width,height);double zoom=camera.getZoom();
        for(var hit:animations.impacts(now,motion)){
            var b=IsometricProjection.gridToScreen(hit.x(),hit.y(),camera.getDirection(),origin.getX(),origin.getY(),zoom);
            if(!visible(b.getX(),b.getY(),width,height,100*zoom))continue;
            gc.save();gc.translate(b.getX(),b.getY()-18*zoom);gc.scale(zoom,zoom);
            CombatFxRenderer.particles(gc,CombatParticles.impact(hit.kind(),hit.seed(),hit.progress()));gc.restore();
        }
    }

    public EntityRenderer.RenderStats lastStats(){return entityRenderer.lastStats();}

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
