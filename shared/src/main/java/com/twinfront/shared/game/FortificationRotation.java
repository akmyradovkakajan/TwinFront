package com.twinfront.shared.game;

import com.twinfront.shared.model.BuildingType;

/** World-space construction orientation, independent of client camera. */
public final class FortificationRotation {
    private FortificationRotation() {}
    public static boolean rotatable(BuildingType type) {
        return type == BuildingType.WALL || type == BuildingType.GATE;
    }
    public static boolean valid(BuildingType type, int degrees) {
        return degrees == 0 || (rotatable(type) && (degrees == 90 || degrees == 180 || degrees == 270));
    }
}
