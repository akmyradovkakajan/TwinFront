package com.twinfront.frontend.rendering;

import java.util.*;

/**
 * Presentation only. Uses accepted snapshots and explicit game events, never changes
 * coordinates, HP, commands, cooldowns, or server timing.
 */
public final class AnimationDirector {
    public static final int FRAMES=8;
    public static final long ATTACK_NS=560_000_000L, DEATH_NS=850_000_000L, HIT_NS=220_000_000L;
    public static final long WORK_CYCLE_NS=640_000_000L;
    private static final long GAIT_HOLD_NS=150_000_000L;
    public static final double RELEASE=0.5;
    public enum Clip { IDLE, WALK, WORK, ATTACK }
    public record Visual(Clip clip,int frame,String facing,double actionProgress,double hitProgress) {
        public String suffix(){
            return switch(clip){
                case WALK -> "_walk_"+frame;
                case WORK,ATTACK -> "_action_"+frame;
                default -> "";
            };
        }
    }
    public record Ghost(LiveSnapshot.Entity entity,double x,double y,double progress) {}
    public record Projectile(String type,double fromX,double fromY,double toX,double toY,double progress) {}
    private record Pulse(long start,String facing,String type,double fromX,double fromY,double toX,double toY){}
    private record Death(LiveSnapshot.Entity entity,double x,double y,long start){}
    private record Recent(LiveSnapshot.Entity entity,long time){}
    private record Gait(double x,double y,double phase,long now){}
    private final Map<String,Gait> gaits=new HashMap<>();
    private final Map<String,Long> workStarts=new HashMap<>();
    private final Map<String,LiveSnapshot.Entity> current=new HashMap<>();
    private final Map<String,Pulse> attacks=new HashMap<>();
    private final Map<String,Long> hits=new HashMap<>();
    private final Map<String,Death> deaths=new HashMap<>();
    private final Map<String,Recent> recent=new HashMap<>();
    private long tick=-1;
    private boolean inGame=true;

    public void accept(LiveSnapshot snapshot,long now){
        if(snapshot.tick()<=tick)return;
        Map<String,LiveSnapshot.Entity> next=new HashMap<>();
        for(var e:snapshot.entities())next.put(e.id(),e);
        for(var e:current.values())if(!next.containsKey(e.id()))recent.put(e.id(),new Recent(e,now));
        for(var e:next.values()){
            var old=current.get(e.id());
            if(old==null||!old.owner().equals(e.owner())||!old.sprite().type().equals(e.sprite().type()))continue;
            if(e.sprite().hp()>0&&e.maxHp()>0&&e.sprite().hp()<old.sprite().hp())hits.put(e.id(),now);
            // A reset of the authoritative attack cooldown indicates an actual attack.
            // First snapshot, ordinary countdown, and movement orders never invent a hit.
            long expected=Math.max(0,old.cooldownRemaining()-(snapshot.tick()-tick));
            if(e.unit()&&e.cooldownTicks()>0&&e.cooldownRemaining()>0&&e.cooldownRemaining()>expected
                    &&("ATTACKING".equals(e.state())||"ATTACKING".equals(old.state()))){
                var target=next.get(e.targetId());
                if(target==null)target=current.get(old.targetId());
                if(target!=null){
                    var a=e.sprite();var b=target.sprite();
                    attacks.put(e.id(),new Pulse(now,face(e,target),a.type(),a.x(),a.y(),
                            b.x()+(b.width()-1)/2.0,b.y()+(b.height()-1)/2.0));
                }
            }
        }
        current.clear();current.putAll(next);tick=snapshot.tick();inGame="IN_GAME".equals(snapshot.status());
        workStarts.keySet().removeIf(id -> !current.containsKey(id) || !working(current.get(id)));
        gaits.keySet().retainAll(current.keySet());
        prune(now);
    }

    public void event(String type,String id,SnapshotMotion motion,long now){
        if(!"UNIT_DIED".equals(type)&&!"BUILDING_DESTROYED".equals(type))return;
        var e=current.get(id);
        if(e==null&&recent.containsKey(id))e=recent.get(id).entity();
        if(e==null||deaths.containsKey(id)||("UNIT_DIED".equals(type)?!e.unit():!e.building()))return;
        var o=e.sprite();
        var p=motion==null?new SnapshotMotion.Position(o.x(),o.y()):motion.position(e,now);
        deaths.put(id,new Death(e,p.x(),p.y(),now));
    }

