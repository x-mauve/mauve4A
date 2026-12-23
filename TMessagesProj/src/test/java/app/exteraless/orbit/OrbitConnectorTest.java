package app.exteraless.orbit;

import static org.junit.Assert.assertEquals;
import static app.exteraless.orbit.OrbitConnector.BackupStep.ASK;
import static app.exteraless.orbit.OrbitConnector.BackupStep.NOTHING;
import static app.exteraless.orbit.OrbitConnector.BackupStep.SAVE;
import static app.exteraless.orbit.OrbitConnector.Outcome.LOGIN_FAILED;
import static app.exteraless.orbit.OrbitConnector.Outcome.UNREACHABLE;
import static app.exteraless.orbit.OrbitConnector.backupStep;
import static app.exteraless.orbit.OrbitConnector.whyLoginFailed;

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
    public void tellsAnOutageFromARefusedLogin() {
        for (int status : new int[]{0, 429, 500, 503}) {
            assertEquals(UNREACHABLE, whyLoginFailed(new OrbitHttp.Response(status, null, null, null, null, -1)));
        }
        assertEquals(LOGIN_FAILED, whyLoginFailed(new OrbitHttp.Response(401, "invalid_init_data", null, null, null, -1)));
        assertEquals(LOGIN_FAILED, whyLoginFailed(null));
    }

    @Test
    public void leavesUnreadableCopiesAlone() {
        assertEquals(NOTHING, backupStep(true, true, Status.NEWER_FORMAT, false));
        assertEquals(NOTHING, backupStep(true, true, Status.FAILED, false));
    }
}
