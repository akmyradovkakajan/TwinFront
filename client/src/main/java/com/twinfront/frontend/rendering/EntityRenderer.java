
package com.twinfront.frontend.rendering;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.image.Image;

public final class EntityRenderer {
    private final AssetManager assets;
    private final FortificationSprites fortificationSprites;
    private final java.util.Map<Long,PreviewMap.MapObject> fortificationGrid=new java.util.HashMap<>();
    public EntityRenderer(AssetManager assets) { this.assets = assets; this.fortificationSprites=new FortificationSprites(assets); }

    public record Pose(PreviewMap.MapObject object,double gridX,double gridY,boolean selected,
                       int maxHp,int buildTicks,int requiredBuildTicks,boolean complete,String facing,boolean moving,long timeNanos,
                       AnimationDirector.Visual visual,double deathProgress,String identity,
                       AnimationDirector.Visual previousVisual,double poseMix) {
        public Pose(PreviewMap.MapObject object,double gridX,double gridY,boolean selected,
                    int maxHp,int buildTicks,int requiredBuildTicks,boolean complete,String facing,boolean moving,long timeNanos,
                    AnimationDirector.Visual visual,double deathProgress){
            this(object,gridX,gridY,selected,maxHp,buildTicks,requiredBuildTicks,complete,facing,moving,timeNanos,
                    visual,deathProgress,object.type()+":"+object.x()+":"+object.y(),null,1);
        }
        public Pose(PreviewMap.MapObject object,double gridX,double gridY,boolean selected,
                    int maxHp,int buildTicks,int requiredBuildTicks,boolean complete,String facing,boolean moving,long timeNanos){
            this(object,gridX,gridY,selected,maxHp,buildTicks,requiredBuildTicks,complete,facing,moving,timeNanos,null,-1);
        }
        public Pose(PreviewMap.MapObject object,double gridX,double gridY){
            this(object,gridX,gridY,false,0,0,0,true,null,false,0L);
        }
    }
    public record RenderStats(int submittedUnits,int visibleUnits,int submittedObjects) {}
    private RenderStats lastStats=new RenderStats(0,0,0);
    public RenderStats lastStats(){return lastStats;}
    private record DrawItem(
            PreviewMap.MapObject object,
            double x,
            double y,
            double depth, Pose pose
    ) {}

    public void render(
            GraphicsContext gc,
            Camera camera,
            List<PreviewMap.MapObject> objects,
            double width,
            double height) {

        renderPosed(gc,camera,objects.stream().map(o->new Pose(o,o.x(),o.y())).toList(),width,height);
    }

