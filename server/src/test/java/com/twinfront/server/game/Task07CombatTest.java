package com.twinfront.server.game;

import org.junit.jupiter.api.Test;

/** 第7项：复用既有独立检查，保持战斗距离、伤害、冷却和防御规则一致。 */
class Task07CombatTest {
    @Test void attackDamageCooldownAndKeep()throws Exception{GameLogicChecks.combat();}
    @Test void towerTargetAndDeath()throws Exception{GameLogicChecks.towerAndDeath();}
    @Test void rangeAndArtillery()throws Exception{GameLogicChecks.rangeAndArtillery();}
    @Test void queueReleaseAndCommander()throws Exception{GameLogicChecks.destroyedQueueAndCommander();}
    @Test void sameFactionPermission()throws Exception{GameLogicChecks.sameFaction();}
}
