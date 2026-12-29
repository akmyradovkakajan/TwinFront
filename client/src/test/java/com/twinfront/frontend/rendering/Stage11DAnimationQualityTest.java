package com.twinfront.frontend.rendering;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.twinfront.frontend.rendering.AnimationDirector.Clip.*;
import static com.twinfront.frontend.rendering.CombatParticles.Kind.*;

class Stage11DAnimationQualityTest {
    static AnimationDirector.Visual visual(AnimationDirector.Clip clip,double p,String facing){
        return new AnimationDirector.Visual(clip,AnimationDirector.frame(p),facing,p,1);
    }
    @Test void blendPreservesAuthoredFrameAndOnlyBlendsNearBoundary(){
        var a=AnimationQuality.frames(visual(WALK,.07,"NORTH"));
        assertEquals(0,a.from().frame());assertEquals(0,a.mix());
        var b=AnimationQuality.frames(visual(WALK,.11875,"NORTH"));
        assertEquals(1,b.to().frame()); assertTrue(b.mix()>.8&&b.mix()<1);
    }
    @Test void walkWrapsButAttackDoesNotRestart(){
        var walk=AnimationQuality.frames(visual(WALK,.999,"EAST"));
        assertEquals(7,walk.from().frame());assertEquals(0,walk.to().frame());
        assertTrue(walk.mix()>.99);
        var attack=AnimationQuality.frames(visual(ATTACK,.999,"EAST"));
        assertEquals(7,attack.to().frame());assertEquals(0,attack.mix());
    }
    @Test void transparentEdgesBlendWithoutDimmingOpaqueCore(){
        for(int i=0;i<=100;i++){
            var w=AnimationQuality.overlapWeights(i/100.0);
            assertTrue(w.from()>=0&&w.from()<=1&&w.to()>=0&&w.to()<=1);
            assertEquals(1,Math.max(w.from(),w.to()),1e-9);
        }
    }
    @Test void transitionIsClockDrivenAndRetainsPreviousDirection(){
        var t=new AnimationQuality.Transitions();
        long n=1_000_000_000;
        var a=visual(WALK,.20,"NORTH"); var b=visual(WALK,.21,"NORTHEAST");
        assertEquals(1,t.sample("u",a,n).mix());
        var start=t.sample("u",b,n+1);
        assertEquals(a,start.previous());assertEquals(0,start.mix());
        long mid=n+1+AnimationQuality.TRANSITION_NS/2;
        assertEquals(.5,t.sample("u",b,mid).mix(),1e-8);
        assertEquals(t.sample("u",b,mid),t.sample("u",b,mid));
        assertTrue(t.active(mid));
        assertNull(t.sample("u",b,n+1+AnimationQuality.TRANSITION_NS).previous());
        t.remove("u");assertNull(t.latest("u"));
    }
    @Test void idleAndRecoilAreDeterministicAndSmall(){
        var idle=visual(IDLE,0,"SOUTH");
        long now=1_000_000_000L;
        var m=AnimationQuality.unitMotion("worker",idle,"worker1",now,1,0);
        assertEquals(m,AnimationQuality.unitMotion("worker",idle,"worker1",now,1,0));
        assertEquals(0,m.x());assertEquals(0,m.y());assertTrue(Math.abs(m.scaleY()-1)<=.0120001);
        assertEquals(0,AnimationQuality.unitMotion("artillery",visual(ATTACK,.49,"EAST"),"a",now,1,0).x());
        assertEquals(0,AnimationQuality.unitMotion("artillery",visual(ATTACK,.50,"EAST"),"a",now,1,0).x());
        assertTrue(AnimationQuality.unitMotion("artillery",visual(ATTACK,.525,"EAST"),"a",now,1,0).x()<-2);
        assertTrue(Math.abs(AnimationQuality.unitMotion("artillery",visual(ATTACK,.99,"EAST"),"a",now,1,0).x())<.1);
    }
    @Test void collapseStartsAtOriginalPoseAndFadesOnlyAtEnd(){
        var a=AnimationQuality.collapse("swordsman",false,0,1,49,13);
        assertEquals(1,a.scaleY());assertEquals(0,a.tilt());assertEquals(1,a.opacity());
        var b=AnimationQuality.collapse("swordsman",false,.5,1,49,13);
        assertTrue(b.scaleY()<1);assertTrue(b.tilt()>45);assertEquals(1,b.opacity());
        assertEquals(0,AnimationQuality.collapse("swordsman",false,1,1,49,13).opacity());
        var cannon=AnimationQuality.collapse("artillery",false,.5,1,54,20);
        assertTrue(Math.abs(cannon.tilt())<10);
        var building=AnimationQuality.collapse("keep",true,.5,1,200,80);
        assertEquals(0,building.tilt());assertTrue(building.offsetY()>0);
    }
    @Test void hpThresholdsAndConstructionAreDistinct(){
        assertEquals(AnimationQuality.Damage.HEALTHY,AnimationQuality.damage(76,100,true));
        assertEquals(AnimationQuality.Damage.WORN,AnimationQuality.damage(75,100,true));
        assertEquals(AnimationQuality.Damage.DAMAGED,AnimationQuality.damage(50,100,true));
        assertEquals(AnimationQuality.Damage.CRITICAL,AnimationQuality.damage(25,100,true));
        assertEquals(AnimationQuality.Damage.HEALTHY,AnimationQuality.damage(1,100,false));
        assertEquals(0,AnimationQuality.damageOpacity(100,100,true));
        assertTrue(AnimationQuality.damageOpacity(20,100,true)>AnimationQuality.damageOpacity(60,100,true));
    }
    @Test void buildingSmokeFollowsHpAndStoneWallDoesNotBurn(){
        var health=AnimationQuality.Damage.HEALTHY; var critical=AnimationQuality.Damage.CRITICAL;
        assertTrue(CombatParticles.building("b","keep",health,1_000_000,100,120,16).isEmpty());
        var fire=CombatParticles.building("b","keep",critical,1_000_000,100,120,16);
        assertTrue(fire.stream().anyMatch(p->p.kind()==SMOKE));
        assertTrue(fire.stream().anyMatch(p->p.kind()==FLAME));
        assertFalse(CombatParticles.building("b","wall",critical,1_000_000,64,42,16).stream().anyMatch(p->p.kind()==FLAME));
    }
    @Test void shotAndImpactParticlesAreBoundedAndFade(){
        assertTrue(CombatParticles.muzzle("a",0,1,0).stream().anyMatch(p->p.kind()==FLASH));
        assertTrue(CombatParticles.muzzle("a",.2,1,0).stream().anyMatch(p->p.kind()==SMOKE));
        for(int i=0;i<=100;i++){
            double p=i/100.0; var list=CombatParticles.impact(AnimationDirector.ImpactKind.CANNON,"shot",p);
            assertEquals(list,CombatParticles.impact(AnimationDirector.ImpactKind.CANNON,"shot",p));
            assertTrue(list.size()<=30);assertTrue(list.stream().allMatch(x->x.opacity()>0&&x.opacity()<=1&&x.width()>0&&x.height()>0));
        }
        assertTrue(CombatParticles.collapse("b",true,1,48).isEmpty());
    }
    @Test void parabolicFlightMatchesEndpointsAndTangent(){
        var a=CombatParticles.flight(10,20,50,40,12,0);
        var b=CombatParticles.flight(10,20,50,40,12,1);
        var c=CombatParticles.flight(10,20,50,40,12,.5);
        assertEquals(10,a.x());assertEquals(20,a.y());assertEquals(50,b.x());assertEquals(40,b.y());
        assertEquals(30,c.x());assertEquals(18,c.y());assertEquals(20,c.vy());
    }
}
