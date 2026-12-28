package com.twinfront.frontend.network;

import java.util.concurrent.TimeUnit;

/** Local retry budget only. The server alone decides its actual disconnect deadline and result. */
final class ReconnectWindow {
    static final long WINDOW_NS=TimeUnit.SECONDS.toNanos(30);
    private long deadline;
    private boolean active;
    synchronized void start(long now){
        if(!active){deadline=now+WINDOW_NS;active=true;}
    }
    synchronized boolean active(){return active;}
    synchronized boolean expired(long now){return active&&deadline-now<=0;}
    synchronized long remainingNanos(long now){return active?Math.max(0,deadline-now):0;}
    synchronized int remainingSeconds(long now){
        long left=remainingNanos(now);
        return (int)((left+999_999_999L)/1_000_000_000L);
    }
    synchronized void clear(){active=false;deadline=0;}
}