    private static int distance(LiveSnapshot.Entity a,LiveSnapshot.Entity b){
        var x=a.sprite();var y=b.sprite();
        int dx=Math.max(0,Math.max(y.x()-x.x(),x.x()-(y.x()+y.width()-1)));
        int dy=Math.max(0,Math.max(y.y()-x.y(),x.y()-(y.y()+y.height()-1)));
        return dx+dy;
    }
    private static String face(LiveSnapshot.Entity a,LiveSnapshot.Entity b){
        var x=a.sprite();var y=b.sprite();
        double dx=y.x()+(y.width()-1)/2.0-x.x(),dy=y.y()+(y.height()-1)/2.0-x.y();
        if(dx==0&&dy==0)return a.facing();
        return Math.abs(dx)>=Math.abs(dy)?(dx>0?"EAST":"WEST"):(dy>0?"SOUTH":"NORTH");
    }
    private boolean working(LiveSnapshot.Entity e){
        if(!inGame||!e.unit()||!"worker".equals(e.sprite().type()))return false;
        var target=current.get(e.targetId());
        if(target==null||distance(e,target)!=1)return false;
        return ("GATHERING".equals(e.state())&&"resources".equals(target.sprite().category())&&target.sprite().amount()>0)
                ||("BUILDING".equals(e.state())&&target.building()&&!target.complete()&&e.owner().equals(target.owner()));
    }
    public Visual visual(LiveSnapshot.Entity e,SnapshotMotion motion,long now){
        String facing=motion==null?e.facing():motion.facing(e,now);
        var hit=hits.get(e.id());
        double hitProgress=hit!=null&&now-hit<HIT_NS?Math.max(0,(now-hit)/(double)HIT_NS):1;
        if(e.unit()&&motion!=null&&motion.moving(e,now)){
            // Advance the gait by displayed travel distance, not server packets or repaint count.
            // Turns retain phase; large authoritative corrections do not fabricate a walk.
            var pos=motion.position(e,now);
            var old=gaits.get(e.id());
            double cyclesPerTile=switch(e.sprite().type()){
                case "horseArcher"->0.8;case "artillery"->1.4;default->0.9;
            };
            double phase=old==null?0:old.phase();
            if(old!=null && now>=old.now()){
                double traveled=Math.abs(pos.x()-old.x())+Math.abs(pos.y()-old.y());
                if(traveled<=1.25)phase=loop(phase+traveled*cyclesPerTile);
            }
            gaits.put(e.id(),new Gait(pos.x(),pos.y(),phase,now));
            workStarts.remove(e.id());
            return new Visual(Clip.WALK,frame(phase),facing,phase,hitProgress);
        }
        var gait=gaits.get(e.id());
        var pulse=attacks.get(e.id());
        if(pulse!=null&&now-pulse.start()<ATTACK_NS){
            gaits.remove(e.id());workStarts.remove(e.id());
            double progress=Math.max(0,(now-pulse.start())/(double)ATTACK_NS);
            return new Visual(Clip.ATTACK,frame(progress),pulse.facing(),progress,hitProgress);
        }
        if(working(e)){
            gaits.remove(e.id());
            long start=workStarts.computeIfAbsent(e.id(), id->now);
            double phase=loop(Math.max(0,now-start)/(double)WORK_CYCLE_NS);
            return new Visual(Clip.WORK,frame(phase),face(e,current.get(e.targetId())),phase,hitProgress);
        }
        workStarts.remove(e.id());
        // Briefly hold (never advance) the previous pose across ordinary tile-arrival jitter.
        // An explicit idle/stop or an actual attack/work transition still settles immediately.
        if(gait!=null&&"MOVING".equals(e.state())&&now-gait.now()<GAIT_HOLD_NS)
            return new Visual(Clip.WALK,frame(gait.phase()),facing,gait.phase(),hitProgress);
        gaits.remove(e.id());
        return new Visual(Clip.IDLE,0,facing,0,hitProgress);
    }

    static double loop(double phase){return phase-Math.floor(phase);}
    static int frame(double phase){return Math.max(0,Math.min(FRAMES-1,(int)(phase*FRAMES)));}

    public List<Projectile> projectiles(long now){
        var list=new ArrayList<Projectile>();
        for(var p:attacks.values()){
            double phase=(now-p.start())/(double)ATTACK_NS;
            if(phase<RELEASE||phase>=1||!Set.of("archer","horseArcher","artillery").contains(p.type()))continue;
            list.add(new Projectile(p.type(),p.fromX(),p.fromY(),p.toX(),p.toY(),(phase-RELEASE)/(1-RELEASE)));
        }
        return list;
    }
    public List<Ghost> ghosts(long now){
        var list=new ArrayList<Ghost>();
        for(var d:deaths.values())if(!current.containsKey(d.entity().id())&&now-d.start()<DEATH_NS)
            list.add(new Ghost(d.entity(),d.x(),d.y(),Math.max(0,(now-d.start())/(double)DEATH_NS)));
        return list;
    }
    public boolean active(long now){
        prune(now);
        return !gaits.isEmpty()||!attacks.isEmpty()||!hits.isEmpty()||!deaths.isEmpty()||current.values().stream().anyMatch(this::working);
    }
    private void prune(long now){
        attacks.entrySet().removeIf(x->now-x.getValue().start()>=ATTACK_NS||!current.containsKey(x.getKey()));
        hits.entrySet().removeIf(x->now-x.getValue()>=HIT_NS||!current.containsKey(x.getKey()));
        deaths.entrySet().removeIf(x->now-x.getValue().start()>=DEATH_NS);
        recent.entrySet().removeIf(x->now-x.getValue().time()>=2_000_000_000L);
    }
    public void clear(){current.clear();attacks.clear();hits.clear();deaths.clear();recent.clear();gaits.clear();workStarts.clear();tick=-1;inGame=true;}
}
