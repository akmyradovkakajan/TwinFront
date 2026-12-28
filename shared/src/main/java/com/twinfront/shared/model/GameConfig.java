package com.twinfront.shared.model;

import java.util.List;
import java.util.Map;

public class GameConfig {
    public String gameName;
    public String version;
    public boolean provisional;
    public int tickRate;
    public int tickMs;
    public int maxMatchTicks;
    public int maxMatchMinutes;
    public int snapshotHz;
    public int snapshotEveryTicks;
    public int reconnectWindowSeconds;
    public int roomIdLength;
    public boolean roomIdNumeric;
    public boolean sameFactionAllowed;
    public boolean commanderInitial;
    public boolean commanderTrainable;
    public boolean commanderGarrison;
    public int commanderAutoExitRange;
    public boolean keepTrainsOnlyWorker;
    public int maxPopulation;
    public int maxTrainingQueue;
    public int commanderMaxAliveOrQueued;
    public int workerGatherIntervalSeconds;
    public int workerGatherAmount;
    public Map<String, Integer> startingResources;
    public Map<String, FactionConfig> factions;
    public Map<String, UnitConfig> units;
    public Map<String, BuildingConfig> buildings;
    public VictoryConfig victory;

    public static class FactionConfig {
        public String displayName;
        public String commander;
        public List<String> units;
    }

    public static class VictoryConfig {
        public List<String> conditions;
        public boolean commanderDeathLoses;
        public boolean drawOnSameTickDoubleEnd;
        public int maxMatchMinutes;
    }
}
