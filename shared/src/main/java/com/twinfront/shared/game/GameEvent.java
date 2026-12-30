package com.twinfront.shared.game;

import java.util.List;

/** 事件仅用于通知；客户端状态由快照覆盖，不根据事件累加。 */
public record GameEvent(long eventId, long tick, Type type, long entityId, String playerId, String detail,
                        CommanderExitData data, List<CombatStrike> hits) {
    public enum Type { BUILD_STARTED, BUILD_COMPLETED, UNIT_TRAINED, UNIT_DIED, BUILDING_DESTROYED,
        RESOURCE_GATHERED, RESOURCE_DEPLETED, GAME_OVER, COMMANDER_EXITED, COMBAT_HITS }
    public enum ExitReason { MANUAL, AUTO_DEFEND }

    /** AUTO_DEFEND requires an enemy target ID; MANUAL exit has a null target. */
    public record CommanderExitData(long commanderId,long keepId,Long targetId,ExitReason reason) {
        public CommanderExitData {
            if (commanderId<=0 || keepId<=0 || reason==null ||
                    (reason==ExitReason.AUTO_DEFEND && (targetId==null || targetId<=0)) ||
                    (reason==ExitReason.MANUAL && targetId!=null))
                throw new IllegalArgumentException("Invalid commander exit event data");
        }
    }
    /** Confirmed strike, for presentation only. effectiveDamage excludes overkill. */
    public record CombatStrike(long sourceId,long targetId,String sourceType,String sourceOwner,
                               String targetOwner,GridCell from,GridCell to,int cooldownTicks,int effectiveDamage) {
        public CombatStrike {
            if(sourceId<=0||targetId<=0||sourceId==targetId||sourceType==null||sourceOwner==null||
                    targetOwner==null||sourceOwner.equals(targetOwner)||from==null||to==null||
                    cooldownTicks<=0||effectiveDamage<0)throw new IllegalArgumentException("Invalid combat strike");
        }
    }
    public GameEvent {
        hits=List.copyOf(hits);
        if(type==Type.COMBAT_HITS ? hits.isEmpty()||hits.size()>64 : !hits.isEmpty())
            throw new IllegalArgumentException("Invalid combat event batch");
        if (type==Type.COMMANDER_EXITED) {
            if (data==null || entityId!=data.commanderId() || playerId==null || playerId.isBlank())
                throw new IllegalArgumentException("Missing or inconsistent commander exit data");
        } else if (data!=null) throw new IllegalArgumentException("Commander exit data on unrelated event");
    }

    /** Existing event producers remain source compatible. */
    public GameEvent(long eventId,long tick,Type type,long entityId,String playerId,String detail) {
        this(eventId,tick,type,entityId,playerId,detail,null,List.of());
    }
    public GameEvent(long eventId,long tick,Type type,long entityId,String playerId,String detail,CommanderExitData data) {
        this(eventId,tick,type,entityId,playerId,detail,data,List.of());
    }
    public static GameEvent combatHits(long eventId,long tick,List<CombatStrike> hits) {
        return new GameEvent(eventId,tick,Type.COMBAT_HITS,0,null,"",null,hits);
    }
    public static GameEvent commanderExited(long eventId,long tick,String playerId,long commanderId,
                                            long keepId,Long targetId,ExitReason reason) {
        return new GameEvent(eventId,tick,Type.COMMANDER_EXITED,commanderId,playerId,reason.name(),
                new CommanderExitData(commanderId,keepId,targetId,reason));
    }
    /** Preserve structured event information when stamping the authoritative tick. */
    public GameEvent withTick(long newTick) {
        return new GameEvent(eventId,newTick,type,entityId,playerId,detail,data,hits);
    }
}