    public void renderPosed(GraphicsContext gc, Camera camera, List<Pose> objects,
                            double width,double height) {
        List<DrawItem> items = new ArrayList<>();
        fortificationGrid.clear();
        for(var pose:objects){
            var o=pose.object();
            if(pose.deathProgress()<0&&o.hp()>0&&FortificationVisual.rotatable(o.type()))
                fortificationGrid.put(FortificationArt.cell(o.x(),o.y()),o);
        }

        Point2D origin = camera.getOrigin(width, height);

        double zoom = camera.getZoom();

        double margin=320*zoom;
        int submitted=0,visible=0;
        int direction=camera.getDirection();
        double max=IsometricProjection.MAP_SIZE-1;
        for (Pose pose : objects) {
            var object=pose.object();
            double centerX=pose.gridX()+(object.width()-1)/2.0;
            double centerY=pose.gridY()+(object.height()-1)/2.0;

            // Same arithmetic as IsometricProjection; avoid two temporary points per object.
            double u=switch(direction){case 0->centerX;case 1->max-centerY;case 2->max-centerX;default->centerY;};
            double v=switch(direction){case 0->centerY;case 1->centerX;case 2->max-centerY;default->max-centerX;};
            double sx=origin.getX()+(u-v)*IsometricProjection.TILE_WIDTH/2*zoom;
            double sy=origin.getY()+(u+v)*IsometricProjection.TILE_HEIGHT/2*zoom;
            if(sx<-margin||sx>width+margin||sy<-margin||sy>height+margin)continue;
            if("units".equals(object.category())&&object.hp()>0&&pose.deathProgress()<0){
                submitted++;
                if(sx>=0&&sx<=width&&sy>=0&&sy<=height)visible++;
            }
            double depth=sy+(object.width()+object.height())*IsometricProjection.TILE_HEIGHT*zoom/4.0;

            items.add(new DrawItem(
                    object,
                    sx,
                    sy,
                    depth, pose
            ));
        }

        lastStats=new RenderStats(submitted,visible,items.size());
        items.sort(
                Comparator.comparingDouble(DrawItem::depth)
                        .thenComparingDouble(DrawItem::x)
        );

        for (DrawItem item : items) {

            gc.save();

            gc.translate(item.x(), item.y());
            gc.scale(zoom, zoom);

            String facing=item.pose().visual()==null?item.pose().facing():item.pose().visual().facing();
            int view=FortificationVisual.angle(item.object().type(),item.object().rotationDegrees(),camera.getDirection());
            if("units".equals(item.object().category())&&facing!=null){
                var o=item.object();
                String path=o.category()+"/"+o.faction()+"/"+o.type()+".png";
                view=assets.resolveUnitAngle(path,SpriteDirection.angleForUnit(facing,camera.getDirection()));
            }
            if(item.pose().deathProgress()<0)drawGroundMarker(gc,item.pose());
            int arms=FortificationVisual.rotatable(item.object().type())&&item.pose().deathProgress()<0?
                    FortificationArt.screenMask(FortificationArt.connectedMask(item.object(),fortificationGrid),camera.getDirection()):
                    FortificationArt.straight(view);
            drawObject(gc,item.object(),view,camera.getDirection(),item.pose(),arms);
            drawEffects(gc,item.pose(),view);
            if(item.pose().deathProgress()<0)drawIndicators(gc,item.pose());

            gc.restore();
        }
    }

    private static void drawIndicators(GraphicsContext gc,Pose p){
        var o=p.object();
        if(o.slot()<=0)return;
        boolean building="buildings".equals(o.category());
        if(p.maxHp()>0 && (p.selected()||o.hp()<p.maxHp()||!p.complete())){
            double width=building?50:32,y=building?(o.width()+o.height())*8.0+3:7;
            double ratio=Math.max(0,Math.min(1,o.hp()/(double)p.maxHp()));
            gc.setFill(Color.web("#1A2020"));gc.fillRect(-width/2-1,y-1,width+2,6);
            gc.setFill(ratio>0.4?Color.web("#6BC66B"):Color.web("#DF6560"));gc.fillRect(-width/2,y,width*ratio,4);
            if(!p.complete()&&p.requiredBuildTicks()>0){
                double progress=Math.max(0,Math.min(1,p.buildTicks()/(double)p.requiredBuildTicks()));
                gc.setFill(Color.web("#151B20"));gc.fillRect(-width/2-1,y+7,width+2,5);
                gc.setFill(Color.web("#E7B852"));gc.fillRect(-width/2,y+8,width*progress,3);
            }
        }
    }

    /** Ownership is slot-based, not faction-based. Draw ground markers behind the sprites. */
    private void drawGroundMarker(GraphicsContext gc,Pose p){
        var o=p.object();
        if(o.slot()<=0)return;
        if(FortificationVisual.rotatable(o.type())&&!p.selected())return;
        Color c=p.selected()?Color.web("#FCE18A"):slotColor(o.slot());
        gc.setStroke(c);gc.setLineWidth(p.selected()?2.6:1.8);
        if("buildings".equals(o.category())){
            double w=(o.width()+o.height())*16.0;
            double h=(o.width()+o.height())*8.0;
            // All official building footprints are square. The diamond matches the grid projection.
            double[] xs={0,w,0,-w},ys={-h,0,h,0};
            gc.setFill(Color.color(c.getRed(),c.getGreen(),c.getBlue(),p.selected()?0.15:0.055));
            gc.fillPolygon(xs,ys,4);gc.strokePolygon(xs,ys,4);
        }else{
            double rx=switch(o.type()){case "horseArcher" -> 18;case "artillery" -> 24;default -> 12;};
            gc.setFill(Color.color(c.getRed(),c.getGreen(),c.getBlue(),p.selected()?0.25:0.12));
            gc.fillOval(-rx,-rx*0.35,rx*2,rx*0.7);
            gc.strokeOval(-rx,-rx*0.35,rx*2,rx*0.7);
        }
    }

