package com.twinfront.shared.game;

/** 事件仅用于通知；客户端状态由快照覆盖，不根据事件累加。 */
public record GameEvent(long eventId, long tick, Type type, long entityId, String playerId, String detail) {
    public enum Type { BUILD_STARTED, BUILD_COMPLETED, UNIT_TRAINED, UNIT_DIED, BUILDING_DESTROYED,
        RESOURCE_GATHERED, RESOURCE_DEPLETED, GAME_OVER }
}
