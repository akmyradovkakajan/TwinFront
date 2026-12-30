package com.twinfront.shared.game;

import com.twinfront.shared.model.*;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** 供双方客户端使用的不可变权威状态，ID 在单场比赛内唯一。 */
public record GameSnapshot(
        String gameId, String mapId, String mapVersion, String mapHash, String configVersion,
        long tick, Status status, int width, int height, List<Player> players,
        List<Unit> units, List<Building> buildings, List<ResourceNode> resourceNodes, Outcome outcome) {
    public GameSnapshot {
        players = List.copyOf(players); units = List.copyOf(units);
        buildings = List.copyOf(buildings); resourceNodes = List.copyOf(resourceNodes);
        // Only visible, consistent full snapshots are published. Check links in both directions.
        for (Unit u:units) if (u.garrisonedInBuildingId()!=null) {
            Building b=buildings.stream().filter(x->x.buildingId()==u.garrisonedInBuildingId()).findFirst()
                    .orElseThrow(()->new IllegalArgumentException("Garrison keep missing"));
            if (!Objects.equals(b.garrisonedCommanderId(),u.unitId()) || !Objects.equals(b.ownerPlayerId(),u.ownerPlayerId()))
                throw new IllegalArgumentException("Garrison unit/keep link mismatch");
        }
        for (Building b:buildings) if (b.garrisonedCommanderId()!=null) {
            Unit u=units.stream().filter(x->x.unitId()==b.garrisonedCommanderId()).findFirst()
                    .orElseThrow(()->new IllegalArgumentException("Garrison commander missing"));
            if (u.state()!=UnitState.GARRISONED || !Objects.equals(u.garrisonedInBuildingId(),b.buildingId())
                    || !Objects.equals(u.ownerPlayerId(),b.ownerPlayerId()))
                throw new IllegalArgumentException("Garrison keep/unit link mismatch");
        }
    }
    public enum Status { IN_GAME, FINISHED }
    public enum UnitState { IDLE, MOVING, GATHERING, BUILDING, ATTACKING, GARRISONED }
    public enum Facing { NORTH, EAST, SOUTH, WEST }
    public enum EndReason { KEEP_DESTROYED, SURRENDER, DISCONNECT_TIMEOUT, DRAW_BOTH_KEEP, DRAW_BOTH_SURRENDER, DRAW_BOTH_TIMEOUT, DRAW_TIME_LIMIT, DRAW_MIXED_FORFEIT }
    public record Player(String playerId, int slot, FactionType factionId,
                         Map<ResourceType, Integer> resources, int activePopulation, int reservedPopulation, int activeCommanders, int reservedCommanders) {
        public Player { resources = Map.copyOf(resources); }
    }
    public record Unit(long unitId, String ownerPlayerId, FactionType factionId, UnitType type,
                       GridCell position, int hp, int maxHp, int attack, int range, int moveSpeed,
                       int attackCooldownTicks, int cooldownRemainingTicks,
                       UnitState state, Facing facing, Long targetId, GridCell destination,
                       Long garrisonedInBuildingId) {
        public Unit {
            if (state==UnitState.GARRISONED) {
                if ((type!=UnitType.SULTAN && type!=UnitType.EMPEROR) || garrisonedInBuildingId==null
                        || garrisonedInBuildingId<=0 || hp<=0 || position!=null || targetId!=null || destination!=null)
                    throw new IllegalArgumentException("Invalid garrisoned commander snapshot");
            } else if (garrisonedInBuildingId!=null) {
                throw new IllegalArgumentException("Only GARRISONED units link to a keep");
            }
        }
        /** Source-compatible constructor for existing non-garrisoned units. */
        public Unit(long unitId,String ownerPlayerId,FactionType factionId,UnitType type,
                    GridCell position,int hp,int maxHp,int attack,int range,int moveSpeed,
                    int attackCooldownTicks,int cooldownRemainingTicks,UnitState state,Facing facing,
                    Long targetId,GridCell destination) {
            this(unitId,ownerPlayerId,factionId,type,position,hp,maxHp,attack,range,moveSpeed,
                    attackCooldownTicks,cooldownRemainingTicks,state,facing,targetId,destination,null);
        }
    }
    /** position 与 footprintTopLeft 均表示建筑占地左上角；保留字段兼容客户端。 */
    public record Building(long buildingId, String ownerPlayerId, FactionType factionId, BuildingType type,
                           GridCell position, GridCell footprintTopLeft, int footprintW, int footprintH,
                           int hp, int maxHp, int buildTicks, int requiredBuildTicks, boolean complete,
                           boolean gateOpen, List<Training> trainingQueue, Long garrisonedCommanderId, int rotationDegrees) {
        public Building {
            trainingQueue = List.copyOf(trainingQueue);
            if (!FortificationRotation.valid(type,rotationDegrees)) throw new IllegalArgumentException("Invalid construction rotation");
            if (garrisonedCommanderId!=null && (garrisonedCommanderId<=0 || type!=BuildingType.KEEP || !complete || hp<=0))
                throw new IllegalArgumentException("Only a living completed keep can contain a commander");
        }
        public Building(long buildingId,String ownerPlayerId,FactionType factionId,BuildingType type,
                        GridCell position,GridCell footprintTopLeft,int footprintW,int footprintH,
                        int hp,int maxHp,int buildTicks,int requiredBuildTicks,boolean complete,
                        boolean gateOpen,List<Training> trainingQueue,Long garrisonedCommanderId) {
            this(buildingId,ownerPlayerId,factionId,type,position,footprintTopLeft,footprintW,footprintH,
                    hp,maxHp,buildTicks,requiredBuildTicks,complete,gateOpen,trainingQueue,garrisonedCommanderId,0);
        }
        /** Source-compatible constructor for existing buildings without occupants. */
        public Building(long buildingId,String ownerPlayerId,FactionType factionId,BuildingType type,
                        GridCell position,GridCell footprintTopLeft,int footprintW,int footprintH,
                        int hp,int maxHp,int buildTicks,int requiredBuildTicks,boolean complete,
                        boolean gateOpen,List<Training> trainingQueue) {
            this(buildingId,ownerPlayerId,factionId,type,position,footprintTopLeft,footprintW,footprintH,
                    hp,maxHp,buildTicks,requiredBuildTicks,complete,gateOpen,trainingQueue,null);
        }
    }
    public record Training(UnitType unitType, int remainingTicks, int reservedPopulation) {}
    public record ResourceNode(long nodeId, ResourceType type, GridCell position, int remaining, int initialStock) {}
    /** Frozen, authoritative per-player counters. Training/building counts exclude starting entities. */
    public record PlayerStatistics(String playerId,int slot,FactionType factionId,
                                   long unitsTrained,long unitsLost,long unitsRemaining,
                                   long buildingsCompleted,long buildingsLost,long buildingsRemaining,
                                   long damageDealt,int peakPopulation,int finalPopulation,
                                   Map<ResourceType,Long> gathered,Map<ResourceType,Integer> finalResources) {
        public PlayerStatistics {
            gathered=Map.copyOf(gathered);finalResources=Map.copyOf(finalResources);
        }
    }
    /** 平局时 winnerPlayerId 为 null，reason 表示触发结果的规则。 */
    public record Outcome(String winnerPlayerId, EndReason resultReason, long endTick,List<PlayerStatistics> statistics) {
        public Outcome { statistics=List.copyOf(statistics); }
        public Outcome(String winnerPlayerId,EndReason resultReason,long endTick){
            this(winnerPlayerId,resultReason,endTick,List.of());
        }
        public boolean draw() { return winnerPlayerId == null; }
    }
}
