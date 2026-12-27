
package com.twinfront.frontend.rendering;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.InputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class PreviewMap {

    public record MapObject(
            String type,
            int x,
            int y,
            int slot,
            int width,
            int height,
            int amount
    ) {}

    private final String[][] terrain;
    private final List<MapObject> objects;

    private PreviewMap(
            String[][] terrain,
            List<MapObject> objects) {

        this.terrain = terrain;
        this.objects = List.copyOf(objects);
    }

    public static PreviewMap load() {

        try {

            JsonNode map = readJson(
                    "/frontend-preview/default.json"
            );

            JsonNode config = readJson(
                    "/frontend-preview/game-config.json"
            );

            int width = map.get("width").asInt();
            int height = map.get("height").asInt();

            if (width != IsometricProjection.MAP_SIZE
                    || height != IsometricProjection.MAP_SIZE) {

                throw new IllegalArgumentException(
                        "Invalid preview map size"
                );
            }

            String[][] terrain = new String[width][height];

            for (String[] column : terrain) {
                Arrays.fill(column, "grass");
            }

            for (JsonNode area : map.get("terrain")) {

                String type = area.get("type").asText();

                int x = area.get("x").asInt();
                int y = area.get("y").asInt();
                int w = area.get("w").asInt();
                int h = area.get("h").asInt();

                if (x < 0 || y < 0 || w <= 0 || h <= 0
                        || x + w > width || y + h > height) {

                    throw new IllegalArgumentException(
                            "Invalid terrain area: " + type
                    );
                }

                for (int gx = x; gx < x + w; gx++) {

                    for (int gy = y; gy < y + h; gy++) {

                        terrain[gx][gy] = type;
                    }
                }
            }

            List<MapObject> objects = new ArrayList<>();

            // Visual decorations for terrain.

            for (int x = 0; x < width; x++) {

                for (int y = 0; y < height; y++) {

                    if ("forest".equals(terrain[x][y])) {

                        objects.add(new MapObject(
                                "tree", x, y, 0, 1, 1, 0
                        ));

                    } else if ("rock".equals(terrain[x][y])) {

                        objects.add(new MapObject(
                                "boulder", x, y, 0, 1, 1, 0
                        ));
                    }
                }
            }

            // Resource nodes.

            for (JsonNode node : map.get("resources")) {

                objects.add(new MapObject(
                        node.get("type").asText(),
                        node.get("x").asInt(),
                        node.get("y").asInt(),
                        0,
                        1,
                        1,
                        node.get("amount").asInt()
                ));
            }

            // Initial buildings.

            for (JsonNode building : map.get("initialBuildings")) {

                String type = building.get("type").asText();

                JsonNode definition =
                        config.get("buildings").get(type);

                objects.add(new MapObject(
                        type,
                        building.get("x").asInt(),
                        building.get("y").asInt(),
                        building.get("ownerSlot").asInt(),
                        definition.get("footprintW").asInt(),
                        definition.get("footprintH").asInt(),
                        0
                ));
            }

            // Initial units.

            for (JsonNode unit : map.get("initialUnits")) {

                objects.add(new MapObject(
                        unit.get("type").asText(),
                        unit.get("x").asInt(),
                        unit.get("y").asInt(),
                        unit.get("ownerSlot").asInt(),
                        1,
                        1,
                        0
                ));
            }

            return new PreviewMap(terrain, objects);

        } catch (IOException e) {

            throw new IllegalStateException(
                    "Unable to load preview map", e
            );
        }
    }

    private static JsonNode readJson(String path)
            throws IOException {

        try (InputStream input =
                     PreviewMap.class.getResourceAsStream(path)) {

            if (input == null) {

                throw new IOException(
                        "Resource not found: " + path
                );
            }

            return new ObjectMapper().readTree(input);
        }
    }

    public String getTerrain(int x, int y) {
        return terrain[x][y];
    }

    public List<MapObject> getObjects() {
        return objects;
    }
}
