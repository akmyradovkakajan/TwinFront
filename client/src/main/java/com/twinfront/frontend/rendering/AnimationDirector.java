package com.twinfront.frontend.rendering;

import java.util.*;

/**
 * Presentation only. Uses accepted snapshots and explicit game events, never changes
 * coordinates, HP, commands, cooldowns, or server timing.
 */
public final class AnimationDirector {
    public static final int FRAMES=8;
    // Presentation timings only: these never modify GameEngine's tick rate or balance.
    public static final long ATTACK_NS=850_000_000L, DEATH_NS=1_100_000_000L, HIT_NS=220_000_000L;
    public static final long WORK_CYCLE_NS=960_000_000L;
    private static final long SERVER_TICK_NS=50_000_000L; // SRS V1.4: 20 Hz
    static long attackDurationNanos(String type,int cooldownTicks){
        long desired=switch(type){
            case "archer","horseArcher" -> 1_200_000_000L;
            case "artillery" -> 2_400_000_000L;
            default -> ATTACK_NS;
        };
        // Never let a visual swing run beyond the next legitimate server attack.
        return cooldownTicks>0?Math.min(desired,cooldownTicks*SERVER_TICK_NS):desired;
    }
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
    public record Ghost(LiveSnapshot.Entity entity,double x,double y,double progress,String facing) {}
    public record Projectile(String type,double fromX,double fromY,double toX,double toY,double progress) {}
    private record Pulse(long start,long duration,String facing,String type,double fromX,double fromY,double toX,double toY){}
    private record Death(LiveSnapshot.Entity entity,double x,double y,long start,String facing){}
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
        for(var e:current.values())if(!next.containsKey(e.id())&&!snapshot.hiddenCommanderIds().contains(e.id()))recent.put(e.id(),new Recent(e,now));
        // A commander entering a keep is not a death; never leave a stale body or attack pulse outside.
        for(String id:snapshot.hiddenCommanderIds()){
            recent.remove(id);deaths.remove(id);attacks.remove(id);hits.remove(id);gaits.remove(id);workStarts.remove(id);
        }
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
                    attacks.put(e.id(),new Pulse(now,attackDurationNanos(a.type(),e.cooldownTicks()),face(e,target),a.type(),a.x(),a.y(),
                            Math.max(b.x(),Math.min(a.x(),b.x()+b.width()-1)),
                            Math.max(b.y(),Math.min(a.y(),b.y()+b.height()-1))));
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
        deaths.put(id,new Death(e,p.x(),p.y(),now,motion==null?e.facing():motion.facing(e,now)));
    }

    private static int distance(LiveSnapshot.Entity a,LiveSnapshot.Entity b){
        var x=a.sprite();var y=b.sprite();
        int dx=Math.max(0,Math.max(y.x()-x.x(),x.x()-(y.x()+y.width()-1)));
        int dy=Math.max(0,Math.max(y.y()-x.y(),x.y()-(y.y()+y.height()-1)));
        return dx+dy;
    }
    private static String face(LiveSnapshot.Entity a,LiveSnapshot.Entity b){
        var x=a.sprite();var y=b.sprite();
        // Aim at the nearest occupied cell, not the middle of a large building.
        double dx=Math.max(y.x(),Math.min(x.x(),y.x()+y.width()-1))-x.x();
        double dy=Math.max(y.y(),Math.min(x.y(),y.y()+y.height()-1))-x.y();
        return SpriteDirection.fromVector(dx,dy,a.facing());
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
                double traveled=Math.hypot(pos.x()-old.x(),pos.y()-old.y());
                if(traveled<=Math.sqrt(2))phase=loop(phase+traveled*cyclesPerTile);
            }
            gaits.put(e.id(),new Gait(pos.x(),pos.y(),phase,now));
            workStarts.remove(e.id());
            return new Visual(Clip.WALK,frame(phase),facing,phase,hitProgress);
        }
        var gait=gaits.get(e.id());
        var target=current.get(e.targetId());
        boolean aiming=inGame&&e.unit()&&"ATTACKING".equals(e.state())&&target!=null
                && target.alive() && distance(e,target)<=e.range();
        if(aiming)facing=face(e,target);
        var pulse=attacks.get(e.id());
        if(pulse!=null&&now-pulse.start()<pulse.duration()){
            gaits.remove(e.id());workStarts.remove(e.id());
            double progress=Math.max(0,(now-pulse.start())/(double)pulse.duration());
            return new Visual(Clip.ATTACK,frame(progress),aiming?facing:pulse.facing(),progress,hitProgress);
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
        if(gait!=null&&travelingOrder(e)&&now-gait.now()<GAIT_HOLD_NS)
            return new Visual(Clip.WALK,frame(gait.phase()),facing,gait.phase(),hitProgress);
        gaits.remove(e.id());
        return new Visual(Clip.IDLE,0,facing,0,hitProgress);
    }

    /** Retain the last walking frame over brief jitter while a unit is still
     * approaching its authoritative target. Never create extra motion or a hit. */
    private boolean travelingOrder(LiveSnapshot.Entity e){
        if(!inGame)return false;
        if("MOVING".equals(e.state()))return true;
        var target=current.get(e.targetId());
        if(target==null)return false;
        return switch(e.state()){
            case "ATTACKING" -> distance(e,target)>e.range();
            case "GATHERING","BUILDING" -> distance(e,target)>1;
            default -> false;
        };
    }

    static double loop(double phase){return phase-Math.floor(phase);}
    static int frame(double phase){return Math.max(0,Math.min(FRAMES-1,(int)(phase*FRAMES)));}

    public List<Projectile> projectiles(long now){
        var list=new ArrayList<Projectile>();
        for(var p:attacks.values()){
            if(!Set.of("archer","horseArcher","artillery").contains(p.type()))continue;
            long releaseAt=Math.round(p.duration()*RELEASE);
            long elapsed=now-p.start()-releaseAt;
            // Reload / follow-through may be slow, but the projectile shouldn't crawl.
            long flight=Math.min(p.duration()-releaseAt,
                    "artillery".equals(p.type())?380_000_000L:300_000_000L);
            if(elapsed<0||elapsed>=flight)continue;
            list.add(new Projectile(p.type(),p.fromX(),p.fromY(),p.toX(),p.toY(),elapsed/(double)flight));
        }
        return list;
    }
    public List<Ghost> ghosts(long now){
        var list=new ArrayList<Ghost>();
        for(var d:deaths.values())if(!current.containsKey(d.entity().id())&&now-d.start()<DEATH_NS)
            list.add(new Ghost(d.entity(),d.x(),d.y(),Math.max(0,(now-d.start())/(double)DEATH_NS),d.facing()));
        return list;
    }
    public boolean active(long now){
        prune(now);
        return !gaits.isEmpty()||!attacks.isEmpty()||!hits.isEmpty()||!deaths.isEmpty()||current.values().stream().anyMatch(this::working);
    }
    private void prune(long now){
        attacks.entrySet().removeIf(x->now-x.getValue().start()>=x.getValue().duration()||!current.containsKey(x.getKey()));
        hits.entrySet().removeIf(x->now-x.getValue()>=HIT_NS||!current.containsKey(x.getKey()));
        deaths.entrySet().removeIf(x->now-x.getValue().start()>=DEATH_NS);
        recent.entrySet().removeIf(x->now-x.getValue().time()>=2_000_000_000L);
    }
    public void clear(){current.clear();attacks.clear();hits.clear();deaths.clear();recent.clear();gaits.clear();workStarts.clear();tick=-1;inGame=true;}
}
