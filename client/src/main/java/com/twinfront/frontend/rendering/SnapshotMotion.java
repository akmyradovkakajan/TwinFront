package com.twinfront.frontend.rendering;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * Render-only interpolation over adjacent authoritative cells.
 * A grid edge takes its Euclidean length / configured moveSpeed seconds, rather than the snapshot interval.
 * Keep every known adjacent edge across snapshot jitter, preserving the displayed
 * position at arrivals and turns. Never extrapolate or invent an unknown path.
 */
public final class SnapshotMotion {
    // At 20 ticks/s and 10 snapshots/s, delivery and diagonal rounding are
    // independent of the render clock. An early edge must not erase unfinished motion.
    private static final long CATCH_UP_THRESHOLD_NANOS = 150_000_000L;
    // Only cosmetic recovery under transient backlog; normal edges use configured speed.
    private static final double MAX_CATCH_UP_FACTOR = 1.20;
    // Defensive bound for an abnormal stream. Real reconnects explicitly call clear().
    private static final int MAX_PENDING_EDGES = 64;
    public record Position(double x,double y) {}
    private record Transition(Position start,Position end,long startNanos,long durationNanos) {
        long endNanos(){return startNanos+durationNanos;}
        Position at(long now){
            double t=Math.max(0,Math.min(1,(now-startNanos)/(double)durationNanos));
            return new Position(start.x()+(end.x()-start.x())*t,start.y()+(end.y()-start.y())*t);
        }
    }
    private final ToDoubleFunction<String> configuredSpeed;
    private LiveSnapshot latest;
    private final Map<String,List<Transition>> transitions=new HashMap<>();
    // Remember a locally observed direction when the four-valued authority is compatible.
    // An initial/reconnected snapshot cannot determine a missing diagonal history.
    private final Map<String,String> observed=new HashMap<>();

    public SnapshotMotion(){this(PreviewMap.load()::moveSpeed);}
    public SnapshotMotion(ToDoubleFunction<String> configuredSpeed){this.configuredSpeed=configuredSpeed;}

    public void accept(LiveSnapshot next,long now){
        if(latest!=null && next.tick()<=latest.tick()) return;
        Map<String,LiveSnapshot.Entity> previous=new HashMap<>();
        if(latest!=null) for(var e:latest.entities()) if(e.unit()) previous.put(e.id(),e);
        Map<String,List<Transition>> updated=new HashMap<>();
        Map<String,String> headings=new HashMap<>();
        for(var e:next.entities()){
            if(!e.unit())continue;
            var old=previous.get(e.id());
            if(old==null || !old.owner().equals(e.owner()) || !old.sprite().type().equals(e.sprite().type())) continue;
            Position a=new Position(old.sprite().x(),old.sprite().y()),b=new Position(e.sprite().x(),e.sprite().y());
            List<Transition> pending=new ArrayList<>();
            for(var segment:transitions.getOrDefault(e.id(),List.of())){
                if(segment.endNanos()>now) pending.add(segment);
            }
            if(a.equals(b)){
                String prior=observed.get(e.id());
                if(prior!=null&&SpriteDirection.wireFacing(prior).equals(e.facing()))headings.put(e.id(),prior);
                if(!pending.isEmpty())updated.put(e.id(),List.copyOf(pending));
                continue;
            }
            double speed=configuredSpeed.applyAsDouble(e.sprite().type());
            double dx=b.x()-a.x(),dy=b.y()-a.y();
            if(Math.max(Math.abs(dx),Math.abs(dy))!=1
                    || !Double.isFinite(speed) || speed<=0)continue;
            String heading=SpriteDirection.fromVector(dx,dy,e.facing());
            if(SpriteDirection.wireFacing(heading).equals(e.facing()))headings.put(e.id(),heading);
            long duration=Math.max(1,Math.round(Math.hypot(dx,dy)*1_000_000_000.0/speed));
            long start=now;
            if(!pending.isEmpty()){
                var last=pending.getLast();
                // Do not drop known edges just because the next snapshot arrived early.
                // Preserve exact corner geometry; only a genuinely incompatible track needs resync.
                if(!last.end().equals(a)||pending.size()>=MAX_PENDING_EDGES)continue;
                start=last.endNanos();
            }
            pending.add(new Transition(a,b,start,duration));
            if(start-now>CATCH_UP_THRESHOLD_NANOS){
                pending=catchUp(pending,now,speed);
            }
            updated.put(e.id(),List.copyOf(pending));
        }
        transitions.clear();transitions.putAll(updated);observed.clear();observed.putAll(headings);latest=next;
    }

    /**
     * Catch up gradually, without moving the unit at the instant a snapshot arrives.
     * Re-time only the unfinished section of the active edge and subsequent known edges.
     * The first point is exactly the old displayed interpolation at now. The path and
     * turning points are unchanged. The visual rate never exceeds 120% of authority's
     * configured speed; no change to simulation speed or command processing.
     */
    private static List<Transition> catchUp(List<Transition> pending,long now,double speed){
        var retimed=new ArrayList<Transition>(pending.size());
        long start=now;
        for(int i=0;i<pending.size();i++){
            var edge=pending.get(i);
            Position from=i==0?edge.at(now):edge.start();
            double remaining=Math.hypot(edge.end().x()-from.x(),edge.end().y()-from.y());
            if(remaining<=0)continue;
            long fastest=Math.max(1,(long)Math.ceil(remaining*1_000_000_000.0/(speed*MAX_CATCH_UP_FACTOR)));
            long duration=fastest;
            retimed.add(new Transition(from,edge.end(),start,duration));
            start+=duration;
        }
        return retimed;
    }

    public Position position(LiveSnapshot.Entity e,long now){
        for(var segment:transitions.getOrDefault(e.id(),List.of())){
            if(now<segment.endNanos())return segment.at(now);
        }
        return new Position(e.sprite().x(),e.sprite().y());
    }
    /** Facing must follow the displayed segment, especially while a turn is queued. */
    public String facing(LiveSnapshot.Entity e,long now){
        for(var segment:transitions.getOrDefault(e.id(),List.of())){
            if(now<segment.endNanos()){
                double dx=segment.end().x()-segment.start().x(),dy=segment.end().y()-segment.start().y();
                return SpriteDirection.fromVector(dx,dy,e.facing());
            }
        }
        return observed.getOrDefault(e.id(),e.facing());
    }
    /** Keep the shared four-facing wire contract; exact diagonal ties prefer X. */
    static String cardinalFacing(double dx,double dy,String fallback){
        if(dx==0&&dy==0)return fallback;
        if(Math.abs(dx)>=Math.abs(dy))return dx>0?"EAST":"WEST";
        return dy>0?"SOUTH":"NORTH";
    }
    public boolean moving(LiveSnapshot.Entity e,long now){
        var segments=transitions.get(e.id());
        return segments!=null&&!segments.isEmpty()&&now<segments.getLast().endNanos();
    }
    public boolean active(long now){return transitions.values().stream().anyMatch(t->!t.isEmpty()&&now<t.getLast().endNanos());}
    public void clear(){latest=null;transitions.clear();observed.clear();}
}
