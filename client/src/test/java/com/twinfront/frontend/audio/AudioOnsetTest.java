package com.twinfront.frontend.audio;

import org.junit.jupiter.api.Test;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class AudioOnsetTest {
    @Test void trims300msLeadInWithStereoFrameAlignmentAndPreroll(){
        int rate=44100,lead=rate*2*3/10;
        short[] samples=new short[rate*2];
        Arrays.fill(samples,lead,samples.length,(short)10000);
        var trimmed=AudioOnset.trim(samples,rate);
        assertEquals(samples.length-lead+rate*2/100,trimmed.length);
        assertEquals(0,trimmed[0]);assertEquals(0,trimmed[1]);
        assertEquals(10000,trimmed[rate*2/100]);
    }
    @Test void immediateAndSilentSoundsAreUnchanged(){
        short[] tone=new short[100];Arrays.fill(tone,(short)2000);
        assertSame(tone,AudioOnset.trim(tone,44100));
        short[] silence=new short[2000];assertSame(silence,AudioOnset.trim(silence,44100));
    }
    @Test void actualGameSfxLeadInReducedButNeverLoseTransient()throws Exception{
        for(var cue:new AudioCue[]{AudioCue.CONSTRUCTION,AudioCue.GATHER,AudioCue.SWORD,AudioCue.ARROW,AudioCue.CANNON}){
            var original=GameAudio.load("/audio/"+cue.file+".wav");
            var trimmed=AudioOnset.trim(original,44100);
            assertTrue(original.length-trimmed.length>44100*2*.20,cue.toString());
            assertEquals(0,trimmed.length%2);
            int max1=0,max2=0;
            for(short sample:original)max1=Math.max(max1,Math.abs((int)sample));
            for(short sample:trimmed)max2=Math.max(max2,Math.abs((int)sample));
            assertEquals(max1,max2,cue.toString());
        }
    }
    @Test void collapseWaveIsValidAndTrimmed(){
        assertDoesNotThrow(()->{
            var raw=GameAudio.load("/audio/collapse.wav");
            assertEquals(44100*2*2.5,raw.length);
            assertTrue(AudioOnset.trim(raw,44100).length<raw.length);
        });
    }
}
