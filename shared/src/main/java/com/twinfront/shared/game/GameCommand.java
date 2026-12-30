package com.twinfront.shared.game;

import com.twinfront.shared.model.BuildingType;
import com.twinfront.shared.model.UnitType;

/** 请求负载不包含所有者或资源余额，由服务器提供已验证的 playerId。 */
public record GameCommand(Type type, long actorId, long targetId, GridCell position,
                          BuildingType buildingType, UnitType unitType, boolean open, int rotationDegrees) {
    public GameCommand(Type type,long actorId,long targetId,GridCell position,BuildingType buildingType,UnitType unitType,boolean open) {
        this(type,actorId,targetId,position,buildingType,unitType,open,0);
    }
    public enum Type { MOVE_UNIT, GATHER, BUILD, RESUME_BUILD, TRAIN, ATTACK, STOP, SURRENDER, SET_GATE, ENTER_KEEP, EXIT_KEEP }
    public static GameCommand move(long unit, GridCell p) { return new GameCommand(Type.MOVE_UNIT,unit,0,p,null,null,false); }
    public static GameCommand gather(long unit,long node) { return new GameCommand(Type.GATHER,unit,node,null,null,null,false); }
    public static GameCommand build(long worker,BuildingType type,GridCell p) { return build(worker,type,p,0); }
    public static GameCommand build(long worker,BuildingType type,GridCell p,int rotationDegrees) {
        return new GameCommand(Type.BUILD,worker,0,p,type,null,false,rotationDegrees);
    }
    /** 公共 RESUME_BUILD 命令：actorId 为 workerId，targetId 为 buildingId。 */
    public static GameCommand resume(long workerId,long buildingId) { return new GameCommand(Type.RESUME_BUILD,workerId,buildingId,null,null,null,false); }
    public static GameCommand train(long building,UnitType type) { return new GameCommand(Type.TRAIN,building,0,null,null,type,false); }
    public static GameCommand attack(long unit,long target) { return new GameCommand(Type.ATTACK,unit,target,null,null,null,false); }
    public static GameCommand stop(long unit) { return new GameCommand(Type.STOP,unit,0,null,null,null,false); }
    public static GameCommand surrender() { return new GameCommand(Type.SURRENDER,0,0,null,null,null,false); }
    /** commanderId = actorId; keepId = targetId. Authorization and reachability belong to GameEngine. */
    public static GameCommand enterKeep(long commanderId,long keepId) {
        return new GameCommand(Type.ENTER_KEEP,commanderId,keepId,null,null,null,false);
    }
    public static GameCommand exitKeep(long commanderId,long keepId) {
        return new GameCommand(Type.EXIT_KEEP,commanderId,keepId,null,null,null,false);
    }
    public static GameCommand gate(long building,boolean open) { return new GameCommand(Type.SET_GATE,building,0,null,null,null,open); }
}
