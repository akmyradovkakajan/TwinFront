package com.twinfront.frontend.ui;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Locale;

/** Interpret only authoritative outcome data; no local win/lose inference. */
record OutcomePresentation(Kind kind,String reason,String duration,MatchStatisticsPresentation statistics) {
    OutcomePresentation(Kind kind,String reason,String duration){
        this(kind,reason,duration,MatchStatisticsPresentation.unavailable());
    }
    enum Kind {
        VICTORY("Victory"),DEFEAT("Defeat"),DRAW("Draw"),UNAVAILABLE("Result unavailable");
        final String label;
        Kind(String label){this.label=label;}
    }
    static OutcomePresentation from(JsonNode result,String ownPlayerId,int tickRate){
        JsonNode winner=result.path("winnerPlayerId"), reason=result.path("resultReason"), end=result.path("endTick");
        if((!winner.isNull()&&(!winner.isTextual()||winner.asText().isBlank()))
                ||!reason.isTextual()||reason.asText().isBlank()
                ||!end.isIntegralNumber()||!end.canConvertToLong()||end.asLong()<0
                ||ownPlayerId==null||ownPlayerId.isBlank()||tickRate<=0)
            return new OutcomePresentation(Kind.UNAVAILABLE,"The server result could not be interpreted.","");
        String raw=reason.asText();
        boolean drawReason=raw.startsWith("DRAW_");
        if(drawReason!=winner.isNull())
            return new OutcomePresentation(Kind.UNAVAILABLE,"The server result contains inconsistent winner information.","");
        Kind kind=winner.isNull()?Kind.DRAW:ownPlayerId.equals(winner.asText())?Kind.VICTORY:Kind.DEFEAT;
        String description=switch(raw){
            case "KEEP_DESTROYED" -> "A main fortress was destroyed.";
            case "SURRENDER" -> "A player surrendered.";
            case "DISCONNECT_TIMEOUT" -> "A player's reconnect window expired.";
            case "DRAW_BOTH_KEEP" -> "Both main fortresses were destroyed.";
            case "DRAW_BOTH_SURRENDER" -> "Both players surrendered.";
            case "DRAW_BOTH_TIMEOUT" -> "Both reconnect windows expired.";
            case "DRAW_TIME_LIMIT" -> "The match reached its time limit.";
            case "DRAW_MIXED_FORFEIT" -> "Surrender and disconnect timeout occurred in the same tick.";
            default -> "Server result: "+raw;
        };
        long seconds=end.asLong()/tickRate;
        return new OutcomePresentation(kind,description,String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60),
                MatchStatisticsPresentation.from(result.path("statistics"),ownPlayerId));
    }
}
