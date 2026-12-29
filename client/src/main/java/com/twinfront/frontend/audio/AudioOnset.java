package com.twinfront.frontend.audio;

import java.util.Arrays;

/** Trim low-level SFX lead-in while preserving stereo, a pre-roll and a short click-free ramp. */
final class AudioOnset {
    private AudioOnset(){}
    static short[] trim(short[] samples,int sampleRate){
        if(samples==null||samples.length<4||sampleRate<=0||samples.length%2!=0)return samples;
        int window=Math.max(2,(sampleRate/100)*2); // interleaved stereo, 10 ms
        double peak=0;
        for(int i=0;i<samples.length;i+=window)peak=Math.max(peak,rms(samples,i,window));
        if(peak<50)return samples; // no meaningful onset found
        double threshold=Math.max(50,peak*.10);
        int start=0;
        for(int i=0;i<samples.length;i+=window)if(rms(samples,i,window)>=threshold){start=Math.max(0,i-window);break;}
        if(start==0)return samples;
        short[] out=Arrays.copyOfRange(samples,start,samples.length);
        int fade=Math.min(out.length/2,Math.max(1,sampleRate/250)); // 4ms
        for(int frame=0;frame<fade;frame++){
            double gain=frame/(double)fade;
            out[frame*2]=(short)Math.round(out[frame*2]*gain);
            out[frame*2+1]=(short)Math.round(out[frame*2+1]*gain);
        }
        return out;
    }
    private static double rms(short[] samples,int index,int window){
        int end=Math.min(samples.length,index+window);double power=0;
        for(int j=index;j<end;j++)power+=(double)samples[j]*samples[j];
        return Math.sqrt(power/(end-index));
    }
}
