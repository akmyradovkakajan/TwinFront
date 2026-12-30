package com.twinfront.frontend.rendering;

import javafx.geometry.Point2D;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.paint.ImagePattern;
import java.util.HashMap;
import java.util.Map;
import java.util.List;

/** Draw contiguous terrain, not the individual grid outlines. The logical grid remains unchanged. */
public final class TerrainRenderer {
    private PreviewMap cachedMap;
    private List<TerrainRegions.Region> regions = List.of();
    private final AssetManager assets;
    private final Map<String,Paint> paints = new HashMap<>();
    public TerrainRenderer(AssetManager assets) { this.assets=assets; }

    public void render(GraphicsContext gc, Camera camera, PreviewMap map, double width, double height,
                       int selectedX, int selectedY) {
        if (cachedMap != map) {
            regions=TerrainRegions.of(map);
            cachedMap=map;
        }
        Point2D origin=camera.getOrigin(width,height);
        // Solid full-map backing prevents screen background appearing through antialiased tile seams.
        // Draw in grid/world coordinates. Image patterns follow pan, zoom and all camera rotations.
        var p0=IsometricProjection.gridToScreen(0,0,camera.getDirection(),origin.getX(),origin.getY(),camera.getZoom());
        var px=IsometricProjection.gridToScreen(1,0,camera.getDirection(),origin.getX(),origin.getY(),camera.getZoom());
        var py=IsometricProjection.gridToScreen(0,1,camera.getDirection(),origin.getX(),origin.getY(),camera.getZoom());
        gc.save();
        gc.transform(px.getX()-p0.getX(),px.getY()-p0.getY(),
                py.getX()-p0.getX(),py.getY()-p0.getY(),p0.getX(),p0.getY());
        gc.setFill(paint("grass"));
        gc.fillRect(-0.5,-0.5,map.width(),map.height());
        // The inverse projection is affine. A conservative world bounding box
        // rejects only rectangles wholly outside the viewport, retaining edge pixels.
        var a=camera.screenToGrid(-2,-2,width,height);
        var b=camera.screenToGrid(width+2,-2,width,height);
        var c=camera.screenToGrid(-2,height+2,width,height);
        var d=camera.screenToGrid(width+2,height+2,width,height);
        double minX=Math.min(Math.min(a.getX(),b.getX()),Math.min(c.getX(),d.getX()));
        double maxX=Math.max(Math.max(a.getX(),b.getX()),Math.max(c.getX(),d.getX()));
        double minY=Math.min(Math.min(a.getY(),b.getY()),Math.min(c.getY(),d.getY()));
        double maxY=Math.max(Math.max(a.getY(),b.getY()),Math.max(c.getY(),d.getY()));
        for(var r:regions){
            if(r.x()-0.5>maxX||r.x()+r.width()-0.5<minX||
               r.y()-0.5>maxY||r.y()+r.height()-0.5<minY)continue;
            if("grass".equals(r.type()))continue;
            gc.setFill(paint(r.type()));
            gc.fillRect(r.x()-0.5,r.y()-0.5,r.width(),r.height());
        }
        gc.restore();
        if(selectedX>=0 && selectedY>=0 && selectedX<map.width() && selectedY<map.height())
            polygon(gc,camera,origin,selectedX,selectedY,1,1,Color.web("#FFD45B",0.24),true);
    }

    public void renderPlacement(GraphicsContext gc,Camera camera,double width,double height,
                                InteractionRules.Placement placement){
        if(placement==null)return;
        var origin=camera.getOrigin(width,height);
        // Draw the candidate footprint only, even if the cell is invalid.
        polygon(gc,camera,origin,placement.x(),placement.y(),placement.width(),placement.height(),
                placement.valid()?Color.web("#44DF79",0.5):Color.web("#EB524B",0.55),false);
    }

    private static void polygon(GraphicsContext gc, Camera c, Point2D origin,
                                int x,int y,int w,int h,Color fill,boolean selected) {
        double[] gx={x-0.5,x+w-0.5,x+w-0.5,x-0.5};
        double[] gy={y-0.5,y-0.5,y+h-0.5,y+h-0.5};
        double[] px=new double[4],py=new double[4];
        for(int i=0;i<4;i++){
            var p=IsometricProjection.gridToScreen(gx[i],gy[i],c.getDirection(),origin.getX(),origin.getY(),c.getZoom());
            px[i]=p.getX();py[i]=p.getY();
        }
        gc.setFill(fill);gc.fillPolygon(px,py,4);
        if(selected){gc.setStroke(Color.web("#FFD45B"));gc.setLineWidth(2);gc.strokePolygon(px,py,4);}
    }
    private Paint paint(String terrain){
        return paints.computeIfAbsent(terrain,type->{
            var texture=assets.getImage("terrain/"+type+".png");
            // Patterns use an absolute world-space repeat, not one repeated image per cell.
            double repeat=switch(type){
                case "bridge","farm" -> 4;
                default -> 8;
            };
            return texture==null?color(type):new ImagePattern(texture,0,0,repeat,repeat,false);
        });
    }
    private static Color color(String terrain){
        return switch(terrain){
            case "forest" -> Color.web("#476440");
            case "rock" -> Color.web("#85877D");
            case "water" -> Color.web("#467FAD");
            case "bridge" -> Color.web("#B88D59");
            case "farm" -> Color.web("#C0AC68");
            default -> Color.web("#789354");
        };
    }
}
