package com.twinfront.shared.game;

import com.twinfront.shared.model.*;
import java.util.List;
import java.util.Map;

/** 供双方客户端使用的不可变权威状态，ID 在单场比赛内唯一。 */
public record GameSnapshot(
        String gameId, String mapId, String mapVersion, String mapHash, String configVersion,
        long tick, Status status, int width, int height, List<Player> players,
        List<Unit> units, List<Building> buildings, List<ResourceNode> resourceNodes, Outcome outcome) {
    public GameSnapshot {
        players = List.copyOf(players); units = List.copyOf(units);
        buildings = List.copyOf(buildings); resourceNodes = List.copyOf(resourceNodes);
    }
    public enum Status { IN_GAME, FINISHED }
    public enum UnitState { IDLE, MOVING, GATHERING, BUILDING, ATTACKING }
    public enum Facing { NORTH, EAST, SOUTH, WEST }
    public enum EndReason { KEEP_DESTROYED, SURRENDER, DISCONNECT_TIMEOUT, DRAW_BOTH_KEEP, DRAW_BOTH_SURRENDER, DRAW_BOTH_TIMEOUT, DRAW_TIME_LIMIT, DRAW_MIXED_FORFEIT }
    public record Player(String playerId, int slot, FactionType factionId,
                         Map<ResourceType, Integer> resources, int activePopulation, int reservedPopulation, int activeCommanders, int reservedCommanders) {
        public Player { resources = Map.copyOf(resources); }
    }
    public record Unit(long unitId, String ownerPlayerId, FactionType factionId, UnitType type,
                       GridCell position, int hp, int maxHp, int attack, int range, int moveSpeed,
                       int attackCooldownTicks, int cooldownRemainingTicks,
                       UnitState state, Facing facing, Long targetId, GridCell destination) {}
    /** position 与 footprintTopLeft 均表示建筑占地左上角；保留字段兼容客户端。 */
    public record Building(long buildingId, String ownerPlayerId, FactionType factionId, BuildingType type,
                           GridCell position, GridCell footprintTopLeft, int footprintW, int footprintH,
                           int hp, int maxHp, int buildTicks, int requiredBuildTicks, boolean complete,
                           boolean gateOpen, List<Training> trainingQueue) {
        public Building { trainingQueue = List.copyOf(trainingQueue); }
    }
    public record Training(UnitType unitType, int remainingTicks, int reservedPopulation) {}
    public record ResourceNode(long nodeId, ResourceType type, GridCell position, int remaining, int initialStock) {}
    /** 平局时 winnerPlayerId 为 null，reason 表示触发结果的规则。 */
    public record Outcome(String winnerPlayerId, EndReason resultReason, long endTick) {
        public boolean draw() { return winnerPlayerId == null; }
    }
}
