package com.twinfront.frontend.audio;

import javax.sound.sampled.*;
import java.io.*;
import java.util.EnumMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.LockSupport;

/**
 * Java Sound output runs on one daemon thread, never on JavaFX rendering/network threads.
 * All clips are preloaded PCM16 44.1kHz stereo and mixed with software master gain.
 * Missing audio/device failure is nonfatal. Nothing is written to the network.
 */
public final class GameAudio implements AutoCloseable {
    private static final AudioFormat FORMAT=new AudioFormat(44100,16,2,true,false);
    private static final int CHUNK=441*4; // 10 ms, stereo PCM
    private record State(boolean enabled,int volume,boolean menu,long generation) {}
    private record Request(AudioCue cue,int previewVolume,long generation,long createdAt) {}
    private static final long STALE_NS=250_000_000L;
    private volatile State state=new State(true,80,false,0);
    private final ArrayBlockingQueue<Request> pending=new ArrayBlockingQueue<>(32);
    private final EnumMap<AudioCue,Long> last=new EnumMap<>(AudioCue.class);
    private final AtomicBoolean started=new AtomicBoolean();
    private volatile boolean closed;
    private volatile String status="Audio is not initialized.";
    private Thread worker;

    public synchronized void preferences(boolean enabled,int volume) {
        State s=state;
        // Bump generation on mute to invalidate already queued sounds.
        boolean muted=!enabled||volume==0;
        state=new State(enabled,Math.max(0,Math.min(100,volume)),s.menu(),s.generation()+(muted?1:0));
        if(muted){pending.clear();last.clear();}
    }

    public synchronized void menuMusic(boolean active) {
        if(closed)return;
        State s=state;
        if(s.menu()!=active){
            state=new State(s.enabled(),s.volume(),active,s.generation()+1);
            pending.clear();last.clear();
        }
        start();
    }

    public synchronized void play(AudioCue cue) {
        State s=state;
        if(closed||!s.enabled()||s.volume()==0||cue==null)return;
        long now=System.nanoTime();
        Long previous=last.get(cue);
        if(previous!=null&&now-previous<cue.minIntervalNanos)return;
        if(pending.offer(new Request(cue,-1,s.generation(),now)))last.put(cue,now);
        start();
    }

    /** Explicit draft sound preview, no disk write and no change to menu music. */
    public synchronized void preview(boolean enabled,int volume) {
        if(closed||!enabled||volume<=0)return;
        State s=state;
        pending.offer(new Request(AudioCue.CONFIRM,Math.min(100,volume),s.generation(),System.nanoTime()));
        start();
    }

    public String status() { return status; }

    private void start() {
        if(closed||!started.compareAndSet(false,true))return;
        status="Initializing audio…";
        worker=new Thread(this::run,"lords-audio");
        worker.setDaemon(true);
        worker.start();
    }

    private void run() {
        try {
            short[] music=load("/audio/menu.wav");
            EnumMap<AudioCue,short[]> clips=new EnumMap<>(AudioCue.class);
            for(AudioCue cue:AudioCue.values()){
                try{clips.put(cue,AudioOnset.trim(load("/audio/"+cue.file+".wav"),44100));}
                catch(IOException|UnsupportedAudioFileException ex){
                    // A missing optional effect must not silence the whole game.
                    if(cue!=AudioCue.COLLAPSE)throw ex;
                }
            }
            PcmMixer mixer=new PcmMixer(music);
            try(SourceDataLine line=AudioSystem.getSourceDataLine(FORMAT)) {
                line.open(FORMAT,CHUNK*3);
                line.start();
                status="Audio ready.";
                byte[] buffer=new byte[CHUNK];
                long generation=-1;
                while(!closed) {
                    // Do not fill a device's potentially much larger default buffer.
                    // Keep the software lead to roughly two chunks (~20ms).
                    int queued=Math.max(0,line.getBufferSize()-line.available());
                    if(queued>CHUNK*2){LockSupport.parkNanos(2_000_000L);continue;}
                    State s=state;
                    if(generation!=s.generation()){
                        mixer.dropEffects();generation=s.generation();
                    }
                    Request request;
                    while((request=pending.peek())!=null) {
                        // Leave a request for a newer scene/preferences generation to the next cycle.
                        if(request.generation()>generation)break;
                        request=pending.poll();
                        if(request==null)continue;
                        if(request.generation()>generation){pending.offer(request);break;}
                        if(request.generation()!=generation)continue;
                        if(request.previewVolume()<0&&request.cue()!=AudioCue.RESULT&&
                                System.nanoTime()-request.createdAt()>STALE_NS)continue;
                        if(request.previewVolume()>=0||(s.enabled()&&s.volume()>0))
                            mixer.play(clips.get(request.cue()),request.previewVolume());
                    }
                    mixer.render(buffer,s.menu(),s.enabled(),s.volume());
                    line.write(buffer,0,buffer.length);
                }
                line.stop();line.flush();
            }
        } catch (Exception | LinkageError ex) {
            status="Audio unavailable on this device: "+ex.getClass().getSimpleName();
            pending.clear();
            System.err.println("[Lords Of Kings] "+status);
        }
    }

    /** Audio asset validation is also exercised by unit tests without opening an audio device. */
    static short[] load(String path) throws IOException, UnsupportedAudioFileException {
        try(InputStream resource=GameAudio.class.getResourceAsStream(path)) {
            if(resource==null)throw new FileNotFoundException(path);
            try(AudioInputStream in=AudioSystem.getAudioInputStream(new BufferedInputStream(resource))) {
                if(!in.getFormat().matches(FORMAT))throw new IOException("Unexpected PCM format: "+path);
                byte[] b=in.readAllBytes();
                if(b.length==0||b.length%4!=0||b.length>FORMAT.getFrameRate()*4*180)
                    throw new IOException("Invalid PCM clip size: "+path);
                short[] samples=new short[b.length/2];
                for(int i=0;i<samples.length;i++)
                    samples[i]=(short)((b[2*i]&255)|(b[2*i+1]<<8));
                return samples;
            }
        }
    }

    @Override public synchronized void close() {
        closed=true;pending.clear();last.clear();
        // The daemon closes its own line; do not wait for a device from the UI thread.
        if(worker!=null)worker.interrupt();
    }
}
