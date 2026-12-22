package app.exteraless.orbit;

import static org.junit.Assert.assertEquals;
import static app.exteraless.orbit.OrbitConnector.BackupStep.ASK;
import static app.exteraless.orbit.OrbitConnector.BackupStep.NOTHING;
import static app.exteraless.orbit.OrbitConnector.BackupStep.SAVE;
import static app.exteraless.orbit.OrbitConnector.backupStep;

import org.junit.Test;

import app.exteraless.orbit.OrbitBackup.Status;

public class OrbitConnectorTest {

    @Test
    public void savesWhenThereIsNoCopy() {
        assertEquals(SAVE, backupStep(true, true, Status.EMPTY, false));
        assertEquals(SAVE, backupStep(true, true, Status.OK, true));
    }

    @Test
    public void asksAboutACopyFromAnotherDevice() {
        assertEquals(ASK, backupStep(true, true, Status.OK, false));
    }

    @Test
    public void uploadsNothingWithAutoSaveOff() {
        assertEquals(NOTHING, backupStep(true, false, Status.EMPTY, false));
    }

    @Test
    public void aSecondAccountLeavesTheBackupAlone() {
        assertEquals(NOTHING, backupStep(false, true, Status.EMPTY, false));
    }

    @Test
    public void leavesUnreadableCopiesAlone() {
        assertEquals(NOTHING, backupStep(true, true, Status.NEWER_FORMAT, false));
        assertEquals(NOTHING, backupStep(true, true, Status.FAILED, false));
    }
}
