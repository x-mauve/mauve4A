package app.exteraless.orbit.ui;

import static org.junit.Assert.assertEquals;
import static app.exteraless.orbit.ui.OrbitPageState.BACKUP_OFF;
import static app.exteraless.orbit.ui.OrbitPageState.CHECKING;
import static app.exteraless.orbit.ui.OrbitPageState.CONFLICT;
import static app.exteraless.orbit.ui.OrbitPageState.EMPTY;
import static app.exteraless.orbit.ui.OrbitPageState.FIRST_LAUNCH;
import static app.exteraless.orbit.ui.OrbitPageState.NEWER_FORMAT;
import static app.exteraless.orbit.ui.OrbitPageState.NO_CONNECTION;
import static app.exteraless.orbit.ui.OrbitPageState.OUTDATED;
import static app.exteraless.orbit.ui.OrbitPageState.SAVED;
import static app.exteraless.orbit.ui.OrbitPageState.SAVED_ELSEWHERE;
import static app.exteraless.orbit.ui.OrbitPageState.select;

import org.junit.Test;

import app.exteraless.orbit.OrbitBackup.Status;

public class OrbitPageStateTest {

    @Test
    public void followsTheSpecTable() {
        assertEquals(OUTDATED, select(true, true, true, true, Status.OK, true, false));
        assertEquals(FIRST_LAUNCH, select(false, false, true, true, null, false, false));
        assertEquals(NO_CONNECTION, select(false, true, false, false, null, false, false));
        assertEquals(NO_CONNECTION, select(false, true, true, true, Status.FAILED, false, false));
        assertEquals(BACKUP_OFF, select(false, true, true, false, null, false, false));
        assertEquals(CHECKING, select(false, true, true, true, null, false, false));
        assertEquals(NEWER_FORMAT, select(false, true, true, true, Status.NEWER_FORMAT, false, false));
        assertEquals(CONFLICT, select(false, true, true, true, Status.OK, false, true));
        assertEquals(CONFLICT, select(false, true, true, true, Status.FOREIGN, false, true));
        assertEquals(SAVED_ELSEWHERE, select(false, true, true, true, Status.OK, false, false));
        assertEquals(SAVED_ELSEWHERE, select(false, true, true, true, Status.FOREIGN, false, false));
        assertEquals(EMPTY, select(false, true, true, true, Status.EMPTY, false, false));
        assertEquals(SAVED, select(false, true, true, true, Status.OK, true, false));
    }

    @Test
    public void theFirstMatchWins() {
        assertEquals(OUTDATED, select(true, false, true, false, null, false, false));
        assertEquals(FIRST_LAUNCH, select(false, false, false, false, Status.FAILED, false, false));
        assertEquals(BACKUP_OFF, select(false, true, true, false, Status.OK, true, false));
    }
}
