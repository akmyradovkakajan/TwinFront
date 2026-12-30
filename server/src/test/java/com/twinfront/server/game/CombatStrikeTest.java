package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.model.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static com.twinfront.server.game.Task56Support.*;

class CombatStrikeTest {
    @Test void simultaneousLethalShotsArePublishedBeforeDeathsWithoutChangingHpRules()throws Exception{
        var m=map();m.initialCommanders.get(0).x=12;m.initialCommanders.get(0).y=8;
        m.initialCommanders.get(1).x=13;m.initialCommanders.get(1).y=8;
        var c=config();c.units.get("sultan").attack=400;c.units.get("emperor").attack=400;
        var g=game(c,m,FactionType.OTTOMAN,FactionType.BYZANTINE);
        var update=g.advanceTick();
        var batch=update.events().stream().filter(e->e.type()==GameEvent.Type.COMBAT_HITS).findFirst().orElseThrow();
        assertEquals(2,batch.hits().size());
        assertEquals(300,batch.hits().get(0).effectiveDamage());assertEquals(300,batch.hits().get(1).effectiveDamage());
        assertEquals(batch.hits().get(0).sourceId(),batch.hits().get(1).targetId());
        assertEquals(batch.hits().get(1).sourceId(),batch.hits().get(0).targetId());
        assertTrue(update.events().indexOf(batch)<java.util.stream.IntStream.range(0,update.events().size())
                .filter(i->update.events().get(i).type()==GameEvent.Type.UNIT_DIED).findFirst().orElseThrow());
        assertEquals(2,update.events().stream().filter(e->e.type()==GameEvent.Type.UNIT_DIED).count());
        assertTrue(g.snapshot().units().stream().noneMatch(u->u.type()==UnitType.SULTAN||u.type()==UnitType.EMPEROR));
    }
}
