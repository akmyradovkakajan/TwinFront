package com.twinfront.frontend.rendering;

/** 0=screen NE, 1=SE, 2=SW, 3=NW at reference camera. */
public final class SpriteDirection {
    private SpriteDirection(){}
    /** Temporary side-facing visual fallback. This does NOT create a missing rear/front view. */
    public static boolean mirrorNeutral(int direction) {
        int d = Math.floorMod(direction,4);
        return d==2 || d==3;
    }
    public static int forUnit(String facing,int cameraDirection){
        int world=switch(facing==null?"":facing){
            case "NORTH" -> 0;case "EAST" -> 1;case "SOUTH" -> 2;case "WEST" -> 3;
            default -> 0;
        };
        return Math.floorMod(world+cameraDirection,4);
    }
}
