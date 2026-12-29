package com.twinfront.frontend.rendering;

import java.util.Map;
import java.util.function.Predicate;

/** Headless verification; no JavaFX toolkit required. */
public final class PreviewMapChecks {
    private static void require(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
    private static long count(PreviewMap map, Predicate<PreviewMap.MapObject> predicate) {
        return map.getObjects().stream().filter(predicate).count();
    }
    public static void main(String[] args) {
        var map=PreviewMap.load();
        require(map.width()==160 && map.height()==160, "Map size");
        require(map.metadata().mapVersion().equals("2.2") && map.metadata().balanceVersion().equals("1.4"), "Version");
        System.out.println("PASS officialMetadataAndSize");
        require(map.getTerrain(76,76).equals("water") && !map.isWalkable(76,76), "Water");
        require(map.getTerrain(78,76).equals("bridge") && map.isWalkable(78,76), "Bridge overlay");
        require(map.getTerrain(60,60).equals("forest") && !map.isBuildable(60,60), "Forest");
        require(map.getTerrain(159,159).equals("grass"), "Map border");
        System.out.println("PASS terrainOverlay");
        require(count(map,o->o.category().equals("units"))==6, "Initial units");
        require(count(map,o->o.type().equals("worker"))==4, "Workers");
        require(count(map,o->o.type().equals("sultan") && o.slot()==1)==1, "Preview Sultan");
        require(count(map,o->o.type().equals("emperor") && o.slot()==2)==1, "Preview Emperor");
        System.out.println("PASS previewUnitsAndCommanders");
        require(count(map,o->o.type().equals("keep") && o.width()==3 && o.height()==3 && o.hp()==2000)==2, "Keeps");
        require(map.getObjects().stream().anyMatch(o->o.type().equals("keep") && o.slot()==2 && o.occupies(143,143)), "Slot 2");
        System.out.println("PASS keepFootprints");
        require(map.maxPopulation()==200 && map.maxMatchMinutes()==30, "Limits");
        require(map.startingResources().equals(Map.of("wood",300,"stone",200,"food",300,"gold",200,"iron",200)), "Resources");
        System.out.println("PASS initialHudValues");
        require(count(map,o->o.amount()>0)==120,"Resource nodes");
        System.out.println("PASS resourceNodes");
        System.out.println("RESULT 6/6 PASS");
    }
}