    private record SpritePart(Image image,AssetManager.AnimationFrame frame,double w,double h,double foot,boolean mirror){}
    /** Retains the exact authored dimensions and anchor for every source cell, including the high-res idle. */
    private SpritePart part(String path,PreviewMap.MapObject object,int direction,AnimationDirector.Visual visual){
        return part(path,object,direction,visual,FortificationArt.straight(direction));
    }
    private SpritePart part(String path,PreviewMap.MapObject object,int direction,AnimationDirector.Visual visual,int arms){
        if(FortificationVisual.rotatable(object.type())){
            var aligned=fortificationSprites.image(object,direction,arms);
            if(aligned!=null)return new SpritePart(aligned,null,FortificationArt.WIDTH,FortificationArt.HEIGHT,FortificationArt.FOOT,false);
        }
        var exact=assets.getExactAngleImage(path,direction);
        var sprite=exact!=null?exact:assets.getImage(path);
        if(sprite==null)return null;
        boolean building="buildings".equals(object.category()),unit="units".equals(object.category());
        var frame=unit?assets.animationFrame(path,direction,visual):null;
        double ratio=sprite.getWidth()/sprite.getHeight(),w,h;
        if(building){
            w=(object.width()+object.height())*32.0;h=w/ratio;
        }else if(unit){
            double maxH=switch(object.type()){
                case "sultan","emperor"->64;case "horseArcher"->65;case "artillery"->54;default->49;
            };
            double maxW="artillery".equals(object.type())?82:72;
            h=Math.min(maxH,maxW/ratio);w=h*ratio;
        }else{
            boolean tree="tree".equals(object.type())||"wood".equals(object.type());
            h=Math.min(tree?112:48,(tree?82:56)/ratio);w=h*ratio;
        }
        double foot=building?(object.width()+object.height())*8.0:0;
        if(frame!=null){
            double reference=frame.directional()?switch(object.type()){
                case "artillery"->82;case "horseArcher"->65;case "sultan","emperor"->64;default->49;
            }:("artillery".equals(object.type())?w:h);
            double scale=reference/frame.reference();
            w=frame.size()*scale;h=w;foot+=frame.padding()*scale;
        }
        boolean mirror=(unit&&!(frame!=null?frame.directional():exact!=null)&&SpriteDirection.mirrorNeutralAngle(direction))
                ||(building&&FortificationVisual.mirror(object.type(),object.faction(),direction));
        return new SpritePart(sprite,frame,w,h,foot,mirror);
    }
    private static void paintPart(GraphicsContext gc,SpritePart p,double alpha){
        if(p==null||alpha<=0.002)return;
        gc.save();gc.setGlobalAlpha(gc.getGlobalAlpha()*AnimationQuality.clamp(alpha));
        if(p.mirror())gc.scale(-1,1);
        if(p.frame()!=null){
            var f=p.frame();
            gc.drawImage(f.image(),f.x(),f.y(),f.size(),f.size(),-p.w()/2,p.foot()-p.h(),p.w(),p.h());
        }else gc.drawImage(p.image(),-p.w()/2,p.foot()-p.h(),p.w(),p.h());
        gc.restore();
    }
    public void renderPlacementPreview(GraphicsContext gc,Camera camera,double width,double height,InteractionRules.Placement placement){
        if(placement==null||placement.ghost()==null)return;
        var o=placement.ghost();
        int angle=FortificationVisual.angle(o.type(),o.rotationDegrees(),camera.getDirection());
        int arms=FortificationArt.screenMask(FortificationArt.connectedMask(o,fortificationGrid),camera.getDirection());
        var sprite=part(o.category()+"/"+o.faction()+"/"+o.type()+".png",o,angle,null,arms);
        if(sprite==null)return;
        var origin=camera.getOrigin(width,height);
        double zoom=camera.getZoom();
        var pos=IsometricProjection.gridToScreen(o.x(),o.y(),camera.getDirection(),origin.getX(),origin.getY(),zoom);
        gc.save();gc.translate(pos.getX(),pos.getY());gc.scale(zoom,zoom);
        paintPart(gc,sprite,placement.valid()?.64:.35);gc.restore();
    }
    private static void paintBlend(GraphicsContext gc,SpritePart from,SpritePart to,double mix){
        if(to==null||mix<=0.002||from.equals(to)){paintPart(gc,from,1);return;}
        if(mix>=0.998){paintPart(gc,to,1);return;}
        var alpha=AnimationQuality.overlapWeights(mix);
        paintPart(gc,from,alpha.from());paintPart(gc,to,alpha.to());
    }
    private static void paintBuildingCollapse(GraphicsContext gc,SpritePart sprite,Pose pose){
        double t=pose.deathProgress(),w=sprite.w(),h=sprite.h();
        // Use the original artwork intact at the first instant. Every fragment samples
        // a contiguous region of that same directional texture at native resolution.
        if(t<.04){paintPart(gc,sprite,1);return;}
        var image=sprite.image();
        gc.save();if(sprite.mirror())gc.scale(-1,1);
        for(var f:BuildingCollapse.fragments(pose.identity(),t,w,h)){
            if(f.opacity()<=.002)continue;
            double fw=f.width()*w,fh=f.height()*h;
            double cx=-w/2+(f.left()+f.width()/2)*w+f.dx();
            double cy=sprite.foot()-h+(f.top()+f.height()/2)*h+f.dy();
            gc.save();
            gc.setGlobalAlpha(f.opacity());
            gc.translate(cx,cy);gc.rotate(f.angle());gc.scale(1,f.scaleY());
            gc.drawImage(image,f.left()*image.getWidth(),f.top()*image.getHeight(),
                    f.width()*image.getWidth(),f.height()*image.getHeight(),-fw/2,-fh/2,fw,fh);
            gc.restore();
        }
        gc.restore();
    }
    private void drawObject(GraphicsContext gc,PreviewMap.MapObject object,int direction,int cameraDirection,Pose pose,int arms){
        String path=object.category()+"/"+(object.faction().isBlank()?"":object.faction()+"/")+object.type()+".png";
        boolean building="buildings".equals(object.category()),unit="units".equals(object.category());
        SpritePart sprite=part(path,object,direction,pose.visual(),arms);
        if(sprite!=null){
            double w=sprite.w(),h=sprite.h(),shadowFoot=building?(object.width()+object.height())*8.0:0;
            double sw=FortificationVisual.rotatable(object.type())?32:building?w*.83:unit?Math.min(w,"horseArcher".equals(object.type())?46:"artillery".equals(object.type())?58:28):w*.82;
            double sh=building?Math.max(14,w*.16):unit?9:Math.max(8,w*.18);
            double side=SpriteDirection.screenX(direction),vertical=SpriteDirection.screenY(direction);
            boolean dying=pose.deathProgress()>=0;
            var collapse=dying?AnimationQuality.collapse(object.type(),building,pose.deathProgress(),side,h,sw/2):null;

            gc.save();
            if(dying)gc.setGlobalAlpha(collapse.opacity());
            CombatFxRenderer.shadow(gc,-sw/2,shadowFoot-sh*.68,sw,sh);
            gc.restore();

            if(dying&&building){
                paintBuildingCollapse(gc,sprite,pose);
                return; // particles are drawn separately over the fractured structure
            }
            gc.save();
            if(dying){
                gc.setGlobalAlpha(collapse.opacity());
                gc.translate(collapse.offsetX(),shadowFoot+collapse.offsetY());
                gc.rotate(collapse.tilt());gc.scale(collapse.scaleX(),collapse.scaleY());gc.translate(0,-shadowFoot);
            }else if(unit){
                var motion=AnimationQuality.unitMotion(object.type(),pose.visual(),pose.identity(),pose.timeNanos(),side,vertical);
                // Smooth the small body offsets at clip/direction changes as well as the sprite image.
                if(pose.previousVisual()!=null&&pose.poseMix()<1){
                    int priorAngle=assets.resolveUnitAngle(path,SpriteDirection.angleForUnit(pose.previousVisual().facing(),cameraDirection));
                    var before=AnimationQuality.unitMotion(object.type(),pose.previousVisual(),pose.identity(),pose.timeNanos(),
                            SpriteDirection.screenX(priorAngle),SpriteDirection.screenY(priorAngle));
                    double m=pose.poseMix();
                    motion=new AnimationQuality.Motion(lerp(before.x(),motion.x(),m),lerp(before.y(),motion.y(),m),
                            lerp(before.scaleX(),motion.scaleX(),m),lerp(before.scaleY(),motion.scaleY(),m),lerp(before.tilt(),motion.tilt(),m));
                }
                gc.translate(motion.x(),motion.y());gc.rotate(motion.tilt());gc.scale(motion.scaleX(),motion.scaleY());
            }
            if(building&&!pose.complete()){
                double progress=pose.requiredBuildTicks()>0?AnimationQuality.clamp(pose.buildTicks()/(double)pose.requiredBuildTicks()):0;
                gc.setGlobalAlpha(.4+.6*progress);
            }
            if(building&&!dying&&pose.timeNanos()!=0){
                var tint=CombatFxRenderer.tint(AnimationQuality.damageOpacity(object.hp(),pose.maxHp(),pose.complete()));
                if(tint!=null)gc.setEffect(tint);
            }
            if(dying||!unit||pose.visual()==null){
                paintPart(gc,sprite,1);
            }else if(pose.previousVisual()!=null&&pose.poseMix()<1){
                int priorAngle=assets.resolveUnitAngle(path,SpriteDirection.angleForUnit(pose.previousVisual().facing(),cameraDirection));
                var before=part(path,object,priorAngle,pose.previousVisual());
                if(before==null)paintPart(gc,sprite,1);else paintBlend(gc,before,sprite,pose.poseMix());
            }else{
                var blend=AnimationQuality.frames(pose.visual());
                if(blend.mix()>0){
                    var after=part(path,object,direction,blend.to());
                    paintBlend(gc,sprite,after,blend.mix());
                }else paintPart(gc,sprite,1);
            }
            gc.restore();
            gc.setEffect(null);
            if(building&&!dying&&pose.timeNanos()!=0){
                var damage=AnimationQuality.damage(object.hp(),pose.maxHp(),pose.complete());
                if(damage.ordinal()>=AnimationQuality.Damage.DAMAGED.ordinal())
                    CombatFxRenderer.particles(gc,CombatParticles.building(pose.identity(),object.type(),damage,pose.timeNanos(),w,h,shadowFoot));
            }
        } else {
            gc.save();
            if(pose.deathProgress()>=0)gc.setGlobalAlpha(1-AnimationQuality.smooth(pose.deathProgress()));
            switch (object.type()) {

            case "tree", "wood" -> drawTree(gc);

            case "boulder", "stone" ->
                    drawRock(gc, Color.web("#9A9A92"));

            case "gold" ->
                    drawRock(gc, Color.web("#D9AE36"));

            case "iron" ->
                    drawRock(gc, Color.web("#64737E"));

            case "food" -> drawFood(gc);

            case "keep" -> drawKeep(gc, object.slot());

            case "worker" -> drawWorker(gc, object.slot());
            case "sultan", "emperor" -> {
                gc.save(); gc.scale(1.2, 1.2); drawWorker(gc, object.slot()); gc.restore();
                gc.setFill(Color.GOLD); gc.fillText(object.type().equals("sultan") ? "S" : "E", -4, -43);
            }

            default -> {
                if("buildings".equals(object.category())){
                    double w=(object.width()+object.height())*16;
                    gc.setFill(Color.web("#152018",0.3));gc.fillOval(-w/2,-6,w,18);
                    gc.setFill(Color.web("#A99877"));gc.fillRect(-w/2,-36,w,40);
                    gc.setFill(slotColor(object.slot()));gc.fillPolygon(new double[]{-w/2-4,0,w/2+4},new double[]{-36,-58,-36},3);
                    gc.setFill(Color.web("#30291F"));gc.fillRect(-5,-16,10,20);
                    gc.setFill(Color.web("#F6DFA2"));gc.setFont(Font.font(10));gc.setTextAlign(javafx.scene.text.TextAlignment.CENTER);
                    gc.fillText(InteractionRules.label(object.type()),0,-41);
                } else {
                    drawWorker(gc,object.slot());
                    gc.setFill(Color.web("#F6DFA2"));gc.setFont(Font.font(9));gc.setTextAlign(javafx.scene.text.TextAlignment.CENTER);
                    gc.fillText(InteractionRules.label(object.type()),0,-46);
                }
            }
        }
            gc.restore();
        }

        if (object.amount() > 0) {

            gc.setFill(Color.web("#172018", 0.85));
            gc.fillRoundRect(-23, 10, 46, 13, 4, 4);

            gc.setFill(Color.WHITE);
            gc.setFont(Font.font(9));

            gc.fillText(
                    object.type().toUpperCase(),
                    -19, 20
            );
        }
    }

