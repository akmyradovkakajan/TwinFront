package com.twinfront.frontend.rendering;

import com.twinfront.shared.model.ConfigLoader;
import com.twinfront.shared.protocol.OfficialMatchMetadata;
import org.junit.jupiter.api.Test;
import javax.imageio.ImageIO;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** No JavaFX window required. Tests actual classpath art for every faction/type in the SRS configuration. */
class Stage05AssetsTest {
    private static Set<String> expectedPaths()throws IOException {
        var config=ConfigLoader.loadGameConfigFromResource(OfficialMatchMetadata.BALANCE_RESOURCE);
        var expected=new TreeSet<String>();
        config.factions.forEach((faction,f)->{
            String folder=faction.toLowerCase(Locale.ROOT);
            for(var type:f.units)expected.add("units/"+folder+"/"+type);
            config.buildings.forEach((type,b)->{
                if(b.faction==null||"BOTH".equalsIgnoreCase(b.faction)||faction.equalsIgnoreCase(b.faction))
                    expected.add("buildings/"+folder+"/"+type);
            });
        });
        return expected;
    }

    @Test void everyConfiguredFactionUnitAndBuildingHasDistinctTransparentArt()throws Exception{
        var expected=expectedPaths();
        assertEquals(10,expected.stream().filter(p->p.startsWith("units/")).count());
        assertEquals(22,expected.stream().filter(p->p.startsWith("buildings/")).count());
        var hashes=new HashSet<String>();
        for(var path:expected){
            byte[] bytes;
            try(var stream=getClass().getResourceAsStream("/assets/"+path+".png")){
                assertNotNull(stream,path+" missing");
                bytes=stream.readAllBytes();
            }
            var image=ImageIO.read(new java.io.ByteArrayInputStream(bytes));
            assertNotNull(image,path+" invalid PNG");
            assertTrue(image.getColorModel().hasAlpha(),path+" alpha required");
            assertTrue(image.getWidth()>=100&&image.getHeight()>=100,path+" resolution");
            boolean clear=false,solid=false;
            for(int y=0;y<image.getHeight();y+=2)for(int x=0;x<image.getWidth();x+=2){
                int a=(image.getRGB(x,y)>>>24)&255;
                clear|=a<10;solid|=a>230;
            }
            assertTrue(clear&&solid,path+" transparent cutout / visible object");
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
            assertTrue(hashes.add(hash),path+" duplicated PNG");
        }
        System.out.println("PASS "+expected.size()+"/"+expected.size()+" faction-specific unit/building neutral PNGs");
    }
    @Test void neutralMirrorFollowsScreenDirectionButNotDirectionalAsset(){
        assertFalse(SpriteDirection.mirrorNeutral(0));
        assertFalse(SpriteDirection.mirrorNeutral(1));
        assertTrue(SpriteDirection.mirrorNeutral(2));
        assertTrue(SpriteDirection.mirrorNeutral(3));
        assertTrue(SpriteDirection.mirrorNeutral(-1));
        System.out.println("PASS left/right neutral fallback; actual angle lookup remains separate");
    }
    public static void main(String[] args)throws Exception {
        var t=new Stage05AssetsTest();
        t.everyConfiguredFactionUnitAndBuildingHasDistinctTransparentArt();
        t.neutralMirrorFollowsScreenDirectionButNotDirectionalAsset();
        System.out.println("2/2 Stage05 tests PASS");
    }
}
