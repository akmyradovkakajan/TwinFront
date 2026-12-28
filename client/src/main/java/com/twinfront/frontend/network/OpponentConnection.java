package com.twinfront.frontend.network;

import com.fasterxml.jackson.databind.JsonNode;

/** Optional authoritative extension to ROOM_UPDATE; never infer a disconnect from calm gameplay. */
public final class OpponentConnection {
    public enum Status { UNKNOWN, CONNECTED, DISCONNECTED }
    private Status status=Status.UNKNOWN;
    public Status status(){return status;}
    public void clear(){status=Status.UNKNOWN;}
    public boolean update(JsonNode players,String ownId){
        if(!players.isArray()||players.size()!=2)return false;
        int own=0;JsonNode other=null;
        for(var p:players){
            String id=p.path("playerId").asText("");
            if(id.isBlank())return false;
            if(ownId.equals(id))own++;
            else if(other==null)other=p;
            else return false;
        }
        if(own!=1||other==null||!other.path("connected").isBoolean())return false;
        status=other.path("connected").booleanValue()?Status.CONNECTED:Status.DISCONNECTED;
        return true;
    }
}
