package com.twinfront.frontend.rendering;

import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.*;
import javafx.scene.effect.ColorAdjust;
import java.util.List;

/** Uses soft gradients and bounded particle batches; no replacement of the original realistic sprites. */
final class CombatFxRenderer {
    private CombatFxRenderer(){}
    private static RadialGradient gradient(Color a,Color b,Color c){
        return new RadialGradient(0,0,.5,.5,.5,true,CycleMethod.NO_CYCLE,
                new Stop(0,a),new Stop(.48,b),new Stop(1,c));
    }
    private static final Paint SMOKE=gradient(Color.web("#77716B",.87),Color.web("#59564F",.52),Color.web("#77716B",0));
    private static final Paint DUST=gradient(Color.web("#C6B08B",.85),Color.web("#A38B6B",.45),Color.web("#BAA181",0));
    private static final Paint FLASH=gradient(Color.web("#FFF7CC"),Color.web("#F7AD4C",.68),Color.web("#E0742D",0));
    private static final Paint SHADOW=gradient(Color.web("#0B1713",.45),Color.web("#142018",.26),Color.web("#142018",0));
    private static final Paint FIRE=new LinearGradient(0,1,0,0,true,CycleMethod.NO_CYCLE,
            new Stop(0,Color.web("#FFF0A6",.95)),new Stop(.35,Color.web("#F8B43D",.88)),
            new Stop(.72,Color.web("#EA682C",.72)),new Stop(1,Color.web("#D44124",0)));
    private static final Paint CHIP=Color.web("#9D8D73");
    private static final Paint CHIP_LIGHT=Color.web("#D1BE9B");
    private static final Paint SPARK=Color.web("#FFD08A");
    private static final ColorAdjust[] DAMAGE_TINT=new ColorAdjust[9];
    static {
        for(int i=1;i<DAMAGE_TINT.length;i++){
            double n=i/8.0;
            DAMAGE_TINT[i]=new ColorAdjust(0,-0.25*n,-0.20*n,0.08*n);
        }
    }
    static ColorAdjust tint(double opacity){
        int i=(int)Math.round(AnimationQuality.clamp(opacity)*8);return DAMAGE_TINT[i];
    }
    static void shadow(GraphicsContext gc,double x,double y,double w,double h){
        gc.setFill(SHADOW);gc.fillOval(x,y,w,h);
    }
    static void particles(GraphicsContext gc,List<CombatParticles.Particle> particles){
        if(particles.isEmpty())return;
        double alpha=gc.getGlobalAlpha();
        gc.save();
        for(var p:particles){
            gc.setGlobalAlpha(alpha*p.opacity());
            double w=p.width(),h=p.height(),x=p.x(),y=p.y();
            switch(p.kind()){
                case SMOKE,DUST,FLASH -> {
                    gc.setFill(switch(p.kind()){case SMOKE->SMOKE;case DUST->DUST;default->FLASH;});
                    gc.fillOval(x-w/2,y-h/2,w,h);
                }
                case SPARK -> {
                    gc.save();gc.translate(x,y);gc.rotate(p.rotation());
                    gc.setFill(SPARK);gc.fillOval(-w/2,-h/2,w,h);gc.restore();
                }
                case DEBRIS -> {
                    gc.save();gc.translate(x,y);gc.rotate(p.rotation());
                    gc.setFill(CHIP);gc.fillPolygon(new double[]{-w/2,w/3,w/2,-w/4},new double[]{-h/3,-h/2,h/3,h/2},4);
                    gc.setStroke(CHIP_LIGHT);gc.setLineWidth(.65);gc.strokeLine(-w/2,-h/3,w/3,-h/2);gc.restore();
                }
                case FLAME -> {
                    gc.setFill(FIRE);
                    gc.beginPath();gc.moveTo(x-w*.48,y+h*.42);
                    gc.bezierCurveTo(x-w*.64,y-h*.10,x+w*.23,y-h*.12,x+w*.10,y-h*.58);
                    gc.bezierCurveTo(x+w*.30,y-h*.22,x+w*.55,y+h*.05,x+w*.44,y+h*.42);
                    gc.quadraticCurveTo(x,y+h*.64,x-w*.48,y+h*.42);gc.closePath();gc.fill();
                }
            }
        }
        gc.restore();
    }
}
