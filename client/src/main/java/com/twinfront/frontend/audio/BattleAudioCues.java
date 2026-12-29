package com.twinfront.frontend.audio;

import com.twinfront.frontend.rendering.LiveSnapshot;
import java.util.*;

/** Detect sound cues from authoritative state only; never predict hits or spend resources. */
public final class BattleAudioCues {
    private BattleAudioCues(){}

    public static EnumSet<AudioCue> attacks(LiveSnapshot before,LiveSnapshot after,String playerId) {
        EnumSet<AudioCue> cues=EnumSet.noneOf(AudioCue.class);
        if(before==null||after==null||after.tick()<=before.tick()
                ||!"IN_GAME".equals(after.status())||!"IN_GAME".equals(before.status()))return cues;
        Map<String,LiveSnapshot.Entity> old=new HashMap<>(),current=new HashMap<>();
        for(var e:before.entities())old.put(e.id(),e);
        for(var e:after.entities())current.put(e.id(),e);
        long ticks=after.tick()-before.tick();
        for(var e:after.entities()){
            if(!e.unit()||!e.alive()||"GARRISONED".equals(e.state()))continue;
            var prev=old.get(e.id());
            if(prev==null||!prev.owner().equals(e.owner())||!prev.sprite().type().equals(e.sprite().type())
                    ||e.cooldownTicks()<=0||e.cooldownRemaining()<=0)continue;
            if(!"ATTACKING".equals(e.state())&&!"ATTACKING".equals(prev.state()))continue;
            if(e.cooldownRemaining()<=Math.max(0,prev.cooldownRemaining()-ticks))continue;
            var target=current.get(e.targetId());
            if(target==null)target=old.get(prev.targetId());
            if(target==null||!e.owner().equals(playerId)&&!target.owner().equals(playerId))continue;
            cues.add(switch(e.sprite().type()){
                case "artillery" -> AudioCue.CANNON;
                case "archer","horseArcher" -> AudioCue.ARROW;
                default -> AudioCue.SWORD;
            });
        }
        return cues;
    }

    /** One cue per authoritative own-player event. NetworkClient already deduplicates eventId. */
    public static Optional<AudioCue> event(String type,String owner,String playerId) {
        if(!Objects.equals(owner,playerId))return Optional.empty();
        return switch(type) {
            case "BUILD_COMPLETED" -> Optional.of(AudioCue.CONSTRUCTION);
            case "RESOURCE_GATHERED" -> Optional.of(AudioCue.GATHER);
            default -> Optional.empty();
        };
    }
}
