package com.twinfront.server.game;

import com.twinfront.shared.game.*;
import com.twinfront.shared.game.GameSnapshot.*;
import org.junit.jupiter.api.Test;
import static com.twinfront.server.game.Task56Support.*;
import static org.junit.jupiter.api.Assertions.*;

/** 第9项：权威 Tick、终局优先级和状态冻结。 */
class Task09TickOutcomeTest {
    @Test void keepPriorityAndMixedForfeit()throws Exception{GameLogicChecks.keepPriorityAndMixedForfeit();}
    @Test void simultaneousKeep()throws Exception{GameLogicChecks.simultaneousKeep();}
    @Test void mixedForfeitIndependentOfOrder()throws Exception{GameLogicChecks.mixedForfeitOrder();}
    @Test void timeBoundaryAndFreeze()throws Exception{
        var g=game();ticks(g,35999);assertNull(g.snapshot().outcome());assertEquals(35999,g.snapshot().tick());
        var end=g.advanceTick();assertEquals(36000,end.tick());assertEquals(EndReason.DRAW_TIME_LIMIT,end.snapshot().outcome().resultReason());
        var frozen=g.snapshot();assertNull(g.advanceTick().snapshot());assertEquals(frozen,g.snapshot());
        assertEquals(CommandResult.Code.MATCH_ENDED,g.execute(A,GameCommand.surrender()).code());
    }
    @Test void snapshotCadence()throws Exception{
        var g=game();int n=0;for(int i=1;i<=200;i++){var u=g.advanceTick();assertEquals(i,u.tick());if(u.snapshot()!=null)n++;}
        assertEquals(100,n);
    }
}
