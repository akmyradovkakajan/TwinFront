package com.twinfront.frontend.rendering;

import java.util.*;

/**
 * Presentation only. Uses accepted snapshots and explicit game events, never changes
 * coordinates, HP, commands, cooldowns, or server timing.
 */
public final class AnimationDirector {
    public static final int FRAMES=8;
    // Presentation timings only: these never modify GameEngine's tick rate or balance.
    public static final long ATTACK_NS=850_000_000L, DEATH_NS=1_600_000_000L, HIT_NS=220_000_000L;
    public static final long WORK_CYCLE_NS=960_000_000L;
    public static final long BUILDING_COLLAPSE_NS=2_800_000_000L;
    private static final long SOUND_LATE_NS=250_000_000L;
    public enum SoundKind { MELEE, ARROW, CANNON, COLLAPSE }
    private record SoundRelease(long due,SoundKind kind){}
    private final PriorityQueue<SoundRelease> sounds=new PriorityQueue<>(Comparator.comparingLong(SoundRelease::due));
    public static long destructionDuration(LiveSnapshot.Entity e){return e.building()?BUILDING_COLLAPSE_NS:DEATH_NS;}
    private void scheduleSound(long due,SoundKind kind){
        if(sounds.size()<MAX_SHOTS)sounds.add(new SoundRelease(due,kind));
    }
    /** Drain each confirmed audio cue once, at the visible release rather than at receipt. */
    public List<SoundKind> drainSounds(long now){
        var result=new ArrayList<SoundKind>();
        while(!sounds.isEmpty()&&sounds.peek().due()<=now){
            var sound=sounds.remove();
            if(now-sound.due()<=SOUND_LATE_NS&&!result.contains(sound.kind()))result.add(sound.kind());
        }
        return result;
    }
    public void discardSounds(){sounds.clear();}
    private void startDeath(Death death,long now){
        deaths.put(death.entity().id(),new Death(death.entity(),death.x(),death.y(),death.eventAt(),now,death.facing(),death.lastPose()));
        if(death.entity().building())scheduleSound(now,SoundKind.COLLAPSE);
    }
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
    public record Ghost(LiveSnapshot.Entity entity,double x,double y,double progress,String facing,Visual lastPose) {
        public Ghost(LiveSnapshot.Entity entity,double x,double y,double progress,String facing){this(entity,x,y,progress,facing,null);}
    }
    public record Projectile(String type,double fromX,double fromY,double toX,double toY,double progress) {}
    public record Muzzle(String seed,double fromX,double fromY,double toX,double toY,double progress){}
    private record Pulse(long start,long duration,String facing,String type,double fromX,double fromY,double toX,double toY){}
    public enum ImpactKind { MELEE, ARROW, CANNON }
    public record Impact(ImpactKind kind,double x,double y,double progress,String seed){}
    private record Shot(String seed,Pulse pulse,ImpactKind kind,long releaseAt,long flight,long impactDuration){}
    private record Death(LiveSnapshot.Entity entity,double x,double y,long eventAt,long start,String facing,Visual lastPose){}
    private record Recent(LiveSnapshot.Entity entity,long time,Visual lastPose){}
    private final ArrayDeque<Shot> shots=new ArrayDeque<>();
    private final AnimationQuality.Transitions transitions=new AnimationQuality.Transitions();
    private static final int MAX_SHOTS=2048;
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
        for(var e:current.values())if(!next.containsKey(e.id())&&!snapshot.hiddenCommanderIds().contains(e.id())){
            var death=deaths.get(e.id());
            if(death!=null){
                // Events can arrive before the full snapshot: start the collapse when removal is observed.
                if(death.start()==Long.MIN_VALUE)startDeath(death,now);
            }else if(e.building()&&e.alive()){
                // The verified, complete world snapshot contains every building (no fog filtering).
                // A previously living building missing from a newer full snapshot has been removed.
                // Preserve the last visible sprite even if its discrete destruction event was missed.
                var o=e.sprite();
                startDeath(new Death(e,o.x(),o.y(),now,now,e.facing(),null),now);
            }else recent.put(e.id(),new Recent(e,now,transitions.latest(e.id())));
            transitions.remove(e.id());
        }
        // A commander entering a keep is not a death; never leave a stale body or attack pulse outside.
        for(String id:snapshot.hiddenCommanderIds()){
            recent.remove(id);deaths.remove(id);attacks.remove(id);hits.remove(id);gaits.remove(id);workStarts.remove(id);transitions.remove(id);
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
                    var pulse=new Pulse(now,attackDurationNanos(a.type(),e.cooldownTicks()),face(e,target),a.type(),a.x(),a.y(),
                            Math.max(b.x(),Math.min(a.x(),b.x()+b.width()-1)),
                            Math.max(b.y(),Math.min(a.y(),b.y()+b.height()-1)));
                    attacks.put(e.id(),pulse);
                    addShot(e.id()+":"+snapshot.tick(),pulse);
                    // Both clients hear a confirmed combat release when either participant owns it.
                    if(e.sprite().slot()==snapshot.ownSlot()||target.sprite().slot()==snapshot.ownSlot())
                        scheduleSound(now+Math.round(pulse.duration()*RELEASE),switch(a.type()){
                            case "artillery" -> SoundKind.CANNON;
                            case "archer","horseArcher" -> SoundKind.ARROW;
                            default -> SoundKind.MELEE;
                        });
                }
            }
        }
        current.clear();current.putAll(next);tick=snapshot.tick();inGame="IN_GAME".equals(snapshot.status());
        workStarts.keySet().removeIf(id -> !current.containsKey(id) || !working(current.get(id)));
        gaits.keySet().retainAll(current.keySet());transitions.retain(current.keySet());
        prune(now);
    }

    public void event(String type,String id,SnapshotMotion motion,long now){
        if(!"UNIT_DIED".equals(type)&&!"BUILDING_DESTROYED".equals(type))return;
        var e=current.get(id);
        boolean stillPresent=e!=null;
        var prior=recent.get(id);
        if(e==null&&prior!=null)e=prior.entity();
        if(e==null||deaths.containsKey(id)||("UNIT_DIED".equals(type)?!e.unit():!e.building()))return;
        var o=e.sprite();
        var p=motion==null?new SnapshotMotion.Position(o.x(),o.y()):motion.position(e,now);
        Visual last=stillPresent?transitions.latest(id):prior.lastPose();
        String facing=last!=null?last.facing():motion==null?e.facing():motion.facing(e,now);
        var death=new Death(e,p.x(),p.y(),now,Long.MIN_VALUE,facing,last);
        if(stillPresent)deaths.put(id,death);else startDeath(death,now);
        recent.remove(id);
    }
    /** Attack confirmation owns the effect timeline even when the shooter disappears. */
    private void addShot(String seed,Pulse p){
        ImpactKind kind=switch(p.type()){
            case "artillery" -> ImpactKind.CANNON;
            case "archer","horseArcher" -> ImpactKind.ARROW;
            default -> ImpactKind.MELEE;
        };
        long release=Math.round(p.duration()*RELEASE);
        long flight=kind==ImpactKind.MELEE?0:Math.max(1,Math.min(p.duration()-release,
                kind==ImpactKind.CANNON?380_000_000L:300_000_000L));
        long impact=kind==ImpactKind.CANNON?850_000_000L:kind==ImpactKind.ARROW?270_000_000L:240_000_000L;
        if(shots.size()>=MAX_SHOTS)shots.removeFirst();
        shots.addLast(new Shot(seed,p,kind,release,flight,impact));
    }
    public AnimationQuality.PoseBlend presentation(LiveSnapshot.Entity e,SnapshotMotion motion,long now){
        var v=visual(e,motion,now);
        return e.unit()?transitions.sample(e.id(),v,now):new AnimationQuality.PoseBlend(null,v,1);
    }
    /** Ambient effects need a lower-rate redraw; not a source of gameplay motion. */
    public boolean ambientActive(){
        return inGame&&current.values().stream().anyMatch(e->e.alive()&&(e.unit()||
                e.building()&&AnimationQuality.damage(e.sprite().hp(),e.maxHp(),e.complete()).ordinal()>=AnimationQuality.Damage.DAMAGED.ordinal()));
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
            return new Visual(Clip.ATTACK,frame(progress),aiming&&progress<RELEASE?facing:pulse.facing(),progress,hitProgress);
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
        for(var shot:shots){
            if(shot.flight()==0)continue;
            var p=shot.pulse();
            long elapsed=now-p.start()-shot.releaseAt();
            if(elapsed<0||elapsed>=shot.flight())continue;
            list.add(new Projectile(p.type(),p.fromX(),p.fromY(),p.toX(),p.toY(),elapsed/(double)shot.flight()));
        }
        return list;
    }
    public List<Muzzle> muzzles(long now){
        var list=new ArrayList<Muzzle>();
        for(var shot:shots){
            if(shot.kind()!=ImpactKind.CANNON)continue;
            var p=shot.pulse();
            long elapsed=now-p.start()-shot.releaseAt();
            long span=Math.max(1,p.duration()-shot.releaseAt());
            if(elapsed<0||elapsed>=span)continue;
            list.add(new Muzzle(shot.seed(),p.fromX(),p.fromY(),p.toX(),p.toY(),elapsed/(double)span));
        }
        return list;
    }
    public List<Impact> impacts(long now){
        var list=new ArrayList<Impact>();
        for(var shot:shots){
            var p=shot.pulse();
            long elapsed=now-p.start()-shot.releaseAt()-shot.flight();
            if(elapsed<0||elapsed>=shot.impactDuration())continue;
            list.add(new Impact(shot.kind(),p.toX(),p.toY(),elapsed/(double)shot.impactDuration(),shot.seed()));
        }
        return list;
    }
    public List<Ghost> ghosts(long now){
        var list=new ArrayList<Ghost>();
        for(var d:deaths.values())if(d.start()!=Long.MIN_VALUE&&!current.containsKey(d.entity().id())&&now-d.start()<destructionDuration(d.entity()))
            list.add(new Ghost(d.entity(),d.x(),d.y(),Math.max(0,(now-d.start())/(double)destructionDuration(d.entity())),d.facing(),d.lastPose()));
        return list;
    }
    public boolean active(long now){
        prune(now);
        return !gaits.isEmpty()||!attacks.isEmpty()||!hits.isEmpty()||!deaths.isEmpty()||!shots.isEmpty()
                ||transitions.active(now)||current.values().stream().anyMatch(this::working);
    }
    private void prune(long now){
        attacks.entrySet().removeIf(x->now-x.getValue().start()>=x.getValue().duration()||!current.containsKey(x.getKey()));
        hits.entrySet().removeIf(x->now-x.getValue()>=HIT_NS||!current.containsKey(x.getKey()));
        deaths.entrySet().removeIf(x->x.getValue().start()==Long.MIN_VALUE
                ?now-x.getValue().eventAt()>=5_000_000_000L:now-x.getValue().start()>=destructionDuration(x.getValue().entity()));
        recent.entrySet().removeIf(x->now-x.getValue().time()>=2_000_000_000L);
        shots.removeIf(x->now-x.pulse().start()>=x.releaseAt()+x.flight()+x.impactDuration());
    }
    public void clear(){current.clear();attacks.clear();hits.clear();deaths.clear();recent.clear();gaits.clear();workStarts.clear();shots.clear();sounds.clear();transitions.clear();tick=-1;inGame=true;}
}
