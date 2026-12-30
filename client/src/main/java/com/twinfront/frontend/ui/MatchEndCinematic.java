package com.twinfront.frontend.ui;

import com.twinfront.frontend.rendering.AnimationDirector;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Presentation-only gate. The server result is already final; gameplay is locked before this starts. */
final class MatchEndCinematic {
    static final long SNAPSHOT_WAIT_NS=2_200_000_000L, DUST_HOLD_NS=400_000_000L;
    static final long MAX_WAIT_NS=5_700_000_000L;
    record Step(AnimationDirector.Ghost focus,boolean showResult){}
    private long start,finishAt;
    private String reason,winner,own;
    private boolean pending,focused;

    boolean begin(String reason,String winner,String own,long now){
        if(pending)return false;
        if(!"KEEP_DESTROYED".equals(reason)&&!"DRAW_BOTH_KEEP".equals(reason))return false;
        this.reason=reason;this.winner=winner;this.own=own;this.start=now;
        pending=true;focused=false;return true;
    }
    Step advance(long now,List<AnimationDirector.Ghost> ghosts){
        if(!pending)return new Step(null,false);
        if(now-start>=MAX_WAIT_NS)return complete();
        if(focused)return now>=finishAt?complete():new Step(null,false);
        var target=ghosts.stream().filter(g->g.entity().building()&&"keep".equals(g.entity().sprite().type()))
                .filter(g->"DRAW_BOTH_KEEP".equals(reason)||!Objects.equals(g.entity().owner(),winner))
                // Both players see the destroyed fortress. In a double-destruction draw, prefer own.
                .sorted(Comparator.<AnimationDirector.Ghost,Boolean>comparing(g->!Objects.equals(g.entity().owner(),own))
                        .thenComparing(g->g.entity().id()))
                .findFirst().orElse(null);
        if(target!=null){
            focused=true;
            long remaining=Math.max(0,Math.round((1-target.progress())*AnimationDirector.BUILDING_COLLAPSE_NS));
            finishAt=now+remaining+DUST_HOLD_NS;
            return new Step(target,false);
        }
        if(now-start>=SNAPSHOT_WAIT_NS)return complete();
        return new Step(null,false);
    }
    private Step complete(){pending=false;return new Step(null,true);}
    boolean pending(){return pending;}
    void clear(){pending=false;focused=false;}
}
