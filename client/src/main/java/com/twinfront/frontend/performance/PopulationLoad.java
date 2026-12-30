package com.twinfront.frontend.performance;

import com.twinfront.frontend.rendering.LiveSnapshot;

/** Counts living on-map units, not training reservations or UI population totals. */
public record PopulationLoad(int player1,int player2,int commander1,int commander2) {
    public static PopulationLoad from(LiveSnapshot s){
        int a=0,b=0,ca=0,cb=0;
        if(s!=null)for(var e:s.entities()){
            if(!e.unit()||!e.alive()||s.hiddenCommanderIds().contains(e.id())||"GARRISONED".equals(e.state()))continue;
            var o=e.sprite();
            boolean commander="sultan".equals(o.type())||"emperor".equals(o.type());
            if(o.slot()==1){a++;if(commander)ca++;}
            if(o.slot()==2){b++;if(commander)cb++;}
        }
        return new PopulationLoad(a,b,ca,cb);
    }
    public boolean qualifying(){return player1==200&&player2==200&&commander1==1&&commander2==1;}
    public int total(){return player1+player2;}
}
