package com.twinfront.frontend.assets;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.twinfront.shared.protocol.Frames;
import org.junit.jupiter.api.Test;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import javax.imageio.ImageIO;
import static org.junit.jupiter.api.Assertions.*;

class AssetManifestTest {
    static InputStream actual(String path){return AssetManifestTest.class.getClassLoader().getResourceAsStream(path);}
    static byte[] read(String path)throws IOException{try(var in=actual(path)){assertNotNull(in,path);return in.readAllBytes();}}
    static AssetManifest fixture(Map<String,byte[]> files){return new AssetManifest(p->files.containsKey(p)?new ByteArrayInputStream(files.get(p)):null);}
    static ObjectNode manifest()throws IOException{return (ObjectNode)Frames.JSON.readTree(read(AssetManifest.MANIFEST));}
    static String install(Map<String,byte[]> files,ObjectNode root)throws IOException{
        byte[] body=Frames.JSON.writeValueAsBytes(root);
        String v=(root.path("profile").asText().equals("OFFICIAL")?"LOK-ASSET-":"LOK-DEV-")+AssetManifest.sha256(body);
        files.put(AssetManifest.MANIFEST,body);files.put(AssetManifest.VERSION,v.getBytes(StandardCharsets.UTF_8));return v;
    }
    @Test void installedArtMatchesActualHashesAndReadablePng()throws Exception{
        AssetManifest a=new AssetManifest();String v=a.localVersion();long t=System.nanoTime();
        var r=a.verify(v,true);
        int p0=0,files=0;
        for(var row:manifest().path("entries"))if("PRESENT".equals(row.path("status").asText())){
            files++;
            if("P0".equals(row.path("priority").asText())&&"DIRECTIONAL".equals(row.path("role").asText()))p0++;
        }
        assertEquals(p0,r.p0Directions());assertEquals(files,r.files());
        System.out.printf("Actual inventory: %d/128 P0; %d PNG files decoded in %.2f seconds%n",r.p0Directions(),r.files(),(System.nanoTime()-t)/1e9);
    }
    @Test void legacyAndDifferentServerVersionRejected()throws Exception{
        var a=new AssetManifest();
        assertThrows(IOException.class,()->a.verify("TEST_ONLY",true));
        assertThrows(IOException.class,()->a.verify("LOK-DEV-"+"0".repeat(64),true));
    }
    @Test void developmentRequiresExplicitOptIn()throws Exception{
        var root=manifest().put("profile","DEVELOPMENT");var map=new HashMap<String,byte[]>();
        String v=install(map,root);
        assertTrue(assertThrows(IOException.class,()->fixture(map).verify(v,false)).getMessage().contains("disabled"));
    }
    @Test void alteredManifestRejectedBeforeFileDecode()throws Exception{
        String v=new AssetManifest().localVersion();
        AssetManifest a=new AssetManifest(p->{
            if(p.equals(AssetManifest.MANIFEST)){byte[] data=read(p);data[data.length-2]=(byte)' ';return new ByteArrayInputStream(data);}
            return actual(p);
        });
        assertThrows(IOException.class,()->a.verify(v,true));
    }
    @Test void missingOrModifiedDeclaredAssetRejected()throws Exception{
        String v=new AssetManifest().localVersion();String path="assets/units/ottoman/worker.png";
        var a=new AssetManifest(p->p.equals(path)?null:actual(p));
        assertTrue(assertThrows(IOException.class,()->a.verify(v,true)).getMessage().contains("missing"));
        var b=new AssetManifest(p->{
            if(p.equals(path)){byte[] bytes=read(p);bytes[bytes.length/2]^=1;return new ByteArrayInputStream(bytes);}
            return actual(p);
        });
        assertTrue(assertThrows(IOException.class,()->b.verify(v,true)).getMessage().contains("SHA-256"));
    }
    @Test void omittedRowsOrDuplicateRowsCannotReduceRequiredRoster()throws Exception{
        var root=manifest().put("profile","DEVELOPMENT");
        var files=new HashMap<String,byte[]>();
        var entries=root.withArray("entries");
        entries.remove(entries.size()-1);
        String v=install(files,root);
        assertTrue(assertThrows(IOException.class,()->fixture(files).verify(v,true)).getMessage().contains("roster"));
        entries.add(entries.get(0).deepCopy());
        String v2=install(files,root);
        assertTrue(assertThrows(IOException.class,()->fixture(files).verify(v2,true)).getMessage().contains("duplicate"));
    }
    static byte[] png(int w,int h,int color)throws IOException{
        var im=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
        im.setRGB(w/2,h/2,0xff000000|color);
        var out=new ByteArrayOutputStream();ImageIO.write(im,"PNG",out);im.flush();return out.toByteArray();
    }
    record Complete(Map<String,byte[]> files,ObjectNode manifest){}
    // Synthetic test-only images, never used in the game, simulate final art for strict-mode tests.
    static Complete complete()throws Exception{
        var root=manifest().put("profile","OFFICIAL");var files=new HashMap<String,byte[]>();
        int i=1;
        for(JsonNode x:root.path("entries")){
            ObjectNode r=(ObjectNode)x;String path=r.path("path").asText();
            boolean required="P0".equals(r.path("priority").asText());
            if(!required){r.put("status","MISSING").put("width",0).put("height",0).put("sha256","");continue;}
            boolean unitDirection="units".equals(r.path("category").asText())&&"DIRECTIONAL".equals(r.path("role").asText());
            int size=unitDirection?512:8;
            byte[] data=png(size,size,i++);
            files.put("assets/"+path,data);
            r.put("status","PRESENT").put("width",size).put("height",size).put("sha256",AssetManifest.sha256(data))
                    .put("rightsReviewed",true).put("directionReviewed",true)
                    .put("author","Synthetic unit test").put("source","Generated test fixture").put("license","TEST_FIXTURE_ONLY");
        }
        return new Complete(files,root);
    }
    @Test void strictModeAcceptsCompleteSyntheticRoster()throws Exception{
        var f=complete();String v=install(f.files,f.manifest);
        var a=fixture(f.files);var r=a.verify(v,false);
        assertFalse(r.development());assertEquals(128,r.p0Directions());
    }
    @Test void strictModeRejectsMissingDirectionAndUnreviewedRights()throws Exception{
        var f=complete();ObjectNode r=(ObjectNode)f.manifest.path("entries").get(0);
        r.put("rightsReviewed",false);String v=install(f.files,f.manifest);
        assertTrue(assertThrows(IOException.class,()->fixture(f.files).verify(v,false)).getMessage().contains("Rights"));
        r.put("rightsReviewed",true);
        ObjectNode dir=null;
        for(var e:f.manifest.path("entries"))if(e.path("path").asText().equals("buildings/ottoman/keep_90.png"))dir=(ObjectNode)e;
        assertNotNull(dir);dir.put("status","MISSING").put("width",0).put("height",0).put("sha256","");
        f.files.remove("assets/buildings/ottoman/keep_90.png");
        String v2=install(f.files,f.manifest);
        assertTrue(assertThrows(IOException.class,()->fixture(f.files).verify(v2,false)).getMessage().contains("Required P0"));
    }
    @Test void strictModeRejectsIdenticalPixelsAndInvalidPngEvenWhenHashMatches()throws Exception{
        var f=complete();
        String a="buildings/ottoman/keep_0.png",b="buildings/ottoman/keep_90.png";
        ObjectNode r=null;
        for(var row:f.manifest.path("entries"))if(b.equals(row.path("path").asText()))r=(ObjectNode)row;
        assertNotNull(r);
        byte[] same=f.files.get("assets/"+a);
        f.files.put("assets/"+b,same);r.put("sha256",AssetManifest.sha256(same));
        String v=install(f.files,f.manifest);
        assertTrue(assertThrows(IOException.class,()->fixture(f.files).verify(v,false)).getMessage().contains("Duplicate directional"));
        byte[] bad={1,2,3};f.files.put("assets/"+b,bad);r.put("sha256",AssetManifest.sha256(bad));
        String v2=install(f.files,f.manifest);
        assertTrue(assertThrows(IOException.class,()->fixture(f.files).verify(v2,false)).getMessage().contains("Invalid PNG"));
    }
    @Test void crlfNormalizationPreservesVersion()throws Exception{
        var f=complete();String v=install(f.files,f.manifest);
        byte[] lf=(Frames.JSON.writerWithDefaultPrettyPrinter().writeValueAsString(f.manifest)+"\n").getBytes(StandardCharsets.UTF_8);
        v="LOK-ASSET-"+AssetManifest.sha256(lf);
        f.files.put(AssetManifest.VERSION,v.getBytes(StandardCharsets.UTF_8));
        f.files.put(AssetManifest.MANIFEST,new String(lf,StandardCharsets.UTF_8).replace("\n","\r\n").getBytes(StandardCharsets.UTF_8));
        assertEquals(v,fixture(f.files).verify(v,false).version());
    }
}
