package com.twinfront.frontend.rendering;

import org.junit.jupiter.api.Test;
import com.twinfront.shared.protocol.Frames;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class EightDirectionTest {
    static final String[] HEADINGS={"NORTH","NORTHEAST","EAST","SOUTHEAST","SOUTH","SOUTHWEST","WEST","NORTHWEST"};
    static final int[][] VECTORS={{0,-1},{1,-1},{1,0},{1,1},{0,1},{-1,1},{-1,0},{-1,-1}};
    static LiveSnapshot.Entity unit(String id,int x,int y,String facing,String state,String target,int cooldown){
        return new LiveSnapshot.Entity(id,"p",new PreviewMap.MapObject("archer",x,y,1,1,1,0,"units","byzantine",100),
                100,state,facing,0,0,true,List.of(),target,6,20,cooldown);
    }
    static LiveSnapshot snap(long tick,LiveSnapshot.Entity... entities){return new LiveSnapshot(tick,1,1,0,Map.of(),List.of(entities),"IN_GAME");}
    @Test void allEightVectorsAndAll32CameraMappings(){
        for(int i=0;i<8;i++){
            assertEquals(HEADINGS[i],SpriteDirection.fromVector(VECTORS[i][0],VECTORS[i][1],"SOUTH"));
            for(int c=0;c<4;c++)assertEquals((i*45+c*90)%360,SpriteDirection.angleForUnit(HEADINGS[i],c));
        }
        assertEquals("WEST",SpriteDirection.fromVector(0,0,"WEST"));
        assertEquals("EAST",SpriteDirection.fromVector(4,1,"WEST"));
        assertEquals("NORTHEAST",SpriteDirection.fromVector(3,-2,"WEST"));
    }
    @Test void diagonalRetainedWhenServerFourValuedFacingStaysCompatible(){
        var m=new SnapshotMotion(t->2);
        var a=unit("u",10,10,"SOUTH","MOVING","",0);
        var b=unit("u",11,9,"EAST","IDLE","",0);
        m.accept(snap(0,a),0);m.accept(snap(2,b),100_000_000);
        assertEquals("NORTHEAST",m.facing(b,400_000_000));
        m.accept(snap(4,b),200_000_000);
        assertEquals("NORTHEAST",m.facing(b,1_000_000_000));
        var c=unit("u",11,9,"NORTH","IDLE","",0);
        m.accept(snap(6,c),1_100_000_000);
        assertEquals("NORTH",m.facing(c,1_200_000_000));
        m.clear();m.accept(snap(6,b),1_300_000_000);
        assertEquals("EAST",m.facing(b,1_400_000_000));
    }
    @Test void observesEveryDiagonalWithoutInventingSharedEnumValues(){
        for(int i:new int[]{1,3,5,7}){
            var m=new SnapshotMotion(t->2);var a=unit("u",10,10,"SOUTH","MOVING","",0);
            var b=unit("u",10+VECTORS[i][0],10+VECTORS[i][1],SpriteDirection.wireFacing(HEADINGS[i]),"IDLE","",0);
            m.accept(snap(0,a),0);m.accept(snap(2,b),100_000_000);
            assertEquals(HEADINGS[i],m.facing(b,450_000_000));
            assertEquals(HEADINGS[i],m.facing(b,900_000_000));
        }
    }
    @Test void diagonalAttackUsesNearestFootprintRatherThanWireCardinalOrBuildingCenter(){
        var a=unit("u",4,4,"EAST","ATTACKING","b",0);
        var d=new AnimationDirector();
        var b=new LiveSnapshot.Entity("b","enemy",new PreviewMap.MapObject("tower",5,5,2,3,3,0,"buildings","ottoman",100),100);
        d.accept(snap(1,a,b),0);
        assertEquals("SOUTHEAST",d.visual(a,null,0).facing());
        var fired=unit("u",4,4,"EAST","ATTACKING","b",20);
        d.accept(snap(3,fired,b),100_000_000);
        var visual=d.visual(fired,null,100_000_000);
        assertEquals(AnimationDirector.Clip.ATTACK,visual.clip());assertEquals("SOUTHEAST",visual.facing());
        var projectile=d.projectiles(700_000_000).getFirst();
        assertEquals(5,projectile.toX());assertEquals(5,projectile.toY());
    }
    @Test void changingTargetDirectionDuringPulseDoesNotRestartAttack(){
        var d=new AnimationDirector();
        var a=unit("u",10,10,"EAST","ATTACKING","b",0);
        var b=unit("b",11,9,"SOUTH","IDLE","",0);
        d.accept(snap(1,a,b),0);
        var fired=unit("u",10,10,"EAST","ATTACKING","b",20);
        d.accept(snap(3,fired,b),100_000_000);
        var moved=unit("b",9,11,"SOUTH","IDLE","",0);
        var counting=unit("u",10,10,"WEST","ATTACKING","b",18);
        d.accept(snap(5,counting,moved),200_000_000);
        var v=d.visual(counting,null,200_000_000);
        assertEquals("SOUTHWEST",v.facing());assertEquals(AnimationDirector.Clip.ATTACK,v.clip());
        assertEquals(0.1,v.actionProgress(),1e-9);
    }
    @Test void groupResponsePreservesPartialAcceptance(){
        var p=Frames.JSON.createObjectNode().put("accepted",false).put("code","NO_PATH");
        var rows=p.putArray("results");
        rows.addObject().put("unitId","1").put("accepted",true).put("code","OK");
        rows.addObject().put("unitId","2").put("accepted",false).put("code","NO_PATH");
        rows.addObject().put("unitId","3").put("accepted",false).put("code","NOT_OWNER");
        assertEquals("Group order: 1/3 accepted | 2 failed: NOT_OWNER ×1, NO_PATH ×1",GroupCommandFeedback.describe(p,"COMMAND_RESULT"));
        assertTrue(GroupCommandFeedback.describe(Frames.JSON.createObjectNode().put("code","OK").put("message","Accepted"),"COMMAND_RESULT").contains("OK"));
    }
}
