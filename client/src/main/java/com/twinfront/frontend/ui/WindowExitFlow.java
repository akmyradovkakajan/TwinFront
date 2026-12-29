package com.twinfront.frontend.ui;

import com.fasterxml.jackson.databind.JsonNode;

/** Testable close intent. Server acknowledgement or authoritative result is required
 * unless the player explicitly chooses an unconfirmed disconnect. */
final class WindowExitFlow {
    enum Decision { NONE, CLOSE, REJECTED, ASK_DISCONNECT }
    private String requestId;
    private boolean uncertain;
    boolean busy(){return requestId!=null||uncertain;}
    boolean waiting(){return requestId!=null;}
    boolean uncertain(){return uncertain;}
    Decision begin(String id){
        if(busy())return Decision.NONE;
        if(id==null||id.isBlank()){uncertain=true;return Decision.ASK_DISCONNECT;}
        requestId=id;return Decision.NONE;
    }
    Decision response(JsonNode frame){
        if(!waiting()||!requestId.equals(frame.path("requestId").asText()))return Decision.NONE;
        return switch(frame.path("type").asText()){
            case "COMMAND_RESULT" -> {
                if(!frame.path("payload").path("accepted").isBoolean())yield Decision.NONE;
                boolean accepted=frame.path("payload").path("accepted").asBoolean();
                requestId=null;yield accepted?Decision.CLOSE:Decision.REJECTED;
            }
            case "ERROR" -> {requestId=null;yield Decision.REJECTED;}
            case "CLIENT_REQUEST_TIMEOUT" -> lost();
            default -> Decision.NONE;
        };
    }
    Decision lost(){
        if(!waiting())return Decision.NONE;
        requestId=null;uncertain=true;return Decision.ASK_DISCONNECT;
    }
    Decision authoritativeEnd(){
        if(!waiting())return Decision.NONE;
        requestId=null;return Decision.CLOSE;
    }
    Decision chooseDisconnect(boolean yes){
        if(!uncertain)return Decision.NONE;
        uncertain=false;return yes?Decision.CLOSE:Decision.NONE;
    }
}
