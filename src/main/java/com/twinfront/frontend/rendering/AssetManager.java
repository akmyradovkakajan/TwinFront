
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

    public Image getDirectionalImage(
            String path, int direction) {

        String directionalPath =
                path.replace(
                        ".png",
                        "_" + Math.floorMod(direction, 4)
                                * 90 + ".png"
                );

        Image image = getImage(directionalPath);

        return image != null
                ? image
                : getImage(path);
    }
}
