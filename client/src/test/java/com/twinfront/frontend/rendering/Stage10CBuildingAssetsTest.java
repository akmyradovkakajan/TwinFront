package com.twinfront.frontend.rendering;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.util.*;
import java.security.MessageDigest;
import static org.junit.jupiter.api.Assertions.*;
class Stage10CBuildingAssetsTest {
    private static byte[] read(String path)throws Exception {
        try(var in=Stage10CBuildingAssetsTest.class.getResourceAsStream("/assets/"+path)) {
            assertNotNull(in,path);return in.readAllBytes();
        }
    }
    private static BufferedImage pixels(byte[] data)throws Exception {
        var im=ImageIO.read(new java.io.ByteArrayInputStream(data));
        assertNotNull(im);assertTrue(im.getColorModel().hasAlpha());return im;
    }
    private static String hash(byte[] data)throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }
    @Test void all22BuildingsHaveIndependentFourViewSpritesPreservingOriginalZeroView()throws Exception {
        int count=0;
        for(String faction:List.of("ottoman","byzantine")) {
            for(String kind:List.of("keep","barracks","wall","tower","stable","siegeWorkshop","gate","blacksmith","marketplace","residentialHouse",faction.equals("ottoman")?"mosque":"church")) {
                String stem="buildings/"+faction+"/"+kind;
                byte[] neutral=read(stem+".png");
                assertArrayEquals(neutral,read(stem+"_0.png"),stem);
                var base=pixels(neutral);
                var hashes=new HashSet<String>();var pixelHashes=new HashSet<Integer>();
                for(int angle:List.of(0,90,180,270)) {
                    var bytes=read(stem+"_"+angle+".png");
                    assertTrue(hashes.add(hash(bytes)),stem+" repeated bytes");
                    var im=pixels(bytes);int[] p=im.getRGB(0,0,im.getWidth(),im.getHeight(),null,0,im.getWidth());
                    assertTrue(pixelHashes.add(Arrays.hashCode(p)),stem+" repeated pixels");
                    assertTrue(Math.abs(base.getWidth()/(double)base.getHeight()-im.getWidth()/(double)im.getHeight())<0.005,stem+" scale");
                    long visible=Arrays.stream(p).filter(v->(v>>>24)>16).count();
                    assertTrue(visible>1000 && visible<p.length,stem);
                    im.flush();count++;
                }
                base.flush();
            }
        }
        assertEquals(88,count);
    }
    @Test void commonResourceArtIsTransparentAndDistinct()throws Exception {
        Set<String> hashes=new HashSet<>();
        for(String type:List.of("wood","food","stone","iron","gold","tree","boulder")) {
            var data=read("resources/"+type+".png");
            assertTrue(hashes.add(hash(data)));var im=pixels(data);
            int[] p=im.getRGB(0,0,im.getWidth(),im.getHeight(),null,0,im.getWidth());
            long visible=Arrays.stream(p).filter(v->(v>>>24)>16).count();
            assertTrue(visible>1000 && visible<p.length,type);im.flush();
        }
    }
    @Test void staticDecorDensityBoundedAndResourceNodesNotLost() {
        PreviewMap map=PreviewMap.load();
        long decor=map.getObjects().stream().filter(o->o.slot()==0&&o.amount()==0).count();
        assertTrue(decor>400 && decor<750,"Decor density: "+decor);
        assertEquals(120,map.getObjects().stream().filter(o->o.amount()>0).count());
    }
}
