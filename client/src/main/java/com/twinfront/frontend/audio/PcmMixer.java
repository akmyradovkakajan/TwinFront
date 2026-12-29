package com.twinfront.frontend.audio;

import java.util.ArrayList;
import java.util.List;

/** Small pure PCM mixer: bounded polyphony and software gain, independent of audio-driver volume support. */
final class PcmMixer {
    static final int MAX_VOICES = 6;
    private static final double MUSIC_GAIN = 0.35;
    private static final double EFFECT_GAIN = 0.60;
    private final short[] music;
    private final List<Voice> voices = new ArrayList<>(MAX_VOICES);
    private int musicPosition;

    private static final class Voice {
        final short[] samples;
        // -1 uses current live gain; preview uses the chosen draft gain.
        final int previewVolume;
        int index;
        Voice(short[] samples,int previewVolume) { this.samples=samples; this.previewVolume=previewVolume; }
    }

    PcmMixer(short[] music) { this.music=music; }

    void play(short[] samples,int previewVolume) {
        if (samples == null || samples.length == 0) return;
        if (voices.size() >= MAX_VOICES) {
            // Never let a mass battle discard an explicit settings preview.
            int index=-1;
            for(int i=0;i<voices.size();i++) if(voices.get(i).previewVolume<0){index=i;break;}
            if(index<0) index=0;
            voices.remove(index);
        }
        voices.add(new Voice(samples,previewVolume));
    }

    void dropEffects() { voices.clear(); }
    int voiceCount() { return voices.size(); }

    static double gain(boolean enabled,int volume) {
        double p=Math.max(0,Math.min(100,volume))/100.0;
        return enabled?p*p:0; // monotonic perceptual slider, exact zero at mute
    }

    /** Write interleaved stereo signed little-endian PCM16. Called only by the audio worker. */
    void render(byte[] output,boolean menu,boolean enabled,int volume) {
        double gain=gain(enabled,volume);
        if(gain==0) voices.removeIf(v->v.previewVolume<0);
        for(int i=0;i<output.length;i+=2) {
            double mix=0;
            if(menu&&gain>0&&music.length>0) {
                mix=music[musicPosition++]*MUSIC_GAIN*gain;
                if(musicPosition==music.length) musicPosition=0;
            }
            // Average simultaneous effects so a 400-unit battle cannot clip the mix.
            double effectGain=EFFECT_GAIN/Math.max(1,voices.size());
            for(int j=voices.size()-1;j>=0;j--) {
                Voice v=voices.get(j);
                double level=v.previewVolume<0?gain:gain(true,v.previewVolume);
                if(v.index<v.samples.length) mix+=v.samples[v.index++]*effectGain*level;
                if(v.index==v.samples.length) voices.remove(j);
            }
            int value=(int)Math.max(Short.MIN_VALUE,Math.min(Short.MAX_VALUE,Math.round(mix)));
            output[i]=(byte)value;
            output[i+1]=(byte)(value>>8);
        }
    }
}
