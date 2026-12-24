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
        clearings.plan(ME, PEER, 0, 0);
        assertFalse(isRemoved(PEER, 100));
    }

    @Test
    public void aWholeChatIsRemovedUpToTheMomentOfClearing() {
        clearings.plan(ME, PEER, 0, 0);
        clearings.apply(ME, PEER, NOW);
        assertTrue(isRemoved(PEER, 100));
        assertTrue(isRemoved(PEER, NOW));
        assertFalse(isRemoved(PEER, NOW + 1));
        assertFalse(isRemoved(OTHER_PEER, 100));
    }

    /** Telegram deletes what is between two dates and leaves both ends. */
    @Test
    public void daysAreRemovedWithoutTheirEnds() {
        clearings.plan(ME, PEER, 1000, 2000);
        clearings.apply(ME, PEER, NOW);
        assertFalse(isRemoved(PEER, 1000));
        assertTrue(isRemoved(PEER, 1001));
        assertTrue(isRemoved(PEER, 1999));
        assertFalse(isRemoved(PEER, 2000));
    }

    /** Clearing today must not hide what is written and deleted later today. */
    @Test
    public void daysAreRemovedUpToTheMomentOfClearing() {
        clearings.plan(ME, PEER, 1000, 90_000);
        clearings.apply(ME, PEER, NOW);
        assertTrue(isRemoved(PEER, NOW));
        assertFalse(isRemoved(PEER, NOW + 1));
    }

    @Test
    public void anUndoneClearingIsForgotten() {
        clearings.plan(ME, PEER, 0, 0);
        clearings.forget(ME, PEER);
        clearings.apply(ME, PEER, NOW);
        assertFalse(isRemoved(PEER, 100));
    }

    @Test
    public void theChoiceHoldsForOneClearing() {
        clearings.plan(ME, PEER, 0, 0);
        clearings.apply(ME, PEER, NOW);
        clearings.apply(ME, PEER, NOW + 1000);
        assertFalse(isRemoved(PEER, NOW + 500));
    }
}
