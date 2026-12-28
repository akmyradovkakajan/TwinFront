package com.twinfront.frontend.rendering;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

class ContinuousMotionTest {
    private static final long MS=1_000_000L;
    private static LiveSnapshot.Entity unit(String type,int x,int y){
        return new LiveSnapshot.Entity("1","p",new PreviewMap.MapObject(type,x,y,1,1,1,0,"units","ottoman",60),60);
    }
    private static LiveSnapshot frame(long tick,LiveSnapshot.Entity e){
        return new LiveSnapshot(tick,1,1,0,Map.of(),List.of(e),"IN_GAME");
    }
    @Test void readsOfficialMoveSpeeds() {
        var map=PreviewMap.load();
        assertEquals(2.0,map.moveSpeed("worker"));
        assertEquals(3.0,map.moveSpeed("horseArcher"));
        assertEquals(1.0,map.moveSpeed("artillery"));
    }
    @Test void workerUsesFullStepTimeInsteadOfJumpThenPause(){
        var m=new SnapshotMotion(t->2);
        m.accept(frame(0,unit("worker",10,10)),0);
        for(int i=2;i<=10;i+=2)m.accept(frame(i,unit("worker",11,10)),(i/2)*100*MS);
        assertEquals(10.2,m.position(unit("worker",11,10),200*MS).x(),1e-8);
        assertEquals(10.8,m.position(unit("worker",11,10),500*MS).x(),1e-8);
        m.accept(frame(12,unit("worker",12,10)),600*MS);
        assertEquals(11,m.position(unit("worker",12,10),600*MS).x(),1e-8);
        assertEquals(11.5,m.position(unit("worker",12,10),850*MS).x(),1e-8);
        assertEquals(12,m.position(unit("worker",12,10),1100*MS).x(),1e-8);
    }
    @Test void horseHandlesEarlyStepAndTurnsWithoutCuttingCorner(){
        var m=new SnapshotMotion(t->3);
        m.accept(frame(0,unit("horseArcher",10,10)),0);
        m.accept(frame(2,unit("horseArcher",11,10)),100*MS);
        m.accept(frame(4,unit("horseArcher",11,10)),200*MS);
        m.accept(frame(6,unit("horseArcher",11,10)),300*MS);
        var end=unit("horseArcher",11,11);
        m.accept(frame(8,end),400*MS);
        assertEquals(10.9,m.position(end,400*MS).x(),1e-6);
        assertEquals(10,m.position(end,400*MS).y(),1e-8);
        assertEquals("EAST",m.facing(end,400*MS));
        assertEquals(11,m.position(end,500*MS).x(),1e-8);
        assertEquals(10.2,m.position(end,500*MS).y(),1e-6);
        assertEquals("SOUTH",m.facing(end,500*MS));
        assertEquals(11,m.position(end,800*MS).y());
        assertFalse(m.active(800*MS));
    }
    @Test void artilleryVisualTimingMatchesOneCellPerSecond(){
        var m=new SnapshotMotion(t->1);
        var end=unit("artillery",11,10);
        m.accept(frame(0,unit("artillery",10,10)),0);
        m.accept(frame(2,end),100*MS);
        assertEquals(10.5,m.position(end,600*MS).x(),1e-8);
        assertTrue(m.moving(end,1050*MS));
        assertEquals(11,m.position(end,1100*MS).x());
        assertFalse(m.moving(end,1100*MS));
    }
    @Test void burstPreservesTheDisplayedPositionAndFinishesBothEdges(){
        var m=new SnapshotMotion(t->2);
        m.accept(frame(0,unit("worker",10,10)),0);
        var first=unit("worker",11,10);
        m.accept(frame(2,first),100*MS);
        var before=m.position(first,200*MS);
        var end=unit("worker",12,10);
        m.accept(frame(4,end),200*MS);
        assertEquals(before,m.position(end,200*MS),"new packet must not teleport the sprite");
        assertTrue(m.active(200*MS));
        // During catch-up, each 10 ms sample is bounded by 120% configured speed.
        var previous=before;
        for(long t=210*MS;t<=1100*MS;t+=10*MS){
            var p=m.position(end,t);
            assertTrue(p.x()>=previous.x());
            assertTrue(p.x()-previous.x()<=0.024000001);
            assertEquals(10,p.y(),1e-8);
            previous=p;
        }
        assertEquals(12,previous.x(),1e-8);
        assertFalse(m.active(1100*MS));
    }
    @Test void singleMissedSnapshotStillInterpolatesKnownAdjacentCell(){
        var m=new SnapshotMotion(t->2);
        m.accept(frame(0,unit("worker",10,10)),0);
        var end=unit("worker",11,10);
        m.accept(frame(4,end),200*MS);
        assertEquals(10,m.position(end,200*MS).x());
        assertEquals(10.5,m.position(end,450*MS).x(),1e-8);
        assertEquals(11,m.position(end,700*MS).x());
        assertFalse(m.active(700*MS));
    }
    @Test void allFourDiagonalsHaveEuclideanDurationAndEightWayFacing(){
        for(int dx: new int[]{-1,1})for(int dy:new int[]{-1,1}){
            var motion=new SnapshotMotion(t->2);
            motion.accept(frame(0,unit("worker",10,10)),0);
            var end=unit("worker",10+dx,10+dy);
            long start=100*MS,duration=Math.round(Math.sqrt(2)*500*MS);
            motion.accept(frame(2,end),start);
            var halfway=motion.position(end,start+duration/2);
            assertEquals(10+dx*0.5,halfway.x(),1e-8);
            assertEquals(10+dy*0.5,halfway.y(),1e-8);
            assertEquals(dy>0?(dx>0?"SOUTHEAST":"SOUTHWEST"):(dx>0?"NORTHEAST":"NORTHWEST"),motion.facing(end,start+duration/2));
            assertTrue(motion.moving(end,start+500*MS));
            assertEquals(10+dx,motion.position(end,start+duration).x());
            assertEquals(10+dy,motion.position(end,start+duration).y());
            assertFalse(motion.active(start+duration));
        }
    }
    @Test void diagonalThenCardinalKeepsBothEdgesAndTurns(){
        var m=new SnapshotMotion(t->2);
        m.accept(frame(0,unit("worker",10,10)),0);
        for(int i=2;i<=14;i+=2)m.accept(frame(i,unit("worker",11,11)),(i/2)*100*MS);
        var end=unit("worker",11,12);
        m.accept(frame(16,end),800*MS);
        assertEquals("SOUTHEAST",m.facing(end,800*MS));
        assertEquals(11,m.position(end,900*MS).x());
        assertTrue(m.position(end,900*MS).y()>11);
        assertEquals("SOUTH",m.facing(end,900*MS));
    }
    @Test void distantCorrectionsNeverInventDiagonalPath(){
        var m=new SnapshotMotion(t->2);
        m.accept(frame(0,unit("worker",10,10)),0);
        var end=unit("worker",12,11);
        m.accept(frame(2,end),100*MS);
        assertEquals(12,m.position(end,100*MS).x());
        assertFalse(m.active(100*MS));
        var next=unit("worker",15,13);
        m.accept(frame(10,next),500*MS);
        assertFalse(m.active(500*MS));
    }
    @Test void adjacentStepAfterSeveralMissedSnapshotsStillWalks(){
        var m=new SnapshotMotion(t->2);
        var a=unit("worker",10,10);
        m.accept(frame(0,a),0);
        var b=unit("worker",11,11);
        m.accept(frame(8,b),400*MS);
        assertEquals(new SnapshotMotion.Position(10,10),m.position(b,400*MS));
        var p=m.position(b,750*MS);
        assertTrue(p.x()>10&&p.x()<11);
        assertEquals(p.x(),p.y(),1e-8);
        assertEquals("SOUTHEAST",m.facing(b,750*MS));
    }
    @Test void catchUpPreservesEveryKnownTurnEvenWithThreeQueuedEdges(){
        var m=new SnapshotMotion(t->2);
        var a=unit("worker",10,10);var b=unit("worker",11,10);
        var c=unit("worker",11,11);var d=unit("worker",10,11);
        m.accept(frame(0,a),0);m.accept(frame(2,b),100*MS);
        var before=m.position(b,200*MS);
        m.accept(frame(4,c),200*MS);
        assertEquals(before,m.position(c,200*MS));
        before=m.position(c,250*MS);
        m.accept(frame(6,d),250*MS);
        assertEquals(before,m.position(d,250*MS));
        boolean east=false,south=false,west=false;
        for(long t=250*MS;t<=1700*MS;t+=5*MS){
            var p=m.position(d,t);
            assertTrue((Math.abs(p.y()-10)<1e-8 && p.x()>=10 && p.x()<=11)
                    ||(Math.abs(p.x()-11)<1e-8&&p.y()>=10&&p.y()<=11)
                    ||(Math.abs(p.y()-11)<1e-8&&p.x()>=10&&p.x()<=11),
                    "no invented shortcut: "+p);
            if(m.moving(d,t)) switch(m.facing(d,t)){
                case "EAST" -> east=true;
                case "SOUTH" -> south=true;
                case "WEST" -> west=true;
                default -> fail("unexpected direction");
            }
        }
        assertTrue(east&&south&&west);
        assertEquals(new SnapshotMotion.Position(10,11),m.position(d,1700*MS));
        assertFalse(m.active(1700*MS));
    }
    @Test void reconnectResetsInsteadOfReplayingStaleEdges(){
        var m=new SnapshotMotion(t->2);
        m.accept(frame(0,unit("worker",10,10)),0);
        m.accept(frame(2,unit("worker",11,10)),100*MS);
        m.clear();
        var b=unit("worker",30,40);
        m.accept(frame(100,b),5000*MS);
        assertEquals(new SnapshotMotion.Position(30,40),m.position(b,5000*MS));
        assertFalse(m.active(5000*MS));
    }
    @Test void realTickCadenceAndJitterNeverTeleportOnKnownPath(){
        // Simulate the server credit rule at 20 ticks/s, snapshots at 10 Hz.
        // Long zigzag with both Euclidean diagonal cost and varied delivery jitter.
        for(double speed:new double[]{1,2,3}){
            var m=new SnapshotMotion(t->speed);
            int x=30,y=30,edge=0;
            double credit=0;
            long now=0;
            var prev=unit("worker",x,y);
            m.accept(frame(0,prev),0);
            long[] jitter={0,80,10,90,0,170,5,25,100,0};
            int[][] route={{1,1},{1,1},{1,0},{1,-1},{0,-1},{-1,-1},{-1,0},{-1,1},{0,1}};
            for(int tick=1;tick<=720;tick++){
                credit+=speed;
                var dir=route[edge%route.length];
                double cost=20*Math.hypot(dir[0],dir[1]);
                if(credit+1e-9>=cost){
                    credit-=cost;x+=dir[0];y+=dir[1];edge++;
                }
                if(tick%2!=0)continue;
                // Preserve TCP order; some arrivals are bunched together.
                long delivery=Math.max(now+MS,(tick*50+jitter[tick/2%jitter.length])*MS);
                var e=unit("worker",x,y);
                var pre=m.position(prev,delivery);
                var start=m.position(prev,now);
                assertTrue(Math.hypot(pre.x()-start.x(),pre.y()-start.y())
                        <=speed*1.2000001*(delivery-now)/1e9+1e-8);
                m.accept(frame(tick,e),delivery);
                var post=m.position(e,delivery);
                assertEquals(pre.x(),post.x(),1e-9,"x jumped, speed="+speed+" tick="+tick);
                assertEquals(pre.y(),post.y(),1e-9,"y jumped, speed="+speed+" tick="+tick);
                now=delivery;prev=e;
            }
            var p=m.position(prev,now+5_000*MS);
            assertEquals(x,p.x(),1e-8);assertEquals(y,p.y(),1e-8);
            assertFalse(m.active(now+5_000*MS));
        }
    }
    public static void main(String[] args){
        var t=new ContinuousMotionTest();
        t.readsOfficialMoveSpeeds();
        t.workerUsesFullStepTimeInsteadOfJumpThenPause();
        t.horseHandlesEarlyStepAndTurnsWithoutCuttingCorner();
        t.artilleryVisualTimingMatchesOneCellPerSecond();
        t.burstPreservesTheDisplayedPositionAndFinishesBothEdges();
        t.singleMissedSnapshotStillInterpolatesKnownAdjacentCell();
        t.allFourDiagonalsHaveEuclideanDurationAndEightWayFacing();
        t.diagonalThenCardinalKeepsBothEdgesAndTurns();
        t.distantCorrectionsNeverInventDiagonalPath();
        t.adjacentStepAfterSeveralMissedSnapshotsStillWalks();
        t.catchUpPreservesEveryKnownTurnEvenWithThreeQueuedEdges();
        t.reconnectResetsInsteadOfReplayingStaleEdges();
        t.realTickCadenceAndJitterNeverTeleportOnKnownPath();
        System.out.println("13/13 continuous-motion tests PASS");
    }
}
