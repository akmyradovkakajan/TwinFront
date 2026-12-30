package com.twinfront.frontend.rendering;

/** Fixed world axes regardless of the isometric camera's rotation. Tile centers are integers. */
public record MinimapGeometry(double left,double top,double scale,int columns,int rows) {
    public record Point(double x,double y) {}
    public static MinimapGeometry fit(double width,double height,int columns,int rows) {
        if(columns<=0||rows<=0||!Double.isFinite(width)||!Double.isFinite(height)||width<=0||height<=0)
            throw new IllegalArgumentException("Invalid minimap dimensions");
        double scale=Math.min(width/columns,height/rows);
        return new MinimapGeometry((width-columns*scale)/2,(height-rows*scale)/2,scale,columns,rows);
    }
    public double width(){return columns*scale;}
    public double height(){return rows*scale;}
    public boolean contains(double x,double y){return x>=left&&x<=left+width()&&y>=top&&y<=top+height();}
    public Point pixel(double x,double y){return new Point(left+(x+.5)*scale,top+(y+.5)*scale);}
    public Point world(double x,double y){
        return new Point(Math.clamp((x-left)/scale-.5,0,columns-1),
                         Math.clamp((y-top)/scale-.5,0,rows-1));
    }
    public static int terrainArgb(String terrain) {
        return switch(terrain==null?"":terrain){
            case "grass" -> 0xff727f49;
            case "forest" -> 0xff354e36;
            case "rock" -> 0xff8e9290;
            case "water" -> 0xff32637c;
            case "bridge" -> 0xffb59a6e;
            case "farm" -> 0xffa0864a;
            default -> 0xff515b4c;
        };
    }
    /** Resource objects have no player owner; teams are determined by slot, not faction. */
    public enum Marker { FRIENDLY, OPPONENT, RESOURCE, HIDDEN }
    public static Marker marker(PreviewMap.MapObject sprite,int ownSlot){
        if("resources".equals(sprite.category()))return sprite.amount()>0?Marker.RESOURCE:Marker.HIDDEN;
        if(sprite.hp()<=0||sprite.slot()<=0||
            (!"buildings".equals(sprite.category())&&!"units".equals(sprite.category())))return Marker.HIDDEN;
        return sprite.slot()==ownSlot?Marker.FRIENDLY:Marker.OPPONENT;
    }
}
