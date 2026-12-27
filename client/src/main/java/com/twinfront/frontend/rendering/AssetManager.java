
package com.twinfront.frontend.rendering;

import javafx.scene.image.Image;

import java.io.InputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public final class AssetManager {

    private final Map<String, Optional<Image>> cache =
            new HashMap<>();

    public Image getImage(String path) {

        return cache.computeIfAbsent(
                path,
                this::loadImage
        ).orElse(null);
    }

    private Optional<Image> loadImage(String path) {

        try (InputStream input =
                     AssetManager.class.getResourceAsStream(
                             "/assets/" + path
                     )) {

            if (input == null) {
                return Optional.empty();
            }

            Image image = new Image(input);

            if (image.isError()) {
                return Optional.empty();
            }

            return Optional.of(image);

        } catch (IOException | RuntimeException e) {

            System.err.println(
                    "Asset loading failed: " + path
            );

            return Optional.empty();
        }
    }

    /** Preload the ten small atlases once before gameplay; all frames use one cached image per unit. */
    public void preloadAnimationAtlases() {
        for(String faction:java.util.List.of("ottoman","byzantine")){
            var types="ottoman".equals(faction)
                    ?java.util.List.of("worker","swordsman","horseArcher","artillery","sultan")
                    :java.util.List.of("worker","swordsman","archer","artillery","emperor");
            for(String type:types)getImage("units/"+faction+"/"+type+"_anim.png");
        }
    }

    public record AnimationFrame(Image image,int x,int y,int size,int reference,int padding,boolean directional){}
    /** A true directional atlas wins. Stage06 single-image artwork remains a safe fallback. */
    public AnimationFrame animationFrame(String path,int direction,AnimationDirector.Visual visual){
        if(visual==null||visual.clip()==AnimationDirector.Clip.IDLE)return null;
        String stem=path.substring(0,path.length()-4);
        String atlasPath=stem+"_anim.png";
        var exact=getExactDirectionalImage(atlasPath,direction);
        var atlas=exact!=null?exact:getImage(atlasPath);
        if(atlas!=null&&atlas.getWidth()==AnimationAtlas.SIZE&&atlas.getHeight()==AnimationAtlas.SIZE){
            int index=AnimationAtlas.index(visual.clip(),visual.frame());
            return new AnimationFrame(atlas,AnimationAtlas.x(index),AnimationAtlas.y(index),
                    AnimationAtlas.CELL,AnimationAtlas.REFERENCE,AnimationAtlas.BASELINE_PADDING,exact!=null);
        }
        int oldFrame=visual.clip()==AnimationDirector.Clip.WALK?visual.frame()/4:visual.frame()<4?0:1;
        String old=stem+(visual.clip()==AnimationDirector.Clip.WALK?"_walk_":"_action_")+oldFrame+".png";
        exact=getExactDirectionalImage(old,direction);
        var image=exact!=null?exact:getImage(old);
        if(image==null||image.getWidth()!=512||image.getHeight()!=512)return null;
        return new AnimationFrame(image,0,0,512,400,8,exact!=null);
    }

    /** True only when the actual requested angle is available; neutral art is not a four-view set. */
    public Image getExactDirectionalImage(String path, int direction) {
        int angle = Math.floorMod(direction, 4) * 90;
        if (!path.endsWith(".png")) return null;
        String stem = path.substring(0, path.length() - 4);
        return getImage(stem + "_" + angle + ".png");
    }

    public Image getDirectionalImage(String path, int direction) {
        Image image = getExactDirectionalImage(path, direction);
        return image != null ? image : getImage(path);
    }
}
