package com.twinfront.frontend.audio;

/** Client-only playback cues; not wire message types. */
public enum AudioCue {
    CONFIRM("confirm", 120), SWORD("sword", 180), ARROW("arrow", 180),
    CANNON("cannon", 450), CONSTRUCTION("construction", 240),
    GATHER("gather", 350), COLLAPSE("collapse", 500), RESULT("result", 1000);

    final String file;
    final long minIntervalNanos;
    AudioCue(String file, int milliseconds) {
        this.file = file;
        this.minIntervalNanos = milliseconds * 1_000_000L;
    }
}
