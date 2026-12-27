package com.twinfront.frontend.rendering;

import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Verify actual packaged images, without launching the JavaFX toolkit. */
class Stage04AssetsTest {
    private static BufferedImage load(String name)throws IOException{
        try(var in=Stage04AssetsTest.class.getResourceAsStream("/assets/"+name+".png")){
            assertNotNull(in,name+" must exist");
            var image=ImageIO.read(in);
            assertNotNull(image,name+" must decode as PNG");
            return image;
        }
    }
    @Test void terrainTexturesDecodeAndRepeatAcrossEdges()throws IOException{
        for(String t:List.of("grass","forest","rock","water","bridge","farm","soil")){
            var i=load("terrain/"+t);
            assertEquals(768,i.getWidth());assertEquals(768,i.getHeight());
            for(int n=0;n<768;n++){
                assertEquals(i.getRGB(0,n),i.getRGB(767,n),t+" left/right repeat");
                assertEquals(i.getRGB(n,0),i.getRGB(n,767),t+" top/bottom repeat");
            }
        }
    }
    @Test void spriteCutoutsHaveTransparencyAndVisibleContent()throws IOException{
        for(String s:List.of("resources/wood","resources/tree","resources/boulder","resources/stone",
                "resources/gold","resources/iron","resources/food",
                "buildings/ottoman/keep","buildings/byzantine/keep",
                "units/ottoman/worker","units/ottoman/sultan","units/byzantine/worker","units/byzantine/emperor")){
            var i=load(s);
            assertTrue(i.getColorModel().hasAlpha(),s+" alpha channel");
            assertTrue(i.getWidth()>100&&i.getHeight()>100,s+" resolution");
            boolean transparent=false,visible=false;
            for(int x=0;x<i.getWidth();x+=3)for(int y=0;y<i.getHeight();y+=3){
                int alpha=(i.getRGB(x,y)>>>24)&255;
                transparent|=alpha<10;visible|=alpha>230;
            }
            assertTrue(transparent&&visible,s+" transparent cutout with visible object");
        }
    }
    public static void main(String[] args)throws IOException{
        var t=new Stage04AssetsTest();t.terrainTexturesDecodeAndRepeatAcrossEdges();
        t.spriteCutoutsHaveTransparencyAndVisibleContent();
        System.out.println("2/2 asset tests PASS: 7 terrain textures + 13 sprite files");
    }
}
