package com.twinfront.frontend.rendering;

/** Presentation compass, independent of the four-valued shared/wire Facing enum.
 * At camera 0: N=0 (screen NE), NE=45 (screen E), E=90 (screen SE), SE=135 (screen S),
 * S=180 (screen SW), SW=225 (screen W), W=270 (screen NW), NW=315 (screen N).
 * Rotating the camera by one quarter-turn adds 90 degrees. Buildings remain four-view. */
public final class SpriteDirection {
    private SpriteDirection(){}
    private static final String[] HEADINGS={"NORTH","NORTHEAST","EAST","SOUTHEAST","SOUTH","SOUTHWEST","WEST","NORTHWEST"};

    public static int worldIndex(String facing){
        if(facing!=null)for(int i=0;i<HEADINGS.length;i++)if(HEADINGS[i].equals(facing))return i;
        return 0;
    }
    public static String fromVector(double dx,double dy,String fallback){
        if(!Double.isFinite(dx)||!Double.isFinite(dy)||dx==0&&dy==0)return fallback;
        int index=Math.floorMod((int)Math.round(Math.atan2(dx,-dy)/(Math.PI/4)),8);
        return HEADINGS[index];
    }
    /** Student 2's actual tie-to-X mapping; use only when comparing compatible wire Facing. */
    public static String wireFacing(String heading){
        return switch(heading==null?"":heading){
            case "NORTH" -> "NORTH";
            case "NORTHEAST","EAST","SOUTHEAST" -> "EAST";
            case "SOUTH" -> "SOUTH";
            case "SOUTHWEST","WEST","NORTHWEST" -> "WEST";
            default -> "";
        };
    }
    public static int angleForUnit(String facing,int cameraDirection){
        return Math.floorMod(worldIndex(facing)*45+Math.floorMod(cameraDirection,4)*90,360);
    }
    /** Legacy cardinal-only API kept for existing tests and preview users. */
    public static int forUnit(String facing,int cameraDirection){
        return Math.floorMod(worldIndex(wireFacing(facing))/2+cameraDirection,4);
    }
    public static int nearestLegacyAngle(int angle){
        return Math.floorMod((Math.floorMod(angle,360)+45)/90*90,360);
    }
    public static boolean mirrorNeutral(int direction){
        return mirrorNeutralAngle(Math.floorMod(direction,4)*90);
    }
    public static boolean mirrorNeutralAngle(int angle){
        int a=Math.floorMod(angle,360);
        return a>=180&&a<=270;
    }
    public static double screenX(int angle){return Math.sin(Math.toRadians(Math.floorMod(angle+45,360)));}
    public static double screenY(int angle){return -Math.cos(Math.toRadians(Math.floorMod(angle+45,360)));}
}
