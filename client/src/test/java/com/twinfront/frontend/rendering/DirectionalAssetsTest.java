package com.twinfront.frontend.rendering;

import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import com.twinfront.shared.protocol.Frames;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class DirectionalAssetsTest {
    @Test void allTenUnitsHaveFourCompleteIndependentViews() throws Exception {
        Map<String,List<String>> roster=Map.of(
                "ottoman",List.of("worker","swordsman","horseArcher","artillery","sultan"),
                "byzantine",List.of("worker","swordsman","archer","artillery","emperor"));
        int files=0,frames=0;
        for(var pair:roster.entrySet())for(String type:pair.getValue()){
            Set<Integer> angles=new HashSet<>();
            String stem="/assets/units/"+pair.getKey()+"/"+type;
            for(int angle=0;angle<360;angle+=90){
                BufferedImage base=read(stem+"_"+angle+".png",512,512);
                angles.add(checkCell(base,0,0,512));
                var action=read(stem+"_anim_"+angle+".png",1024,1024);
                assertDistinct(action,0,8);
                assertDistinct(action,8,8);
                files+=2;frames+=17;
            }
            assertEquals(4,angles.size());
        }
        assertEquals(80,files);
        assertEquals(680,frames);
    }
    @Test void everyDeclaredNewDirectionHasValidIndependentPixelsAndCompleteAtlasWhenPresent() throws Exception {
        var seen=new HashMap<String,Set<Integer>>();
        var atlasKeys=new HashSet<String>();
        int bases=0,atlases=0;
        try(InputStream in=getClass().getResourceAsStream("/assets/asset-manifest.json")){
            assertNotNull(in);
            var entries=Frames.JSON.readTree(in).path("entries");
            for(var row:entries){
                if(!"units".equals(row.path("category").asText())||!"DIRECTIONAL".equals(row.path("role").asText())
                   ||!"PRESENT".equals(row.path("status").asText()))continue;
                int angle=Integer.parseInt(row.path("direction").asText());
                String key=row.path("factionId").asText()+"/"+row.path("type").asText();
                String path="/assets/"+row.path("path").asText();
                if("BASE".equals(row.path("state").asText())){
                    var image=read(path,512,512);
                    assertTrue(seen.computeIfAbsent(key,k->new HashSet<>()).add(checkCell(image,0,0,512)),path);
                    image.flush();
                    if(angle%90!=0)bases++;
                }else if(angle%90!=0){
                    var image=read(path,1024,1024);
                    assertDistinct(image,0,8);assertDistinct(image,8,8);image.flush();
                    atlasKeys.add(key+"/"+angle);atlases++;
                }
            }
            for(var row:entries)if("units".equals(row.path("category").asText())&&"DIRECTIONAL".equals(row.path("role").asText())&&"BASE".equals(row.path("state").asText())&&"PRESENT".equals(row.path("status").asText()))
                atlasKeys.remove(row.path("factionId").asText()+"/"+row.path("type").asText()+"/"+row.path("direction").asText());
            assertTrue(atlasKeys.isEmpty(),"An atlas requires its own matching base");
        }
        System.out.printf("New independent unit bases: %d/40; complete new atlases: %d/40%n",bases,atlases);
    }
    private BufferedImage read(String path,int width,int height) throws Exception {
        try(InputStream stream=getClass().getResourceAsStream(path)){
            if(stream==null)throw new AssertionError("Missing sprite: "+path);
            var img=ImageIO.read(stream);
            if(img==null)throw new AssertionError("Invalid sprite: "+path);
            assertEquals(width,img.getWidth());assertEquals(height,img.getHeight());
            assertTrue(img.getColorModel().hasAlpha());return img;
        }
    }
    private void assertDistinct(BufferedImage img,int start,int count){
        var hashes=new HashSet<Integer>();
        for(int i=start;i<start+count;i++)hashes.add(checkCell(img,i%4*256,i/4*256,256));
        assertEquals(count,hashes.size());
    }
    private int checkCell(BufferedImage img,int x,int y,int size){
        int[] pixels=img.getRGB(x,y,size,size,null,0,size);int visible=0;
        for(int row=0;row<size;row++)for(int col=0;col<size;col++){
            int alpha=pixels[row*size+col]>>>24;if(alpha>0)visible++;
            if(row==0||row==size-1||col==0||col==size-1)assertEquals(0,alpha);
        }
        assertTrue(visible>100);assertTrue(visible<size*size);
        return Arrays.hashCode(pixels);
    }
}
