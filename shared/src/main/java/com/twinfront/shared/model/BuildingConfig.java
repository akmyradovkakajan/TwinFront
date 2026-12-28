package com.twinfront.shared.model;

import java.util.List;
import java.util.Map;

public class BuildingConfig {
    public int hp;
    public int footprintW;
    public int footprintH;
    public int maxPerPlayer;
    public int buildTimeSeconds;
    public List<String> trains;
    public int attack;
    public int attackRange;
    public int attackCooldownMs;
    public Map<String, Integer> cost;
    public String faction;
    public String priority;
    public boolean provisional;
}
