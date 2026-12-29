package com.twinfront.frontend.ui;

/** Local progress only; never advances the server state or sends LOAD_READY itself. */
final class LoadingPresentation {
    enum Phase { LOBBY, VERIFYING, WAITING_FOR_PLAYERS, REJECTED }
    private Phase phase=Phase.LOBBY;
    Phase phase(){return phase;}
    boolean visible(){return phase!=Phase.LOBBY;}

    void roomUpdate(boolean loading){
        if(!loading)phase=Phase.LOBBY;
        else if(phase==Phase.LOBBY)phase=Phase.VERIFYING;
    }
    void validation(boolean accepted){
        phase=accepted?Phase.WAITING_FOR_PLAYERS:Phase.REJECTED;
    }
    void cancelled(){phase=Phase.LOBBY;}
    String title(){
        return switch(phase){
            case LOBBY -> "";
            case VERIFYING -> "Verifying map and assets";
            case WAITING_FOR_PLAYERS -> "Waiting for both players";
            case REJECTED -> "Local validation failed";
        };
    }
}
