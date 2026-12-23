package app.exteraless.privatechats;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class PrivateFolderSessionTest {

    private long now = 1_000;
    private final PrivateFolderSession session = new PrivateFolderSession(() -> now);

    @Test
    public void closesAfterFiveMinutesWithoutTouches() {
        session.open("a");
        now += 299_999;
        assertEquals(1, session.idleTimeLeft(false));
        now += 1;
        assertEquals(0, session.idleTimeLeft(false));
        now += 60_000;
        assertEquals(0, session.idleTimeLeft(false));
    }

    @Test
    public void touchRestartsTheCountdown() {
        session.open("a");
        now += 200_000;
        session.touch();
        now += 200_000;
        assertEquals(100_000, session.idleTimeLeft(false));
    }

    @Test
    public void playbackHoldsTheCountdown() {
        session.open("a");
        now += 600_000;
        assertEquals(PrivateFolderSession.IDLE_TIMEOUT_MS, session.idleTimeLeft(true));
        now += PrivateFolderSession.IDLE_TIMEOUT_MS;
        assertEquals(0, session.idleTimeLeft(false));
    }

    @Test
    public void aClosedSessionHasNoFolder() {
        assertNull(session.openFolderId());
        session.open("a");
        assertEquals("a", session.openFolderId());
        session.close();
        assertNull(session.openFolderId());
        assertEquals(0, session.idleTimeLeft(true));
        session.touch();
        assertNull(session.openFolderId());
    }

    @Test
    public void openingAnotherFolderRestartsTheCountdown() {
        session.open("a");
        now += 250_000;
        session.open("b");
        assertEquals("b", session.openFolderId());
        assertEquals(PrivateFolderSession.IDLE_TIMEOUT_MS, session.idleTimeLeft(false));
    }
}
