package com.twinfront.shared.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum FactionType {
    OTTOMAN("OTTOMAN"),
    BYZANTINE("BYZANTINE");

    private final String json;
    FactionType(String json) { this.json = json; }
    @JsonValue public String json() { return json; }
    @JsonCreator public static FactionType from(String s) {
        for (FactionType t : values()) if (t.json.equalsIgnoreCase(s)) return t;
        throw new IllegalArgumentException("Unknown FactionType: " + s);
    }
}
