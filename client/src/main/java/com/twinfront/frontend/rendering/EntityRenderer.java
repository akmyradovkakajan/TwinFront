
package com.twinfront.frontend.rendering;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;

public final class EntityRenderer {
    private final AssetManager assets;
    public EntityRenderer(AssetManager assets) { this.assets = assets; }

    public record Pose(PreviewMap.MapObject object,double gridX,double gridY,boolean selected,
                       int maxHp,int buildTicks,int requiredBuildTicks,boolean complete,String facing,boolean moving,long timeNanos,
                       AnimationDirector.Visual visual,double deathProgress) {
        public Pose(PreviewMap.MapObject object,double gridX,double gridY,boolean selected,
                    int maxHp,int buildTicks,int requiredBuildTicks,boolean complete,String facing,boolean moving,long timeNanos){
            this(object,gridX,gridY,selected,maxHp,buildTicks,requiredBuildTicks,complete,facing,moving,timeNanos,null,-1);
        }
        public Pose(PreviewMap.MapObject object,double gridX,double gridY){
            this(object,gridX,gridY,false,0,0,0,true,null,false,0L);
        }
    }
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

        Point2D origin = camera.getOrigin(width, height);

        double zoom = camera.getZoom();

        double margin=320*zoom;
        for (Pose pose : objects) {
            var object=pose.object();
            double centerX=pose.gridX()+(object.width()-1)/2.0;
            double centerY=pose.gridY()+(object.height()-1)/2.0;

            Point2D screen =
                    IsometricProjection.gridToScreen(
                            centerX, centerY,
                            camera.getDirection(),
                            origin.getX(),
                            origin.getY(),
                            zoom
                    );

            // Avoid sorting or drawing off-screen decorations/units.
            if(screen.getX()<-margin||screen.getX()>width+margin
                    ||screen.getY()<-margin||screen.getY()>height+margin)continue;
            double depth = screen.getY()
                    + (object.width() + object.height())
                    * IsometricProjection.TILE_HEIGHT
                    * zoom / 4.0;

            items.add(new DrawItem(
                    object,
                    screen.getX(),
                    screen.getY(),
                    depth, pose
            ));
        }

        items.sort(
                Comparator.comparingDouble(DrawItem::depth)
                        .thenComparingDouble(DrawItem::x)
        );

