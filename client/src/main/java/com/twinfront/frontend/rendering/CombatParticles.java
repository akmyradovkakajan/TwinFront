package com.twinfront.frontend.rendering;

import java.util.*;

/** Small deterministic batches. Positions are sprite-local pixels, not game units. */
public final class CombatParticles {
    private CombatParticles(){}
    public enum Kind { SMOKE, DUST, FLASH, SPARK, DEBRIS, FLAME }
    public record Particle(Kind kind,double x,double y,double width,double height,double opacity,double rotation){}
    private static final int MAX_PER_BATCH=30;
    private static double n(String s,int i){return AnimationQuality.noise(s,i);}
    private static double clamp(double a){return AnimationQuality.clamp(a);}
    private static void add(List<Particle> out,Kind kind,double x,double y,double w,double h,double a,double r){
        if(out.size()<MAX_PER_BATCH&&a>0.008&&w>0&&h>0)
            out.add(new Particle(kind,x,y,w,h,clamp(a),r));
    }
    public static List<Particle> muzzle(String seed,double progress,double side,double vertical){
        double t=clamp(progress);var out=new ArrayList<Particle>();
        double flash=1-AnimationQuality.smooth(t/0.12);
        add(out,Kind.FLASH,side*2,vertical*2,25+12*t,18+6*t,flash,0);
        for(int i=0;i<6;i++){
            double p=clamp(t-i*0.045), a=(1-AnimationQuality.smooth(p))*Math.min(1,t*22+0.2);
            if(t<i*0.045)continue;
            double drift=side*(6+26*p)+((n(seed,i)-0.5)*11)*p, rise=vertical*8*p-16*p;
            add(out,Kind.SMOKE,drift,rise,11+23*p+6*n(seed,i+7),10+19*p,0.58*a*(1-AnimationQuality.smooth((t-.8)/.2)),0);
        }
        if(t<0.26)for(int i=0;i<5;i++){
            double p=t/0.26, dx=(7+11*n(seed,10+i))*p;
            add(out,Kind.SPARK,side*dx+(n(seed,15+i)-0.5)*12*p,vertical*dx-7*p,6,1.6,0.8*(1-p),Math.toDegrees(Math.atan2(vertical-0.2,side)));
        }
        return out;
    }
    public static List<Particle> impact(AnimationDirector.ImpactKind kind,String seed,double progress){
        double t=clamp(progress);var out=new ArrayList<Particle>();
        if(kind==AnimationDirector.ImpactKind.CANNON){
            add(out,Kind.FLASH,0,-4,34,24,0.85*(1-AnimationQuality.smooth(t/0.13)),0);
            for(int i=0;i<8;i++){
                double a=i*Math.PI/4+n(seed,i)*0.4;
                double x=Math.cos(a)*(7+25*t),y=Math.sin(a)*(4+12*t)-13*t;
                add(out,Kind.DUST,x,y,11+24*t,9+16*t,0.48*(1-AnimationQuality.smooth(t)),0);
            }
            for(int i=0;i<6;i++){
                double a=n(seed,i+20)*Math.PI*2;
                double dx=Math.cos(a)*(12+20*n(seed,i+30))*t;
                double dy=Math.sin(a)*12*t-65*t*(1-t);
                add(out,Kind.DEBRIS,dx,dy,3.2+2*n(seed,i+40),3,0.83*(1-t),a*57+t*210);
            }
            for(int i=0;i<4;i++){
                double p=clamp(t*1.2-i*0.055);
                add(out,Kind.SMOKE,(n(seed,60+i)-0.5)*34*p,-12-30*p,16+24*p,13+26*p,0.37*(1-p)*(1-AnimationQuality.smooth((t-.8)/.2)),0);
            }
        }else{
            double power=kind==AnimationDirector.ImpactKind.MELEE?1:0.65;
            add(out,Kind.FLASH,0,-3,15*power,12*power,0.64*(1-AnimationQuality.smooth(t/0.22)),0);
            for(int i=0;i<5;i++){
                double a=n(seed,2+i)*Math.PI*2;
                add(out,Kind.SPARK,Math.cos(a)*17*t*power,Math.sin(a)*12*t-4*t,5*power,1.4,0.7*(1-t),a*57.3);
            }
            if(kind==AnimationDirector.ImpactKind.ARROW)add(out,Kind.DUST,0,2,7+10*t,5+7*t,0.32*(1-t),0);
        }
        return out;
    }
    public static List<Particle> collapse(String seed,boolean building,double progress,double radius){
        double t=clamp(progress);var out=new ArrayList<Particle>();
        double cloud=AnimationQuality.smooth(t/0.12)*(1-AnimationQuality.smooth((t-0.22)/0.78));
        int count=building?9:5;
        for(int i=0;i<count;i++){
            double a=i*Math.PI*2/count+n(seed,i)*0.3;
            double x=Math.cos(a)*radius*(0.22+t*0.64),y=Math.sin(a)*radius*0.29*t-16*t;
            add(out,Kind.DUST,x,y,8+radius*0.55*t,7+radius*0.29*t,(building?0.55:0.34)*cloud,0);
        }
        if(building){
            // Dense ground dust and larger stone debris outlive the collapsing roof,
            // while the original cut-up artwork supplies the main falling masonry.
            double fade=1-AnimationQuality.smooth((t-.72)/.28);
            double dust=AnimationQuality.smooth(t/.17)*fade;
            for(int i=0;i<7;i++){
                double a=i*Math.PI*2/7+n(seed,50+i)*.4;
                add(out,Kind.DUST,Math.cos(a)*radius*(.3+.72*t),Math.sin(a)*radius*.31-12*t,
                        radius*(.58+.58*t),radius*(.36+.31*t),.75*dust,0);
            }
            for(int i=0;i<12;i++){
                double a=n(seed,20+i)*Math.PI*2;
                double travel=smoothFall(t);
                double stoneSize=3+Math.min(12,radius*.13)*n(seed,32+i);
                add(out,Kind.DEBRIS,Math.cos(a)*radius*travel,Math.sin(a)*radius*.29*travel-38*4*travel*(1-travel),
                        stoneSize,stoneSize*.72,.92*fade*AnimationQuality.smooth(t/.1),a*57.3+travel*180);
            }
            add(out,Kind.SMOKE,0,-radius*.43*t,radius*(.75+.36*t),radius*(.48+.32*t),.49*dust,0);
        }
        return out;
    }
    private static double smoothFall(double t){return AnimationQuality.smooth(t/0.68);}
    /** Persistent HP-driven smoke/fire, no fire damage or simulated destruction. */
    public static List<Particle> building(String seed,String type,AnimationQuality.Damage damage,long now,double w,double h,double foot){
        var out=new ArrayList<Particle>();
        if(damage.ordinal()<AnimationQuality.Damage.DAMAGED.ordinal())return out;
        boolean critical=damage==AnimationQuality.Damage.CRITICAL;
        int sources=critical?2:1;
        for(int j=0;j<sources;j++){
            double x=(j==0?-1:1)*w*(0.16+0.07*n(seed,40+j));
            double y=foot-h*(0.38+0.15*n(seed,50+j));
            String source=seed+":"+j;
            for(int i=0;i<4;i++){
                double p=(AnimationQuality.phase(source,now,2_650_000_000L)+i/4.0)%1;
                double alpha=Math.sin(Math.PI*p)*0.52*(critical?1:0.70);
                double size=(w>120?1.2:1)*(11+21*p);
                add(out,Kind.SMOKE,x+9*p+Math.sin(p*5+i)*4,y-34*p,size,size*0.86,alpha,0);
            }
            // Masonry walls do not magically burn. Critical occupied buildings can burn inside/at roofs.
            if(critical&&!"wall".equals(type)){
                double flicker=0.75+0.25*Math.sin(AnimationQuality.phase(source,now,570_000_000L)*Math.PI*2);
                add(out,Kind.FLASH,x,y+2,22,17,0.17*flicker,0);
                add(out,Kind.FLAME,x,y-6*flicker,11+2*flicker,14+7*flicker,0.82,0);
                double p=AnimationQuality.phase(source,now,1_300_000_000L);
                add(out,Kind.SPARK,x+5*p,y-16*p,2,3,0.65*Math.sin(Math.PI*p),0);
            }
        }
        return out;
    }
    public static List<Particle> work(String seed,double progress){
        var out=new ArrayList<Particle>();
        double t=clamp(progress);
        for(int i=0;i<4;i++){
            add(out,Kind.DUST,(i-1.5)*7*t,-4*t-2*n(seed,i),5+7*t,4+3*t,0.27*(1-t),0);
        }return out;
    }
    public record Flight(double x,double y,double vx,double vy){}
    /** Analytic parabolic flight in screen space, with exact start/end and continuous tangent. */
    public static Flight flight(double ax,double ay,double bx,double by,double arc,double progress){
        double t=clamp(progress);
        return new Flight(ax+(bx-ax)*t,ay+(by-ay)*t-4*arc*t*(1-t),bx-ax,by-ay-4*arc*(1-2*t));
    }
}