    private static double lerp(double a,double b,double t){return a+(b-a)*AnimationQuality.clamp(t);}
    private void drawEffects(GraphicsContext gc,Pose p,int direction){
        var o=p.object();
        if(p.deathProgress()>=0){
            boolean building="buildings".equals(o.category());
            double radius=building?Math.max(18,(o.width()+o.height())*10.0):"horseArcher".equals(o.type())?22:15;
            gc.save();gc.translate(0,building?(o.width()+o.height())*7.0:0);
            CombatFxRenderer.particles(gc,CombatParticles.collapse(p.identity(),building,p.deathProgress(),radius));
            gc.restore();
            return;
        }
        var v=p.visual();if(v==null)return;
        double side=SpriteDirection.screenX(direction),vertical=SpriteDirection.screenY(direction);
        if(v.clip()==AnimationDirector.Clip.WORK&&v.actionProgress()>=0.5){
            double t=(v.actionProgress()-.5)*2;
            gc.save();gc.translate(side*12,vertical*6);
            CombatFxRenderer.particles(gc,CombatParticles.work(p.identity(),t));gc.restore();
        }
        if(v.hitProgress()<1){
            // A small non-bloody hit glint only for a real server HP decrease.
            double t=v.hitProgress();
            gc.save();gc.translate(0,"buildings".equals(o.category())?-30:-23);
            CombatFxRenderer.particles(gc,CombatParticles.impact(AnimationDirector.ImpactKind.MELEE,p.identity(),t));
            gc.restore();
        }
    }

