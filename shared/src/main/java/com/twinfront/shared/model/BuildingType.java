package com.twinfront.shared.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum BuildingType {
    KEEP("keep"),
    BARRACKS("barracks"),
    WALL("wall"),
    TOWER("tower"),
    STABLE("stable"),
    SIEGE_WORKSHOP("siegeWorkshop"),
    MOSQUE("mosque"),
    CHURCH("church"),
    BLACKSMITH("blacksmith"),
    MARKETPLACE("marketplace"),
    RESIDENTIAL_HOUSE("residentialHouse"),
    GATE("gate");

    private final String json;
    BuildingType(String json) { this.json = json; }
    @JsonValue public String json() { return json; }
    @JsonCreator public static BuildingType from(String s) {
        for (BuildingType t : values()) if (t.json.equalsIgnoreCase(s)) return t;
        throw new IllegalArgumentException("Unknown BuildingType: " + s);
    }
}
