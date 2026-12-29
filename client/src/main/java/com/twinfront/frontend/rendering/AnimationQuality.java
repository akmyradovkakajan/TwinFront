package com.twinfront.frontend.rendering;

import java.util.*;

/** Time-based, deterministic display-only interpolation. Artwork pixels and gameplay timing are unchanged. */
public final class AnimationQuality {
    public static final long TRANSITION_NS=85_000_000L;
    public static final double FRAME_BLEND_START=0.70;
    private AnimationQuality(){}
    public static double clamp(double x){return Double.isFinite(x)?Math.max(0,Math.min(1,x)):0;}
    public static double smooth(double x){x=clamp(x);return x*x*(3-2*x);}
    public record FrameBlend(AnimationDirector.Visual from,AnimationDirector.Visual to,double mix){}
    public record Weights(double from,double to){}
    /** Preserve opaque overlap instead of making the entire sprite translucent mid-transition. */
    public static Weights overlapWeights(double mix){
        mix=clamp(mix);
        return new Weights(1-smooth((mix-0.5)*2),smooth(mix*2));
    }
    /** Blend only the last 30% of each frame. Keep all earlier authored poses crisp; no attack wrap. */
    public static FrameBlend frames(AnimationDirector.Visual v){
        if(v==null||v.clip()==AnimationDirector.Clip.IDLE)return new FrameBlend(v,v,0);
        int current=v.frame(),next=current+1;
        if(next>=AnimationDirector.FRAMES){
            if(v.clip()==AnimationDirector.Clip.ATTACK)return new FrameBlend(v,v,0);
            next=0;
        }
        double position=v.actionProgress()*AnimationDirector.FRAMES;
        double local=clamp(position-current);
        double mix=smooth((local-FRAME_BLEND_START)/(1-FRAME_BLEND_START));
        var target=new AnimationDirector.Visual(v.clip(),next,v.facing(),v.actionProgress(),v.hitProgress());
        return new FrameBlend(v,target,mix);
    }
    /** Stable seeded phase prevents identical units from breathing and smoking in lockstep. */
    public static double phase(String id,long now,long period){
        long offset=Math.floorMod(mixSeed(id==null?0:id.hashCode()),10000L);
        long time=Math.floorMod(now,period);
        return ((time/(double)period)+offset/10000.0)%1.0;
    }
    private static long mixSeed(long v){v^=v>>>16;v*=0x45d9f3bL;v^=v>>>16;v*=0x45d9f3bL;return v^(v>>>16);}
    public static double noise(String id,int i){return Math.floorMod(mixSeed((id==null?0:id.hashCode())+i*7919L),10001L)/10000.0;}

