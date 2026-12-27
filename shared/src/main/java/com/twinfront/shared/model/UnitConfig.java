package com.twinfront.shared.model;

import java.util.Map;

public class UnitConfig {
    public String faction;
    public int hp;
    public int attack;
    public int attackRange;
    public int attackCooldownMs;
    public int moveSpeed;
    public int trainingTimeSeconds;
    public String trainingBuilding;
    public int populationCost;
    public Map<String, Integer> cost;
    public boolean provisional;
    /** false for Sultan/Emperor: generated free at match start, never trained (SRS V1.4 FR-092). */
    public boolean trainable = true;
}
