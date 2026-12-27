package com.twinfront.frontend.rendering;

import com.twinfront.shared.model.ConfigLoader;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class Stage06AssetsTest {
    @Test void allFortyFramesAreTransparentAlignedAndDistinct()throws Exception{
        var cfg=ConfigLoader.loadGameConfigFromResource(OfficialMatchMetadata.BALANCE_RESOURCE);
        Set<String> hashes=new HashSet<>();
        int count=0;
        for(var faction:cfg.factions.entrySet())for(var type:faction.getValue().units){
            for(var suffix:List.of("_walk_0","_walk_1","_action_0","_action_1")){
                String path="/assets/units/"+faction.getKey().toLowerCase(Locale.ROOT)+"/"+type+suffix+".png";
                byte[] data;
                try(var in=getClass().getResourceAsStream(path)){
                    assertNotNull(in,path);data=in.readAllBytes();
                }
                var im=ImageIO.read(new ByteArrayInputStream(data));
                assertNotNull(im,path);assertEquals(512,im.getWidth(),path);assertEquals(512,im.getHeight(),path);
                assertTrue(im.getColorModel().hasAlpha(),path);
                int top=512,bottom=-1,left=512,right=-1;
                for(int y=0;y<512;y++)for(int x=0;x<512;x++)if(((im.getRGB(x,y)>>>24)&255)>150){
                    top=Math.min(top,y);bottom=Math.max(bottom,y);left=Math.min(left,x);right=Math.max(right,x);
                }
                assertTrue(bottom-top>150&&right-left>100,path+" visible object");
                assertTrue(bottom>=497&&bottom<=504,path+" anchor bottom="+bottom);
                assertTrue(top>0&&left>0&&right<511,path+" no clipped edge");
                assertEquals(0,(im.getRGB(0,0)>>>24)&255,path+" transparent background");
                assertTrue(hashes.add(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data))),path+" unique");
                count++;
            }
        }
        assertEquals(40,count);
        System.out.println("PASS 40/40 unique transparent animation frames, shared 512px canvas and bottom alignment");
    }
    public static void main(String[] args)throws Exception{new Stage06AssetsTest().allFortyFramesAreTransparentAlignedAndDistinct();}
}
