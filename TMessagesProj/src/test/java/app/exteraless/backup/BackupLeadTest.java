package app.exteraless.backup;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static app.exteraless.backup.BackupLead.stopsHere;

import org.junit.Test;

import app.exteraless.orbit.OrbitBackup.Status;

public class BackupLeadTest {

    @Test
    public void stopsWhenAnotherDeviceSaved() {
        assertTrue(stopsHere(true, false, Status.OK, false));
        assertTrue(stopsHere(true, false, Status.FOREIGN, false));
    }

    @Test
    public void asksInsteadWhileThePersonWantsToSaveHere() {
        assertFalse(stopsHere(true, true, Status.OK, false));
        assertFalse(stopsHere(true, true, Status.FOREIGN, false));
    }

    @Test
    public void keepsSavingOtherwise() {
        assertFalse(stopsHere(true, false, Status.OK, true));
        for (Status status : new Status[]{Status.EMPTY, Status.FAILED, Status.NEWER_FORMAT, Status.TOO_LARGE}) {
            assertFalse(stopsHere(true, false, status, false));
        }
    }

    @Test
    public void hasNothingToStopWithAutoSaveOff() {
        assertFalse(stopsHere(false, false, Status.OK, false));
    }
}