    public record Motion(double x,double y,double scaleX,double scaleY,double tilt){}
    /** Continuous micro-motion anchored at the feet. No motion of the selected footprint or hit box. */
    public static Motion unitMotion(String kind,AnimationDirector.Visual v,String id,long now,double side,double vertical){
        if(v==null)return new Motion(0,0,1,1,0);
        double p=clamp(v.actionProgress()),cycle=p*2*Math.PI;
        return switch(v.clip()){
            case IDLE -> {
                double breath=Math.sin(phase(id,now,2_900_000_000L)*Math.PI*2);
                yield "artillery".equals(kind)?new Motion(0,0,1,1,0):
                        new Motion(0,0,1+0.004*breath,1+0.012*breath,0);
            }
            case WALK -> {
                double bob=("horseArcher".equals(kind)?1.40:"artillery".equals(kind)?0.35:0.68)*Math.abs(Math.sin(cycle));
                double lean="artillery".equals(kind)?0:side*Math.sin(cycle)*0.7;
                yield new Motion(0,-bob,1,1,lean);
            }
            case WORK -> new Motion(0,-0.32*Math.pow(Math.sin(cycle),2),1,1,side*0.65*Math.sin(cycle));
            case ATTACK -> {
                if("artillery".equals(kind)){
                    double r=p<AnimationDirector.RELEASE?0:smooth((p-AnimationDirector.RELEASE)/0.025)*Math.exp(-10*(p-AnimationDirector.RELEASE));
                    yield r==0?new Motion(0,0,1,1,0):new Motion(-side*4.6*r,-vertical*1.4*r,1,1,0);
                }
                double swing=Math.sin(Math.PI*p)*Math.exp(-4*Math.pow(p-0.52,2));
                double approach=Set.of("archer","horseArcher").contains(kind)?0.35:1.7;
                yield new Motion(approach*side*swing,approach*0.45*vertical*swing,1,1,side*swing*1.3);
            }
        };
    }
    public record Collapse(double offsetX,double offsetY,double scaleX,double scaleY,double tilt,double opacity){}
    /** Ground the original silhouette, then hold and fade. Cannon carriages settle rather than flip over. */
    public static Collapse collapse(String kind,boolean building,double progress,double side,double height,double footprintHalf){
        double p=clamp(progress),fall=smooth(p/(building?0.68:0.40));
        double a=1-smooth((p-0.68)/0.32);
        if(building)return new Collapse(0,Math.min(height*0.16,22)*fall,1-0.035*fall,1-0.38*fall,0,a);
        if("artillery".equals(kind))return new Collapse(-side*4*fall,2*fall,1,1-0.18*fall,-side*8*fall,a);
        double tilt=(side<0?-1:1)*("horseArcher".equals(kind)?48:68)*fall;
        double shrink="horseArcher".equals(kind)?0.54:0.40;
        return new Collapse((side<0?-1:1)*Math.min(14,footprintHalf*0.60)*fall,1.5*fall,1,1-shrink*fall,tilt,a);
    }
    public enum Damage { HEALTHY, WORN, DAMAGED, CRITICAL }
    public static Damage damage(int hp,int maxHp,boolean complete){
        if(!complete||maxHp<=0)return Damage.HEALTHY;
        double ratio=clamp(hp/(double)maxHp);
        return ratio>0.75?Damage.HEALTHY:ratio>0.50?Damage.WORN:ratio>0.25?Damage.DAMAGED:Damage.CRITICAL;
    }
    public static double damageOpacity(int hp,int maxHp,boolean complete){
        if(!complete||maxHp<=0)return 0;
        return smooth((0.75-clamp(hp/(double)maxHp))/0.75);
    }
    public record PoseBlend(AnimationDirector.Visual previous,AnimationDirector.Visual current,double mix){}
    /** Only transitions between authored clips/directions. Repaints never advance game time. */
    public static final class Transitions {
        private record State(AnimationDirector.Visual latest,AnimationDirector.Visual previous,long start){}
        private final Map<String,State> states=new HashMap<>();
        public PoseBlend sample(String id,AnimationDirector.Visual current,long now){
            var old=states.get(id);
            if(old==null){states.put(id,new State(current,null,now));return new PoseBlend(null,current,1);}
            if(old.latest().clip()!=current.clip()||!Objects.equals(old.latest().facing(),current.facing())){
                // On another direction change, blend from the last authored pose, not a synthesized facing.
                old=new State(current,old.latest(),now);
            }
            double mix=old.previous()==null?1:smooth(Math.max(0,now-old.start())/(double)TRANSITION_NS);
            var previous=mix>=1?null:old.previous();
            states.put(id,new State(current,previous,old.start()));
            return new PoseBlend(previous,current,mix);
        }
        public AnimationDirector.Visual latest(String id){var state=states.get(id);return state==null?null:state.latest();}
        public boolean active(long now){return states.values().stream().anyMatch(s->s.previous()!=null&&now-s.start()<TRANSITION_NS);}
        public void remove(String id){states.remove(id);}
        public void retain(Set<String> ids){states.keySet().retainAll(ids);}
        public void clear(){states.clear();}
    }
}
