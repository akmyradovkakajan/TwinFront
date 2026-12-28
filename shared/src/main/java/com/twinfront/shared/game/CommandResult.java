package com.twinfront.shared.game;

public record CommandResult(boolean accepted, Code code, String message, Long entityId) {
    public enum Code {
        OK, BAD_REQUEST, INVALID_STATE, NOT_OWNER, INSUFFICIENT_RESOURCE, INVALID_POSITION,
        NO_PATH, QUEUE_FULL, POPULATION_LIMIT, MATCH_ENDED, INVALID_FACTION, COMMANDER_LIMIT, COMMANDER_NOT_TRAINABLE, INVALID_GARRISON
    }
    public static CommandResult ok() { return new CommandResult(true,Code.OK,"Accepted",null); }
    public static CommandResult ok(long id) { return new CommandResult(true,Code.OK,"Accepted",id); }
    public static CommandResult reject(Code code, String message) { return new CommandResult(false,code,message,null); }
}