    private void drawTree(GraphicsContext gc) {

        gc.setFill(Color.web("#152718", 0.3));
        gc.fillOval(-16, -4, 32, 12);

        gc.setFill(Color.web("#67472E"));
        gc.fillRect(-3, -27, 6, 29);

        gc.setFill(Color.web("#24492A"));
        gc.fillOval(-21, -48, 42, 35);

        gc.setFill(Color.web("#477640"));
        gc.fillOval(-18, -52, 29, 28);

        gc.setFill(Color.web("#60894A"));
        gc.fillOval(-10, -49, 18, 16);
    }

    private void drawRock(
            GraphicsContext gc, Color color) {

        gc.setFill(Color.web("#202020", 0.25));
        gc.fillOval(-18, -3, 36, 12);

        gc.setFill(color.darker());

        gc.fillPolygon(
                new double[]{-19, -10, 10, 19, 10, -8},
                new double[]{-5, -24, -29, -9, 5, 6},
                6
        );

        gc.setFill(color);

        gc.fillPolygon(
                new double[]{-19, -10, 10, 7, -4},
                new double[]{-5, -24, -29, -12, -2},
                5
        );
    }

    private void drawFood(GraphicsContext gc) {

        gc.setFill(Color.web("#896A36"));
        gc.fillOval(-17, -7, 34, 14);

        gc.setStroke(Color.web("#F0D36A"));
        gc.setLineWidth(2);

        for (int i = -12; i <= 12; i += 4) {

            gc.strokeLine(i, 0, i - 3, -15);
        }
    }

