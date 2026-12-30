package com.twinfront.frontend.rendering;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.Map;

/**
 * Runtime-only geometry derived from the reviewed directional textures. A one-cell
 * fortification's baseline always spans the same two isometric edge midpoints.
 * No approved image file or manifest is rewritten.
 */
public final class FortificationArt {
    private FortificationArt(){}
    public static final int WIDTH=64, HEIGHT=84, FOOT=20, SCALE=4;
    private static final int CX=WIDTH*SCALE/2, CY=(HEIGHT-FOOT)*SCALE;
    public static final int NORTH=1,EAST=2,SOUTH=4,WEST=8;
    private static final int[] DX={0,1,0,-1},DY={-1,0,1,0};
    public static int straight(int angle){return angle%180==0?NORTH|SOUTH:EAST|WEST;}
    public static long cell(int x,int y){return ((long)x<<32)^(y&0xffffffffL);}
    public static int connectedMask(PreviewMap.MapObject wall,Map<Long,PreviewMap.MapObject> grid){
        int primary=straight(wall.rotationDegrees());
        if(!"wall".equals(wall.type()))return primary;
        int neighbors=0;
        for(int i=0;i<4;i++){
            int bit=1<<i;
            var other=grid.get(cell(wall.x()+DX[i],wall.y()+DY[i]));
            if(other==null||other.slot()!=wall.slot()||!wall.faction().equals(other.faction()))continue;
            int otherAxis=straight(other.rotationDegrees());
            if("gate".equals(other.type())){
                if((otherAxis&bit)!=0)neighbors|=bit;
            }else if("wall".equals(other.type())&&((primary|otherAxis)&bit)!=0)neighbors|=bit;
        }
        // A real two-edge bend is an elbow, not two full overlapping parallel walls.
        if(Integer.bitCount(neighbors)>=2)return neighbors;
        return primary|neighbors;
    }
    public static int screenMask(int worldMask,int camera){
        int result=0;for(int i=0;i<4;i++)if((worldMask&(1<<i))!=0)result|=1<<Math.floorMod(i+camera,4);
        return result;
    }
    /** Base endpoints in normalized source-image coordinates, left then right in the final view. */
    static double[] anchors(String faction,String type,int angle){
        if("wall".equals(type)){
            if("ottoman".equals(faction))return switch(angle){
                case 0 -> new double[]{.075,.945,.926,.543,52};
                case 90 -> new double[]{.285,.545,.685,.945,52};
                case 180 -> new double[]{.125,.945,.921,.515,52};
                default -> new double[]{.145,.635,.817,.945,52};
            };
            // The two wide Byzantine originals both face down-right. Reflect by
            // reversing their source endpoints rather than making duplicate art.
            return switch(angle){
                case 0 -> new double[]{.922,.947,.075,.782,49};
                case 90 -> new double[]{.278,.603,.687,.947,49};
                case 180 -> new double[]{.925,.933,.078,.785,49};
                default -> new double[]{.283,.603,.704,.947,49};
            };
        }
        if("ottoman".equals(faction))return switch(angle){
            case 0 -> new double[]{.135,.94,.868,.853,61};
            case 90 -> new double[]{.184,.805,.717,.945,61};
            case 180 -> new double[]{.166,.931,.880,.842,61};
            default -> new double[]{.115,.826,.835,.945,61};
        };
        return switch(angle){
            case 0 -> new double[]{.124,.938,.882,.846,61};
            case 90 -> new double[]{.196,.797,.716,.946,61};
            case 180 -> new double[]{.158,.931,.892,.852,61};
            default -> new double[]{.100,.827,.847,.942,61};
        };
    }
    /** Transform from normalized source pixels to world-screen coordinates relative to tile center. */
    static double[] matrix(String faction,String type,int angle){
        double[] a=anchors(faction,type,angle);
        double leftY=angle%180==0?8:-8,rightY=-leftY;
        // One pixel of overlap at the base seams, preserving the approved stone texture.
        double sx=33.6/(a[2]-a[0]),sy=a[4];
        double shear=(rightY-leftY-sy*(a[3]-a[1]))/(a[2]-a[0]);
        return new double[]{sx,0,shear,sy,-16.8-sx*a[0],leftY-shear*a[0]-sy*a[1]};
    }
    private static BufferedImage canvas(){return new BufferedImage(WIDTH*SCALE,HEIGHT*SCALE,BufferedImage.TYPE_INT_ARGB);}
    private static Graphics2D graphics(BufferedImage im){
        var g=im.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        return g;
    }
    public static BufferedImage openDoor(BufferedImage source,String faction,int angle){
        var im=new BufferedImage(source.getWidth(),source.getHeight(),BufferedImage.TYPE_INT_ARGB);
        var g=graphics(im);g.drawImage(source,0,0,null);
        double[] polygon=FortificationVisual.aperture(faction,angle);
        if(polygon.length>=6){
            var path=new Path2D.Double();
            // The aperture follows the wooden arch itself, not the stone surround.
            path.moveTo(polygon[0]*im.getWidth(),polygon[1]*im.getHeight());
            for(int i=2;i<polygon.length;i+=2)path.lineTo(polygon[i]*im.getWidth(),polygon[i+1]*im.getHeight());
            path.closePath();
            g.setComposite(AlphaComposite.Clear);g.fill(path);
            // A narrow antialiased edge removes any remaining door-coloured seam.
            g.setStroke(new java.awt.BasicStroke(Math.max(1,im.getWidth()*.012f),java.awt.BasicStroke.CAP_ROUND,java.awt.BasicStroke.JOIN_ROUND));
            g.draw(path);
        }
        g.dispose();return im;
    }
    public static BufferedImage normalize(BufferedImage source,String faction,String type,int angle,boolean open){
        var im=canvas();
        var g=graphics(im);double[] m=matrix(faction,type,angle);
        var transform=new AffineTransform(
                m[0]*SCALE/source.getWidth(),m[2]*SCALE/source.getWidth(),
                0,m[3]*SCALE/source.getHeight(),CX+m[4]*SCALE,CY+m[5]*SCALE);
        g.drawImage(open&&"gate".equals(type)?openDoor(source,faction,angle):source,transform,null);
        g.dispose();return im;
    }
    /** Reuse the same full normalized atlas parts for junctions; crop at their centerline. */
    public static BufferedImage join(BufferedImage rising,BufferedImage falling,int screenMask){
        if(screenMask==(NORTH|SOUTH))return rising;
        if(screenMask==(EAST|WEST))return falling;
        BufferedImage im=canvas();var g=graphics(im);
        // Back arms before front arms, with small shared center overlap.
        int[] order={NORTH,WEST,EAST,SOUTH};
        for(int bit:order)if((screenMask&bit)!=0){
            boolean right=bit==NORTH||bit==EAST;
            var p=(bit==NORTH||bit==SOUTH)?rising:falling;
            int overlap=2*SCALE;
            g.setClip(right?CX-overlap:0,0,right?im.getWidth()-CX+overlap:CX+overlap,im.getHeight());
            g.drawImage(p,0,0,null);
        }
        g.dispose();return im;
    }
}
