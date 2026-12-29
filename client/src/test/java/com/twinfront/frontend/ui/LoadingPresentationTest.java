package com.twinfront.frontend.ui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LoadingPresentationTest {
    @Test void startsOnlyWhenActualLoadingUpdateArrives(){
        var loading=new LoadingPresentation();
        assertFalse(loading.visible());
        loading.roomUpdate(false);
        assertFalse(loading.visible());
        loading.roomUpdate(true);
        assertTrue(loading.visible());
        assertEquals(LoadingPresentation.Phase.VERIFYING,loading.phase());
    }
    @Test void acceptedLocalValidationWaitsForServer(){
        var loading=new LoadingPresentation();
        loading.roomUpdate(true);loading.validation(true);
        assertEquals(LoadingPresentation.Phase.WAITING_FOR_PLAYERS,loading.phase());
        loading.roomUpdate(true);
        assertTrue(loading.visible());
        assertEquals(LoadingPresentation.Phase.WAITING_FOR_PLAYERS,loading.phase());
    }
    @Test void fastValidationMayPrecedeRoomUpdate(){
        var loading=new LoadingPresentation();
        loading.validation(true);loading.roomUpdate(true);
        assertEquals(LoadingPresentation.Phase.WAITING_FOR_PLAYERS,loading.phase());
    }
    @Test void rejectionIsShownUntilServerRollback(){
        var loading=new LoadingPresentation();
        loading.roomUpdate(true);loading.validation(false);
        assertTrue(loading.visible());
        assertEquals(LoadingPresentation.Phase.REJECTED,loading.phase());
        loading.roomUpdate(false);
        assertFalse(loading.visible());
    }
    @Test void cancellationAndNextAttemptResetProgress(){
        var loading=new LoadingPresentation();
        loading.roomUpdate(true);loading.validation(true);loading.cancelled();
        assertFalse(loading.visible());
        loading.roomUpdate(true);
        assertEquals(LoadingPresentation.Phase.VERIFYING,loading.phase());
    }
}
