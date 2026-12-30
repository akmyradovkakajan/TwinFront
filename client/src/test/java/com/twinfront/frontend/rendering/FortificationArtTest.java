package com.twinfront.frontend.rendering;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static com.twinfront.frontend.rendering.FortificationArt.*;

class FortificationArtTest {
    private static PreviewMap.MapObject object(String type,int x,int y,int rotation,int slot){
        return new PreviewMap.MapObject(type,x,y,slot,1,1,0,"buildings","ottoman",500,rotation,false);
    }
    private static BufferedImage image(String faction,String type,int angle)throws Exception{
        try(var in=FortificationArtTest.class.getResourceAsStream("/assets/buildings/"+faction+"/"+type+"_"+angle+".png")){
            assertNotNull(in);return ImageIO.read(in);
        }
    }
    @Test void allDirectionalArtAlignsToTheSameGridEnds(){
        for(String f:List.of("ottoman","byzantine"))for(String t:List.of("wall","gate"))for(int a:List.of(0,90,180,270)){
            var p=anchors(f,t,a);var m=matrix(f,t,a);
            for(int i=0;i<2;i++){
                double x=p[i*2],y=p[i*2+1],s=i==0?-1:1;
                assertEquals(s*16.8,m[0]*x+m[4],1e-8);
                assertEquals((a%180==0?-s:s)*8,m[2]*x+m[3]*y+m[5],1e-8);
            }
        }
    }
    @Test void cornersAndGatesOnlyJoinAtGridEdges(){
        var wall=object("wall",20,20,0,1);
        var north=object("wall",20,19,0,1);
        var east=object("wall",21,20,90,1);
        var grid=new HashMap<Long,PreviewMap.MapObject>();
        grid.put(cell(20,19),north);grid.put(cell(21,20),east);
        assertEquals(NORTH|EAST,connectedMask(wall,grid));
        assertEquals(EAST|SOUTH,screenMask(connectedMask(wall,grid),1));
        grid.put(cell(21,20),object("gate",21,20,0,1));
        assertEquals(NORTH|SOUTH,connectedMask(wall,grid));
        grid.put(cell(21,20),object("gate",21,20,90,1));
        assertEquals(NORTH|EAST,connectedMask(wall,grid));
        grid.put(cell(21,20),object("wall",21,20,90,2));
        assertEquals(NORTH|SOUTH,connectedMask(wall,grid));
    }
    @Test void realApprovedGateArtworkHasAVisibleTransparentDoorwayInAllViews()throws Exception{
        for(String f:List.of("ottoman","byzantine"))for(int a:List.of(0,90,180,270)){
            var original=image(f,"gate",a);
            var open=openDoor(original,f,a);
            var polygon=FortificationVisual.aperture(f,a);
            double x=0,y=0;
            for(int i=0;i<polygon.length;i+=2){x+=polygon[i];y+=polygon[i+1];}
            int px=(int)(x/(polygon.length/2)*open.getWidth()),py=(int)(y/(polygon.length/2)*open.getHeight());
            assertTrue((original.getRGB(px,py)>>>24)>200,f+" "+a+" original doorway");
            assertEquals(0,open.getRGB(px,py)>>>24,f+" "+a+" opened doorway");
            var closedNormalized=normalize(original,f,"gate",a,false);
            var openNormalized=normalize(original,f,"gate",a,true);
            int removed=0,preserved=0;
            for(int ix=0;ix<openNormalized.getWidth();ix++)for(int iy=0;iy<openNormalized.getHeight();iy++){
                int alpha=closedNormalized.getRGB(ix,iy)>>>24,oa=openNormalized.getRGB(ix,iy)>>>24;
                if(alpha>220&&oa<20)removed++;if(alpha>220&&alpha==oa)preserved++;
            }
            assertTrue(removed>800&&preserved>removed*2,f+" "+a+" aperture and tower preservation");
        }
    }
    @Test void straightAndCornerTexturesRemainVisibleAtTheirEdges()throws Exception{
        for(String f:List.of("ottoman","byzantine")){
            var a=normalize(image(f,"wall",0),f,"wall",0,false);
            var b=normalize(image(f,"wall",90),f,"wall",90,false);
            var corner=join(a,b,NORTH|WEST);
            assertEquals(WIDTH*SCALE,corner.getWidth());
            assertTrue(nontransparent(corner,0,corner.getWidth()/2)>1000);
            assertTrue(nontransparent(corner,corner.getWidth()/2,corner.getWidth())>1000);
        }
    }
    private static int nontransparent(BufferedImage im,int l,int r){
        int n=0;for(int x=l;x<r;x++)for(int y=0;y<im.getHeight();y++)if((im.getRGB(x,y)>>>24)>200)n++;return n;
    }
}
