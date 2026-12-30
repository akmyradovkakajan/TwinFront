package com.twinfront.frontend.rendering;

import com.fasterxml.jackson.databind.JsonNode;

/** Four world orientations; a camera turn is not a construction turn. */
public final class FortificationVisual {
    private FortificationVisual(){}
    public static boolean rotatable(String type){return "wall".equals(type)||"gate".equals(type);}
    public static int next(int rotation){return (rotation+90)%360;}
    public static int angle(String type,int rotation,int camera){return Math.floorMod(camera*90+(rotatable(type)?rotation:0),360);}
    public static int readRotation(JsonNode entity){
        if(!rotatable(entity.path("type").asText()))return 0;
        var v=entity.get("rotationDegrees");
        if(v==null)return 0;
        if(!v.isIntegralNumber()||!v.canConvertToInt())throw new IllegalArgumentException("Invalid fortification rotation");
        int n=v.intValue();
        if(n!=0&&n!=90&&n!=180&&n!=270)throw new IllegalArgumentException("Invalid fortification rotation");
        return n;
    }
    // The original Byzantine wall artwork faces the same diagonal in all views.
    // Reflect only the incompatible pair at render time; no official files are altered.
    public static boolean mirror(String type,String faction,int angle){
        return "wall".equals(type)&&"byzantine".equals(faction)&&angle%180==0;
    }
    // Normalized inner wooden-door silhouettes of the existing eight approved gate images.
    // The arch and stone towers remain intact; the opening reveals the terrain underneath.
    public static double[] aperture(String faction,int angle){
        return switch(faction){
            case "ottoman" -> switch(angle){
                case 0 -> new double[]{.40,.93,.40,.59,.43,.49,.48,.44,.54,.42,.60,.45,.65,.50,.69,.59,.69,.90};
                case 90 -> new double[]{.318,.842,.318,.57,.333,.50,.356,.455,.38,.44,.41,.48,.44,.55,.46,.63,.46,.90};
                case 180 -> new double[]{.438,.91,.438,.60,.455,.54,.49,.49,.54,.46,.60,.45,.65,.48,.69,.55,.70,.87};
                default -> new double[]{.286,.84,.286,.59,.305,.52,.34,.47,.383,.45,.42,.47,.455,.53,.48,.61,.481,.90};
            };
            case "byzantine" -> switch(angle){
                case 0 -> new double[]{.385,.905,.385,.60,.412,.53,.46,.48,.52,.45,.58,.46,.64,.50,.69,.57,.70,.86};
                case 90 -> new double[]{.268,.79,.268,.55,.284,.49,.315,.43,.34,.42,.37,.46,.39,.53,.40,.62,.40,.86};
                case 180 -> new double[]{.458,.875,.458,.61,.48,.54,.52,.49,.56,.46,.61,.46,.67,.50,.71,.56,.725,.84};
                default -> new double[]{.24,.84,.24,.60,.265,.53,.30,.48,.345,.45,.39,.46,.43,.51,.46,.58,.464,.90};
            };
            default -> new double[0];
        };
    }
}