    private void drawKeep(
            GraphicsContext gc, int slot) {

        Color team = slotColor(slot);

        // 3 x 3 tile footprint.

        gc.setFill(Color.web("#C6BDA9", 0.7));

        gc.fillPolygon(
                new double[]{0, 96, 0, -96},
                new double[]{-48, 0, 48, 0},
                4
        );

        gc.setFill(Color.web("#8F887A"));
        gc.fillOval(-53, 3, 106, 29);

        gc.setFill(Color.web("#C8BDA5"));
        gc.fillRect(-38, -57, 76, 70);

        gc.setFill(Color.web("#8A8274"));

        gc.fillPolygon(
                new double[]{38, 52, 52, 38},
                new double[]{-57, -72, -3, 13},
                4
        );

        gc.setFill(Color.web("#DED3BA"));

        gc.fillPolygon(
                new double[]{-38, -24, 52, 38},
                new double[]{-57, -72, -72, -57},
                4
        );

        // Towers.

        drawTower(gc, -49, -12, team);
        drawTower(gc, 49, -12, team);

        // Main gate.

        gc.setFill(Color.web("#44392C"));
        gc.fillRoundRect(-12, -21, 24, 34, 12, 12);

        // Faction colour.

        gc.setFill(team);
        gc.fillRect(-8, -49, 16, 22);

        gc.setStroke(Color.web("#E4D2A4"));
        gc.strokeRect(-8, -49, 16, 22);
    }

