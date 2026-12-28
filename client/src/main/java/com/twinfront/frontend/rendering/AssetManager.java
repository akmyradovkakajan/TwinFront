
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

    // Stage08C realistic directional sprites: high-resolution 512x512 idle and 256x256 animation cells with shared pivots.
    public static final int DIRECTIONAL_LIVE_PADDING=16;
    public static int livePadding(String path) {
        return DIRECTIONAL_LIVE_PADDING;
    }
    // Authored images use a common pivot, with type-specific reference dimensions
    // so that the extra crew and death-pose clearance does not shrink the units.
    private static int referenceFor(String path){
        return switch(path){
            case "units/ottoman/swordsman.png" -> 187;
            case "units/ottoman/sultan.png" -> 177;
            case "units/byzantine/swordsman.png" -> 162;
            case "units/byzantine/emperor.png" -> 167;
            default -> 200;
        };
    }
    /** Preload neutral and available true directional atlases before gameplay.
     * Missing art is cached too, avoiding repeated resource lookup on rotation. */
    public void preloadAnimationAtlases() {
        for(String faction:java.util.List.of("ottoman","byzantine")){
            var types="ottoman".equals(faction)
                    ?java.util.List.of("worker","swordsman","horseArcher","artillery","sultan")
                    :java.util.List.of("worker","swordsman","archer","artillery","emperor");
            for(String type:types){
                String stem="units/"+faction+"/"+type;
                boolean complete=true;
                for(int angle=0;angle<360;angle+=45){
                    // Load bases; keep the larger atlases lazy to bound startup memory.
                    complete &= getExactAngleImage(stem+".png",angle)!=null;
                    if(angle%90==0)complete &= getExactAngleImage(stem+"_anim.png",angle)!=null;

                }
                if(!complete){
                    getImage(stem+".png");
                    getImage(stem+"_anim.png");
                }
            }
        }
    }

    public record AnimationFrame(Image image,int x,int y,int size,int reference,int padding,boolean directional){}
    /** A true directional atlas wins. Stage06 single-image artwork remains a safe fallback. */
    public AnimationFrame animationFrame(String path,int direction,AnimationDirector.Visual visual){
        String stem=path.substring(0,path.length()-4);
        var directionalBase=getExactAngleImage(path,direction);
        boolean aligned=directionalBase!=null
                &&directionalBase.getWidth()==directionalBase.getHeight()
                &&(directionalBase.getWidth()==AnimationAtlas.CELL
                ||directionalBase.getWidth()==AnimationAtlas.CELL*2);
        // The aligned idle sprite and animated frames use the identical grid anchor/scale.
        if(visual==null||visual.clip()==AnimationDirector.Clip.IDLE){
            if(!aligned)return null;
            int size=(int)directionalBase.getWidth();
            int mul=size/AnimationAtlas.CELL;
            return new AnimationFrame(directionalBase,0,0,size,
                    referenceFor(path)*mul,livePadding(path)*mul,true);
        }
        String atlasPath=stem+"_anim.png";
        var exact=getExactAngleImage(atlasPath,direction);
        boolean hasDirectionalBase=directionalBase!=null;
        var atlas=exact!=null?exact:hasDirectionalBase?null:getImage(atlasPath);
        if(atlas!=null&&atlas.getWidth()==AnimationAtlas.SIZE&&atlas.getHeight()==AnimationAtlas.SIZE){
            int index=AnimationAtlas.index(visual.clip(),visual.frame());
            return new AnimationFrame(atlas,AnimationAtlas.x(index),AnimationAtlas.y(index),
                    AnimationAtlas.CELL,exact!=null&&aligned?referenceFor(path):AnimationAtlas.REFERENCE,
                    exact!=null&&aligned?livePadding(path):AnimationAtlas.BASELINE_PADDING,exact!=null);
        }
        int oldFrame=visual.clip()==AnimationDirector.Clip.WALK?visual.frame()/4:visual.frame()<4?0:1;
        String old=stem+(visual.clip()==AnimationDirector.Clip.WALK?"_walk_":"_action_")+oldFrame+".png";
        exact=getExactAngleImage(old,direction);
        var image=exact!=null?exact:hasDirectionalBase?null:getImage(old);
        if(image==null||image.getWidth()!=512||image.getHeight()!=512){
            if(aligned){
                int size=(int)directionalBase.getWidth(),mul=size/AnimationAtlas.CELL;
                return new AnimationFrame(directionalBase,0,0,size,referenceFor(path)*mul,livePadding(path)*mul,true);
            }
            return null;
        }
        return new AnimationFrame(image,0,0,512,400,8,exact!=null);
    }

    /** No new realistic death atlas yet: renderer uses the original sprite/fade.
     * Never display a stale low-poly directional death sheet. */
    public AnimationFrame deathFrame(String path,int direction,double progress){
        return null;
    }

    /** True only when the actual requested angle is available; neutral art is not a four-view set. */
    public Image getExactDirectionalImage(String path, int direction) {
        return getExactAngleImage(path,Math.floorMod(direction,4)*90);
    }

    public Image getExactAngleImage(String path,int angle){
        angle=Math.floorMod(angle,360);
        if(angle%45!=0)return null;
        if (!path.endsWith(".png")) return null;
        String stem = path.substring(0, path.length() - 4);
        return getImage(stem + "_" + angle + ".png");
    }

    /** Missing new angles use an existing authored view; the manifest still marks them absent. */
    public int resolveUnitAngle(String path,int requested){
        if(getExactAngleImage(path,requested)!=null)return requested;
        return SpriteDirection.nearestLegacyAngle(requested);
    }
    public Image getDirectionalImage(String path, int direction) {
        Image image = getExactDirectionalImage(path, direction);
        return image != null ? image : getImage(path);
    }
}
