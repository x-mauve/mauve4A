package app.exteraless.aether;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import app.exteraless.aether.AetherSyncSchedule.Reason;

public class AetherRecheckTest {

    private static final long USER = 1;
    private static final long OTHER = 2;
    private static final long MINUTE = 60_000;

    private final AetherRecheck recheck = new AetherRecheck();

    @Test
    public void asksAtTheStart() {
        assertTrue(recheck.isDue(USER, Reason.START, 0));
    }

    @Test
    public void whoeverOpensTheAppWaitsAMinuteAtMost() {
        recheck.isDue(USER, Reason.START, 0);
        assertFalse(recheck.isDue(USER, Reason.RESUME, MINUTE - 1));
        assertTrue(recheck.isDue(USER, Reason.RESUME, MINUTE));
        assertFalse(recheck.isDue(USER, Reason.RESUME, MINUTE + 1));
        assertTrue(recheck.isDue(USER, Reason.NETWORK, 2 * MINUTE));
    }

    /** They may come all day long. */
    @Test
    public void deletionsAskRarely() {
        assertTrue(recheck.isDue(USER, Reason.DELETED, 0));
        assertFalse(recheck.isDue(USER, Reason.DELETED, 15 * MINUTE - 1));
        assertTrue(recheck.isDue(USER, Reason.DELETED, 15 * MINUTE));
    }

    @Test
    public void accountsDoNotMix() {
        recheck.isDue(USER, Reason.START, 0);
        assertTrue(recheck.isDue(OTHER, Reason.START, 0));
    }
}
