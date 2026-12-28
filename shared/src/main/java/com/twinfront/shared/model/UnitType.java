package com.twinfront.shared.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum UnitType {
    WORKER("worker"),
    SWORDSMAN("swordsman"),
    HORSE_ARCHER("horseArcher"),
    ARCHER("archer"),
    ARTILLERY("artillery"),
    SULTAN("sultan"),
    EMPEROR("emperor");

    private final String json;
    UnitType(String json) { this.json = json; }
    @JsonValue public String json() { return json; }
    @JsonCreator public static UnitType from(String s) {
        for (UnitType t : values()) if (t.json.equalsIgnoreCase(s)) return t;
        throw new IllegalArgumentException("Unknown UnitType: " + s);
    }
}
