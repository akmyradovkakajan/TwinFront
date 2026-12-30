package com.twinfront.frontend.rendering;

import javafx.geometry.Point2D;
import javafx.scene.canvas.Canvas;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.paint.Color;
import java.util.Set;

/** One cached terrain raster, bounded-size dynamic markers; never issues gameplay commands. */
public final class MinimapView extends Canvas {
    /** Logical pixels. Fixed for the entire match; no binding to a parent preferred size. */
    public static final double DISPLAY_SIZE=192;
    private static final Color FRIEND=Color.web("#9BE9AD"), ENEMY=Color.web("#FF8678"), RESOURCE=Color.web("#D5BC74");
    private final PreviewMap map;
    private final WritableImage terrain;
    private MinimapGeometry geometry;
    private boolean navigating;
    private LiveSnapshot lastSnapshot;
    private Set<String> lastSelection=Set.of();
    private double lastWidth,lastHeight,lastViewWidth,lastViewHeight,lastX,lastY,lastZoom;
    private int lastDirection=-1;
    public MinimapView(PreviewMap map,Camera camera,Runnable cameraChanged){
        super(DISPLAY_SIZE,DISPLAY_SIZE);
        this.map=map;
        terrain=new WritableImage(map.width(),map.height());
        var pixels=terrain.getPixelWriter();
        for(int x=0;x<map.width();x++)for(int y=0;y<map.height();y++)
            pixels.setArgb(x,y,MinimapGeometry.terrainArgb(map.getTerrain(x,y)));
        setFocusTraversable(false);
        setOnMousePressed(e->{
            navigating=e.getButton()==MouseButton.PRIMARY&&geometry!=null&&geometry.contains(e.getX(),e.getY());
            if(navigating)navigate(e.getX(),e.getY(),camera,cameraChanged);
            e.consume();
        });
        setOnMouseDragged(e->{
            if(navigating&&e.isPrimaryButtonDown())navigate(e.getX(),e.getY(),camera,cameraChanged);
            e.consume();
        });
        setOnMouseReleased(e->{navigating=false;e.consume();});
        setOnMouseClicked(e->e.consume());
        setOnScroll(e->e.consume());
    }
    private void navigate(double x,double y,Camera camera,Runnable changed){
        var world=geometry.world(x,y);
        camera.focusOn(world.x(),world.y());
        changed.run();
    }
    public void paint(LiveSnapshot snapshot,Camera camera,double viewWidth,double viewHeight,Set<String> selected){
        double w=getWidth(),h=getHeight();
        if(w<=0||h<=0)return;
        // Animate the battlefield at its own rate; update the minimap only on changed data/view.
        if(snapshot==lastSnapshot&&selected.equals(lastSelection)&&w==lastWidth&&h==lastHeight&&
                viewWidth==lastViewWidth&&viewHeight==lastViewHeight&&camera.getCenterX()==lastX&&
                camera.getCenterY()==lastY&&camera.getZoom()==lastZoom&&camera.getDirection()==lastDirection)return;
        lastSnapshot=snapshot;lastSelection=Set.copyOf(selected);lastWidth=w;lastHeight=h;
        lastViewWidth=viewWidth;lastViewHeight=viewHeight;lastX=camera.getCenterX();lastY=camera.getCenterY();
        lastZoom=camera.getZoom();lastDirection=camera.getDirection();
        var g=geometry=MinimapGeometry.fit(w,h,map.width(),map.height());
        var gc=getGraphicsContext2D();
        gc.setFill(Color.web("#11191B"));gc.fillRect(0,0,w,h);
        gc.save();
        gc.beginPath();gc.rect(g.left(),g.top(),g.width(),g.height());gc.clip();
        gc.setImageSmoothing(false);gc.drawImage(terrain,g.left(),g.top(),g.width(),g.height());
        // Keep buildings below units, and neutral resources below both teams.
        for(int layer=0;layer<3;layer++){
            for(var entity:snapshot.entities()){
                var o=entity.sprite();
                if(layer!=(entity.unit()?2:entity.building()?1:0))continue;
                var marker=MinimapGeometry.marker(o,snapshot.ownSlot());
                if(marker==MinimapGeometry.Marker.HIDDEN)continue;
                var p=g.pixel(o.x(),o.y());
                Color color=switch(marker){
                    case FRIENDLY -> FRIEND;case OPPONENT -> ENEMY;case RESOURCE -> RESOURCE;
                    default -> Color.TRANSPARENT;
                };
                gc.setFill(color);
                if(entity.building()){
                    var edge=g.pixel(o.x()-.5,o.y()-.5);
                    double bw=Math.max(2,o.width()*g.scale()),bh=Math.max(2,o.height()*g.scale());
                    gc.fillRect(edge.x(),edge.y(),bw,bh);
                    if("keep".equals(o.type())){
                        gc.setStroke(Color.web("#F6E6B4"));gc.setLineWidth(1);
                        gc.strokeRect(edge.x()-.5,edge.y()-.5,bw+1,bh+1);
                    }
                }else if(entity.unit()){
                    double r=selected.contains(entity.id())?2.8:1.6;
                    if("sultan".equals(o.type())||"emperor".equals(o.type())){
                        gc.fillPolygon(new double[]{p.x(),p.x()+3,p.x(),p.x()-3},
                                new double[]{p.y()-3,p.y(),p.y()+3,p.y()},4);
                    }else gc.fillOval(p.x()-r,p.y()-r,2*r,2*r);
                    if(selected.contains(entity.id())){
                        gc.setStroke(Color.web("#FFF2C3"));gc.setLineWidth(1);
                        gc.strokeOval(p.x()-3.6,p.y()-3.6,7.2,7.2);
                    }
                }else gc.fillRect(p.x()-1,p.y()-1,2,2);
            }
        }
        // Invert the actual viewport projection at all four corners, including Q/E and zoom.
        double[] xx=new double[4],yy=new double[4];
        double[] sx={0,viewWidth,viewWidth,0},sy={0,0,viewHeight,viewHeight};
        for(int i=0;i<4;i++){
            Point2D world=camera.screenToGrid(sx[i],sy[i],viewWidth,viewHeight);
            var p=g.pixel(world.getX(),world.getY());xx[i]=p.x();yy[i]=p.y();
        }
        gc.setFill(Color.web("#FFF0C4",.09));gc.fillPolygon(xx,yy,4);
        gc.setStroke(Color.web("#FFF0C4"));gc.setLineWidth(1.2);gc.strokePolygon(xx,yy,4);
        gc.restore();
        gc.setStroke(Color.web("#B39C64"));gc.setLineWidth(1);
        gc.strokeRect(g.left()+.5,g.top()+.5,g.width()-1,g.height()-1);
    }
}
