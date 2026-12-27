package com.twinfront.frontend.rendering;

/** Compact neutral animation artwork: 8 locomotion + 8 action cells, row-major. */
public final class AnimationAtlas {
    public static final int CELL=256, SIZE=CELL*4;
    public static final int REFERENCE=200, BASELINE_PADDING=4;
    private AnimationAtlas(){}
    public static int index(AnimationDirector.Clip clip,int frame){
        if(frame<0||frame>=AnimationDirector.FRAMES||clip==AnimationDirector.Clip.IDLE)
            throw new IllegalArgumentException("Invalid animation frame");
        return (clip==AnimationDirector.Clip.WALK?0:8)+frame;
    }
    public static int x(int index){return (index%4)*CELL;}
    public static int y(int index){return (index/4)*CELL;}
}
