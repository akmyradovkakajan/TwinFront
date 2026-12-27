package com.twinfront.frontend.rendering;

import com.twinfront.shared.model.ConfigLoader;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.security.MessageDigest;
import java.nio.ByteBuffer;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class Stage07AtlasTest {
    @Test void allUnitsHaveSixteenDistinctAlignedCells()throws Exception{
        var cfg=ConfigLoader.loadGameConfigFromResource(OfficialMatchMetadata.BALANCE_RESOURCE);
        int count=0, atlases=0;
        var allHashes=new HashSet<String>();
        for(var faction:cfg.factions.entrySet())for(var type:faction.getValue().units){
            String path="/assets/units/"+faction.getKey().toLowerCase(Locale.ROOT)+"/"+type+"_anim.png";
            java.awt.image.BufferedImage im;
            try(var in=getClass().getResourceAsStream(path)){
                assertNotNull(in,path);im=ImageIO.read(in);
            }
            assertNotNull(im,path);
            assertEquals(AnimationAtlas.SIZE,im.getWidth(),path);
            assertEquals(AnimationAtlas.SIZE,im.getHeight(),path);
            assertTrue(im.getColorModel().hasAlpha(),path);
            for(int i=0;i<16;i++){
                int sx=AnimationAtlas.x(i),sy=AnimationAtlas.y(i),n=AnimationAtlas.CELL;
                int left=n,right=-1,top=n,bottom=-1;
                var md=MessageDigest.getInstance("SHA-256");
                int[] pixels=im.getRGB(sx,sy,n,n,null,0,n);
                var bytes=ByteBuffer.allocate(pixels.length*4);
                for(int y=0;y<n;y++)for(int x=0;x<n;x++){
                    int argb=pixels[y*n+x];int alpha=(argb>>>24)&255;
                    // Ignore RGB of fully transparent pixels; real visible frames must differ.
                    bytes.putInt(alpha==0?0:argb);
                    if(alpha>150){
                        top=Math.min(top,y);bottom=Math.max(bottom,y);left=Math.min(left,x);right=Math.max(right,x);
                    }
                }
                String label=path+" cell "+i;
                assertTrue(bottom-top>=95&&right-left>=45,label+" visible silhouette "+left+","+right+","+top+","+bottom);
                assertTrue(left>0&&top>0&&right<n-1,label+" edge clipping");
                assertTrue(bottom>=246&&bottom<=252,label+" baseline "+bottom);
                assertEquals(0,(pixels[0]>>>24)&255,label+" transparent corner");
                assertTrue(allHashes.add(HexFormat.of().formatHex(md.digest(bytes.array()))),label+" identical visible pixels");
                count++;
            }
            atlases++;
        }
        assertEquals(10,atlases);assertEquals(160,count);
        System.out.println("PASS 10 atlases, 160 distinct aligned transparent frames");
    }
    public static void main(String[] args)throws Exception{new Stage07AtlasTest().allUnitsHaveSixteenDistinctAlignedCells();}
}