    private void drawTower(
            GraphicsContext gc,
            double x,
            double y,
            Color team) {

        gc.setFill(Color.web("#AFA593"));
        gc.fillRect(x - 13, y - 54, 26, 64);

        gc.setStroke(Color.web("#817968"));
        gc.strokeRect(x - 13, y - 54, 26, 64);

        gc.setFill(team);

        gc.fillPolygon(
                new double[]{x - 17, x, x + 17},
                new double[]{y - 54, y - 76, y - 54},
                3
        );
    }

    private void drawWorker(
            GraphicsContext gc, int slot) {

        gc.setFill(Color.web("#152018", 0.35));
        gc.fillOval(-8, -3, 16, 8);

        gc.setStroke(Color.web("#3E3025"));
        gc.setLineWidth(3);

        gc.strokeLine(-3, -6, -4, 0);
        gc.strokeLine(3, -6, 4, 0);

        gc.setFill(slotColor(slot));
        gc.fillRoundRect(-6, -22, 12, 17, 4, 4);

        gc.setFill(Color.web("#DFC3A0"));
        gc.fillOval(-4, -29, 8, 8);

        gc.setFill(Color.web("#695848"));
        gc.fillOval(-5, -31, 10, 5);
    }

    private Color slotColor(int slot) {

        return slot == 1
                ? Color.web("#B94E3D")
                : Color.web("#456EAE");
    }
}