        for (DrawItem item : items) {

            gc.save();
            if(item.pose().deathProgress()>=0)gc.setGlobalAlpha(1-item.pose().deathProgress());

            gc.translate(item.x(), item.y());
            gc.scale(zoom, zoom);

            String facing=item.pose().visual()==null?item.pose().facing():item.pose().visual().facing();
            int view=camera.getDirection()*90;
            if("units".equals(item.object().category())&&facing!=null){
                var o=item.object();
                String path=o.category()+"/"+o.faction()+"/"+o.type()+".png";
                view=assets.resolveUnitAngle(path,SpriteDirection.angleForUnit(facing,camera.getDirection()));
            }
            if(item.pose().deathProgress()<0)drawGroundMarker(gc,item.pose());
            drawObject(gc,item.object(),view,item.pose());
            if(item.pose().deathProgress()<0)drawIndicators(gc,item.pose());
            drawEffects(gc,item.pose(),view);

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

    private void drawObject(
            GraphicsContext gc,
            PreviewMap.MapObject object, int direction, Pose pose) {

        String path = object.category() + "/" +
                (object.faction().isBlank() ? "" : object.faction() + "/") + object.type() + ".png";
        var exact = assets.getExactAngleImage(path, direction);
        var sprite = exact != null ? exact : assets.getImage(path);
        var baseSprite=sprite;
        boolean isUnit="units".equals(object.category());
        var deathFrame=isUnit&&pose.deathProgress()>=0?assets.deathFrame(path,direction,pose.deathProgress()):null;
        var frame=deathFrame!=null?deathFrame:isUnit?assets.animationFrame(path,direction,pose.visual()):null;
        boolean animated=frame!=null&&baseSprite!=null;
        boolean authored=animated&&frame.directional();
        boolean liveAnimation=animated&&deathFrame==null&&pose.visual()!=null
                &&pose.visual().clip()!=AnimationDirector.Clip.IDLE;
        if (sprite != null) {
            boolean building="buildings".equals(object.category()), unit="units".equals(object.category());
            double w,h;
            double naturalRatio=baseSprite.getWidth()/baseSprite.getHeight();
            if(building){
                w=(object.width()+object.height())*32.0;
                h=w/naturalRatio;
            }else if(unit){
                double maxH=switch(object.type()){
                    case "sultan","emperor" -> 64;
                    case "horseArcher" -> 65;
                    case "artillery" -> 54;
                    default -> 49;
                };
                double maxW="artillery".equals(object.type())?82:72;
                h=Math.min(maxH,maxW/naturalRatio);w=h*naturalRatio;
            }else{
                boolean tree="tree".equals(object.type())||"wood".equals(object.type());
                double maxW=tree?82:56,maxH=tree?112:48;
                h=Math.min(maxH,maxW/naturalRatio);w=h*naturalRatio;
            }
            double foot=building?(object.width()+object.height())*8.0:0;
            double shadowFoot=foot;
            // Draw a cell from the atlas at the original scale; all poses share one baseline.
            if(animated){
                // Directional sprites have one transparent square cell, not a tight crop.
                // Use the desired rendered height (or cannon width) for their shared reference.
                double reference=authored?switch(object.type()){
                    case "artillery" -> 82;
                    case "horseArcher" -> 65;
                    case "sultan","emperor" -> 64;
                    default -> 49;
                }:("artillery".equals(object.type())?w:h);
                double scale=reference/frame.reference();
                w=frame.size()*scale;h=frame.size()*scale;
                foot+=frame.padding()*scale;
            }
            // Ground shadow does not move with the small visual walk bob.
            double sw=building?w*0.83:unit?Math.min(w,"horseArcher".equals(object.type())?46:"artillery".equals(object.type())?58:28):w*0.82;
            double sh=building?Math.max(14,w*0.16):unit?9:Math.max(8,w*0.18);
            gc.setFill(Color.web("#142318",0.26));gc.fillOval(-sw/2,shadowFoot-sh*0.68,sw,sh);
            double gait=liveAnimation&&pose.visual().clip()==AnimationDirector.Clip.WALK?pose.visual().actionProgress():0;
            // Gentle continuous bob follows the same gait phase, avoiding an independent jitter.
            double bob=unit&&pose.moving()&&liveAnimation&&(!authored||frame.size()==512)?("horseArcher".equals(object.type())?1.15:0.45)
                    *Math.abs(Math.sin(gait*2*Math.PI)):0;
            gc.save();
            if(pose.deathProgress()>=0){
                double t=pose.deathProgress();
                if(unit&&deathFrame==null){gc.rotate((SpriteDirection.mirrorNeutralAngle(direction)?-1:1)*t*80);gc.scale(1,1-0.35*t);}
                if(building){gc.translate(0,Math.min(h*0.25,30)*t);gc.scale(1,1-0.40*t);}
            }
            if(building&&!pose.complete()){
                double progress=pose.requiredBuildTicks()>0?Math.max(0,Math.min(1,pose.buildTicks()/(double)pose.requiredBuildTicks())):0;
                gc.setGlobalAlpha(0.4+0.6*progress);
            }
            // Neutral images face screen-right. Mirror only as a temporary left/right fallback.
            // True four-direction PNGs, when present, are always drawn exactly as authored.
            if(unit&&!(animated?frame.directional():exact!=null)&&SpriteDirection.mirrorNeutralAngle(direction)) gc.scale(-1,1);
            double recoil=0;
            if(pose.visual()!=null&&pose.visual().clip()==AnimationDirector.Clip.ATTACK&&"artillery".equals(object.type()))
                recoil=pose.visual().actionProgress()>=AnimationDirector.RELEASE
                        ?4*Math.exp(-9*(pose.visual().actionProgress()-AnimationDirector.RELEASE)):0;
            double recoilX=recoil*SpriteDirection.screenX(direction),recoilY=recoil*SpriteDirection.screenY(direction)*0.5;
            if(animated)gc.drawImage(frame.image(),frame.x(),frame.y(),frame.size(),frame.size(),-w/2-recoilX,foot-h-bob-recoilY,w,h);
            else gc.drawImage(sprite,-w/2-recoilX,foot-h-bob-recoilY,w,h);
            gc.restore();
        } else switch (object.type()) {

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

    private void drawEffects(GraphicsContext gc,Pose p,int direction){
        if(p.deathProgress()>=0){
            dust(gc,p.deathProgress(),"buildings".equals(p.object().category())?38:15);
            return;
        }
        var v=p.visual();
        if(v==null)return;
        double side=SpriteDirection.screenX(direction),vertical=SpriteDirection.screenY(direction);
        if(v.clip()==AnimationDirector.Clip.WORK&&v.actionProgress()>=0.5){
            double t=(v.actionProgress()-0.5)*2;
            gc.save();gc.translate(side*12,vertical*6);dust(gc,t,10);gc.restore();
        }
        if(v.clip()==AnimationDirector.Clip.ATTACK&&v.actionProgress()>=AnimationDirector.RELEASE&&"artillery".equals(p.object().type())){
            double t=Math.max(0,(v.actionProgress()-AnimationDirector.RELEASE)/(1-AnimationDirector.RELEASE));
            var o=p.object();
            String path=o.category()+"/"+o.faction()+"/"+o.type()+".png";
            boolean authored=assets.getExactAngleImage(path,direction)!=null;
            gc.save();gc.translate(side*(authored?31:27),-24+vertical*18);
            gc.setFill(Color.web("#F9CC72",Math.max(0,0.85-t*3)));
            gc.fillOval(-5,-5,10,10);
            gc.setFill(Color.web("#B8B4A6",Math.max(0,0.52*(1-t))));
            gc.fillOval(side*7-9-8*t,-8-8*t,18+16*t,16+12*t);
            gc.restore();
        }
        if(v.hitProgress()<1){
            double t=v.hitProgress();
            gc.setStroke(Color.web("#F5D7A1",0.7*(1-t)));gc.setLineWidth(1.5);
            for(int i=0;i<4;i++){
                double a=i*Math.PI/2+0.4,r=6+11*t;
                gc.strokeLine(Math.cos(a)*r,-23+Math.sin(a)*r,
                        Math.cos(a)*(r+5),-23+Math.sin(a)*(r+5));
            }
        }
    }
    private static void dust(GraphicsContext gc,double t,double radius){
        double alpha=Math.max(0,0.32*(1-t));
        gc.setFill(Color.web("#C2B39A",alpha));
        for(int i=0;i<5;i++){
            double x=(i-2)*radius*0.34*(0.4+t);
            double r=2+radius*0.16*t;
            gc.fillOval(x-r,-(i%2)*2-8*t-r,r*2,r*1.3);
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
