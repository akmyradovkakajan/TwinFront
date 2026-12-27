package com.twinfront.shared.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum ResourceType {
    WOOD("wood"),
    STONE("stone"),
    FOOD("food"),
    GOLD("gold"),
    IRON("iron");

    private final String json;
    ResourceType(String json) { this.json = json; }
    @JsonValue public String json() { return json; }
    @JsonCreator public static ResourceType from(String s) {
        for (ResourceType t : values()) if (t.json.equalsIgnoreCase(s)) return t;
        throw new IllegalArgumentException("Unknown ResourceType: " + s);
    }
}
