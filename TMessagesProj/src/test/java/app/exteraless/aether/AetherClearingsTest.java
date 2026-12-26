package app.exteraless.aether;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AetherClearingsTest {

    private static final long ME = 1;
    private static final long PEER = 7;
    private static final long OTHER_PEER = 8;
    private static final int NOW = 5000;

    private final AetherRemoved removed = new AetherRemoved(new FakeRemovedStore(), () -> 0, Runnable::run);
    private final AetherClearings clearings = new AetherClearings(() -> removed);

    private boolean isRemoved(long peer, int date) {
        return removed.isRemoved(ME, peer, 5, date);
    }

    @Test
    public void nothingIsRemovedBeforeTheChatIsCleared() {
        clearings.plan(ME, PEER, true);
        assertFalse(isRemoved(PEER, 100));
    }

    @Test
    public void aWholeChatIsRemovedUpToTheMomentOfClearing() {
        clearings.plan(ME, PEER, true);
        clearings.apply(ME, PEER, NOW);
        assertTrue(isRemoved(PEER, 100));
        assertTrue(isRemoved(PEER, NOW));
        assertFalse(isRemoved(PEER, NOW + 1));
        assertFalse(isRemoved(OTHER_PEER, 100));
    }

    @Test
    public void anUndoneClearingIsForgotten() {
        clearings.plan(ME, PEER, true);
        clearings.forget(ME, PEER);
        clearings.apply(ME, PEER, NOW);
        assertFalse(isRemoved(PEER, 100));
    }

    @Test
    public void theLastConfirmedDialogDecides() {
        clearings.plan(ME, PEER, true);
        clearings.plan(ME, PEER, false);
        clearings.apply(ME, PEER, NOW);
        assertFalse(isRemoved(PEER, 100));
    }

    @Test
    public void theChoiceHoldsForOneClearing() {
        clearings.plan(ME, PEER, true);
        clearings.apply(ME, PEER, NOW);
        clearings.apply(ME, PEER, NOW + 1000);
        assertFalse(isRemoved(PEER, NOW + 500));
    }

    /** Telegram deletes what is between two dates and leaves both ends. */
    @Test
    public void daysAreRemovedWithoutTheirEnds() {
        clearings.removeDays(ME, PEER, 1000, 2000, NOW);
        assertFalse(isRemoved(PEER, 1000));
        assertTrue(isRemoved(PEER, 1001));
        assertTrue(isRemoved(PEER, 1999));
        assertFalse(isRemoved(PEER, 2000));
    }

    /** Clearing today must not hide what is written and deleted later today. */
    @Test
    public void daysAreRemovedUpToTheMomentOfClearing() {
        clearings.removeDays(ME, PEER, 1000, 90_000, NOW);
        assertTrue(isRemoved(PEER, NOW));
        assertFalse(isRemoved(PEER, NOW + 1));
    }

    /** The answers for two clearings of one chat may come late, and the whole chat may be waiting for its Undo. */
    @Test
    public void clearingsOfOneChatDoNotMix() {
        clearings.plan(ME, PEER, true);
        clearings.removeDays(ME, PEER, 1000, 2000, NOW);
        clearings.removeDays(ME, PEER, 3000, 4000, NOW);
        assertTrue(isRemoved(PEER, 1500));
        assertFalse(isRemoved(PEER, 2500));
        assertTrue(isRemoved(PEER, 3500));
        clearings.apply(ME, PEER, NOW);
        assertTrue(isRemoved(PEER, 2500));
    }
}
