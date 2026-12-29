package com.twinfront.frontend.audio;

import org.junit.jupiter.api.Test;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;

class PcmMixerTest {
    private static short first(byte[] bytes){return (short)((bytes[0]&255)|(bytes[1]<<8));}
    private static short[] tone(int value){short[] s=new short[100];Arrays.fill(s,(short)value);return s;}

    @Test void masterVolumeAndMuteAreSoftwareControlled(){
        var mixer=new PcmMixer(tone(10000));byte[] b=new byte[8];
        mixer.render(b,true,true,100);short full=first(b);assertTrue(full>0);
        mixer.render(b,true,true,50);assertEquals(Math.round(full*0.25),first(b),1);
        mixer.render(b,true,true,0);assertArrayEquals(new byte[8],b);
        mixer.render(b,true,false,100);assertArrayEquals(new byte[8],b);
    }
    @Test void musicStopsDuringMatchAndLoopsOnMenu(){
        var mixer=new PcmMixer(new short[]{1000,2000});byte[] b=new byte[8];
        mixer.render(b,false,true,100);assertArrayEquals(new byte[8],b);
        mixer.render(b,true,true,100);
        assertEquals(first(b),(short)((b[4]&255)|(b[5]<<8)));
        assertTrue(first(b)>0);
    }
    @Test void disabledSoundDropsQueuedNormalEffects(){
        var mixer=new PcmMixer(new short[0]);byte[] b=new byte[8];
        mixer.play(tone(10000),-1);mixer.render(b,false,false,80);
        assertArrayEquals(new byte[8],b);assertEquals(0,mixer.voiceCount());
        mixer.render(b,false,true,80);assertArrayEquals(new byte[8],b);
    }
    @Test void explicitPreviewUsesDraftGainWithoutChangingLiveGain(){
        var mixer=new PcmMixer(new short[0]);byte[] b=new byte[8];
        mixer.play(tone(10000),50);mixer.render(b,false,false,0);
        assertEquals(1500,first(b));mixer.dropEffects();
        mixer.render(b,false,false,0);assertArrayEquals(new byte[8],b);
    }
    @Test void boundedPolyphonyAndNoOverflowEvenAtMaximumInput(){
        var mixer=new PcmMixer(tone(32767));byte[] b=new byte[8];
        for(int i=0;i<100;i++)mixer.play(tone(32767),-1);
        assertEquals(PcmMixer.MAX_VOICES,mixer.voiceCount());
        mixer.render(b,true,true,100);
        assertTrue(first(b)>0&&first(b)<32767);
        mixer.dropEffects();assertEquals(0,mixer.voiceCount());
    }
    @Test void assetsAreDecodablePcmAndNonSilent() throws Exception{
        var music=GameAudio.load("/audio/menu.wav");
        assertEquals(44100*2*60,music.length);
        for(AudioCue c:AudioCue.values()){
            short[] data=GameAudio.load("/audio/"+c.file+".wav");
            assertTrue(data.length>=44100/5&&data.length<=44100*2*4,c.name());
            boolean nonSilent=false;for(short s:data)if(Math.abs((int)s)>100){nonSilent=true;break;}
            assertTrue(nonSilent,c.name());
        }
    }
}
