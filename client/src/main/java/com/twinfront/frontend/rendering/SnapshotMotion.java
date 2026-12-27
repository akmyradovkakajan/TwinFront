package com.twinfront.frontend.rendering;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToDoubleFunction;

/**
 * Render-only interpolation over adjacent authoritative cells.
 * A grid step takes 1 / configured moveSpeed seconds, rather than the snapshot interval.
 * Small arrival jitter can queue the next known step, but never invent a path.
 */
public final class SnapshotMotion {
    private static final long MAX_JITTER_NANOS = 150_000_000L;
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

    public SnapshotMotion(){this(PreviewMap.load()::moveSpeed);}
    public SnapshotMotion(ToDoubleFunction<String> configuredSpeed){this.configuredSpeed=configuredSpeed;}

    public void accept(LiveSnapshot next,long now){
        if(latest!=null && next.tick()<=latest.tick()) return;
        Map<String,LiveSnapshot.Entity> previous=new HashMap<>();
        if(latest!=null) for(var e:latest.entities()) if(e.unit()) previous.put(e.id(),e);
        Map<String,List<Transition>> updated=new HashMap<>();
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
                if(!pending.isEmpty())updated.put(e.id(),List.copyOf(pending));
                continue;
            }
            double speed=configuredSpeed.applyAsDouble(e.sprite().type());
            if(latest==null || next.tick()-latest.tick()>2 || Math.abs(a.x()-b.x())+Math.abs(a.y()-b.y())!=1
                    || !Double.isFinite(speed) || speed<=0)continue;
            long duration=Math.max(1,Math.round(1_000_000_000.0/speed));
            long start=now;
            if(!pending.isEmpty()){
                var last=pending.getLast();
                // Small jitter: finish the known cell edge before turning onto the next one.
                // Large correction / burst: snap to current authority, don't build up a long animation backlog.
                if(!last.end().equals(a)||last.endNanos()-now>MAX_JITTER_NANOS||pending.size()>=2)continue;
                start=last.endNanos();
            }
            pending.add(new Transition(a,b,start,duration));
            updated.put(e.id(),List.copyOf(pending));
        }
        transitions.clear();transitions.putAll(updated);latest=next;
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
                return dx>0?"EAST":dx<0?"WEST":dy>0?"SOUTH":"NORTH";
            }
        }
        return e.facing();
    }
    public boolean moving(LiveSnapshot.Entity e,long now){
        var segments=transitions.get(e.id());
        return segments!=null&&!segments.isEmpty()&&now<segments.getLast().endNanos();
    }
    public boolean active(long now){return transitions.values().stream().anyMatch(t->!t.isEmpty()&&now<t.getLast().endNanos());}
    public void clear(){latest=null;transitions.clear();}
}
