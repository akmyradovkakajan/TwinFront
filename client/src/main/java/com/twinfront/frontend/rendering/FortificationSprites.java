package com.twinfront.frontend.rendering;

import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;
import javafx.scene.image.PixelFormat;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/** Small lazy cache; JavaFX never uses clip rules to represent an open gate. */
final class FortificationSprites {
    private final AssetManager assets;
    private record Key(String faction,String type,int angle,boolean open){}
    private record VisualKey(Key base,int screenMask){}
    private final Map<Key,BufferedImage> normalized=new HashMap<>();
    private final Map<VisualKey,Image> images=new HashMap<>();
    FortificationSprites(AssetManager assets){this.assets=assets;}
    private BufferedImage normalized(Key k){
        return normalized.computeIfAbsent(k,key->{
            String path="buildings/"+key.faction()+"/"+key.type()+".png";
            Image image=assets.getExactAngleImage(path,key.angle());
            if(image==null||image.getPixelReader()==null)return null;
            int w=(int)image.getWidth(),h=(int)image.getHeight();
            int[] pixels=new int[w*h];
            image.getPixelReader().getPixels(0,0,w,h,PixelFormat.getIntArgbInstance(),pixels,0,w);
            BufferedImage original=new BufferedImage(w,h,BufferedImage.TYPE_INT_ARGB);
            original.setRGB(0,0,w,h,pixels,0,w);
            return FortificationArt.normalize(original,key.faction(),key.type(),key.angle(),key.open());
        });
    }
    Image image(PreviewMap.MapObject object,int angle,int screenMask){
        Key key=new Key(object.faction(),object.type(),angle,object.gateOpen());
        return images.computeIfAbsent(new VisualKey(key,screenMask),v->{
            BufferedImage im=normalized(key);
            if(im==null)return null;
            if("wall".equals(key.type())&&screenMask!=FortificationArt.straight(angle)){
                int alternate=(angle+90)%360;
                BufferedImage other=normalized(new Key(key.faction(),key.type(),alternate,false));
                if(other!=null)im=angle%180==0?FortificationArt.join(im,other,screenMask):FortificationArt.join(other,im,screenMask);
            }
            int w=im.getWidth(),h=im.getHeight();
            var result=new WritableImage(w,h);
            result.getPixelWriter().setPixels(0,0,w,h,PixelFormat.getIntArgbInstance(),im.getRGB(0,0,w,h,null,0,w),0,w);
            return result;
        });
    }
}
